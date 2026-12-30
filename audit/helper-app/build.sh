#!/usr/bin/env bash
# Builds the helper APK without Gradle. args: build-tools dir, keystore, output apk
set -euo pipefail
BT=$1; KS=$(realpath "$2"); OUT=$(realpath -m "$3"); cd "$(dirname "$0")"
PLAT=$(ls -d $ANDROID_HOME/platforms/android-3[4-6]* | sort -V | tail -1)/android.jar
T=$(mktemp -d)
$BT/aapt2 compile --dir res -o $T/res.zip
$BT/aapt2 link -I "$PLAT" --manifest AndroidManifest.xml --min-sdk-version 33 --target-sdk-version 34 -o $T/u.apk $T/res.zip
javac -nowarn -source 11 -target 11 -cp "$PLAT" -d $T/c $(find src -name '*.java')
$BT/d8 --lib "$PLAT" --min-api 33 --output $T $(find $T/c -name '*.class')
(cd $T && zip -q u.apk classes.dex)
$BT/zipalign -f 4 $T/u.apk $T/a.apk
$BT/apksigner sign --ks "$KS" --ks-pass pass:auditaudit --out "$OUT" $T/a.apk
