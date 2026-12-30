#!/usr/bin/env bash
# Creates and boots the AVD for a named audit device.
set -euo pipefail
DEV=$1
case $DEV in
  phone33)  API=33;   W=1080; H=2400; D=420; RAM=4096;;
  phone36)  API=36;   W=1080; H=2400; D=420; RAM=4096;;
  phone37)  API=37.0; W=1080; H=2400; D=420; RAM=4096;;
  small33)  API=33;   W=720;  H=1280; D=320; RAM=2048;;
  tablet36) API=36;   W=1600; H=2560; D=320; RAM=4096;;
  fold36)   API=36;   W=2208; H=1840; D=420; RAM=4096;;
  *) echo "unknown device $DEV"; exit 2;;
esac
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
IMG="system-images;android-$API;google_apis;x86_64"
(yes || true) | sdkmanager --licenses >/dev/null 2>&1 || true
sdkmanager --install emulator platform-tools "$IMG" | tail -2
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
PROFILE=(); [ "$DEV" = fold36 ] && PROFILE=(-d pixel_fold); [ "$DEV" = tablet36 ] && PROFILE=(-d pixel_tablet)
echo no | avdmanager create avd -f -n audit -k "$IMG" "${PROFILE[@]}"
CFG=$ANDROID_AVD_HOME/audit.avd/config.ini
if [ "$DEV" != fold36 ] && [ "$DEV" != tablet36 ]; then
  sed -i '/^hw.lcd\|^skin\|^hw.device/d' "$CFG"
  printf 'hw.lcd.width=%s\nhw.lcd.height=%s\nhw.lcd.density=%s\nskin.name=%sx%s\nskin.path=_no_skin\n' $W $H $D $W $H >> "$CFG"
fi
sed -i '/^hw.ramSize\|^hw.keyboard\|^disk.dataPartition/d' "$CFG"
printf 'hw.ramSize=%s\nhw.keyboard=no\ndisk.dataPartition.size=6G\nhw.camera.back=emulated\n' $RAM >> "$CFG"
cat "$CFG"
nohup emulator -avd audit -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -cores 4 -memory $RAM > emulator.log 2>&1 &
timeout 120 adb wait-for-device
for i in $(seq 1 150); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 3
done
[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] || { tail -50 emulator.log; exit 1; }
for i in $(seq 1 20); do
  adb root || true; sleep 4; timeout 60 adb wait-for-device || true
  [ "$(adb shell id -u 2>/dev/null | tr -d '\r')" = 0 ] && break
done
[ "$(adb shell id -u | tr -d '\r')" = 0 ] || { echo "no root shell"; exit 1; }
# Let first-boot work settle, otherwise the first launches are measured against it.
for i in $(seq 1 30); do adb shell pm path com.android.settings >/dev/null 2>&1 && break; sleep 2; done
sleep 20
adb shell getprop ro.build.fingerprint
[ -n "${GITHUB_PATH:-}" ] && echo "$ANDROID_HOME/platform-tools" >> "$GITHUB_PATH"
