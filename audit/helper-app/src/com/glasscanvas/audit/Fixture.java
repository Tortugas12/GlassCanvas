package com.glasscanvas.audit;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.media.session.*;
import android.util.Log;
/** Fake notifications and a fake media session, driven by am start-foreground-service extras. */
public class Fixture extends Service {
  MediaSession s; int track = 1; boolean playing = true; long pos = 30000;
  NotificationManager nm;
  @Override public android.os.IBinder onBind(Intent i) { return null; }
  void state() {
    s.setPlaybackState(new PlaybackState.Builder()
      .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
      .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, playing ? 1f : 0f).build());
  }
  void meta(String title) {
    Bitmap b = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b); c.drawColor(track % 2 == 0 ? 0xFFE53935 : 0xFFFFF59D);
    Paint p = new Paint(); p.setColor(0xFF1565C0); c.drawCircle(300, 300, 180, p);
    s.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title == null ? "Track " + track : title)
      .putString(MediaMetadata.METADATA_KEY_ARTIST, "Audit Artist").putString(MediaMetadata.METADATA_KEY_ALBUM, "Audit Album")
      .putLong(MediaMetadata.METADATA_KEY_DURATION, 240000).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b).build());
  }
  void log(String m) { Log.i("AUDIT", "media:" + m); }
  @Override public void onCreate() {
    nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("a", "Audit", NotificationManager.IMPORTANCE_LOW));
    s = new MediaSession(this, "audit");
    s.setCallback(new MediaSession.Callback() {
      public void onPlay() { playing = true; log("play"); state(); }
      public void onPause() { playing = false; log("pause"); state(); }
      public void onSkipToNext() { track++; pos = 0; log("next"); meta(null); state(); }
      public void onSkipToPrevious() { track--; pos = 0; log("previous"); meta(null); state(); }
      public void onSeekTo(long p) { pos = p; log("seek " + p); state(); }
    });
  }
  @Override public int onStartCommand(Intent i, int f, int id) {
    startForeground(1, new Notification.Builder(this, "a").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Audit playback")
      .setStyle(new Notification.MediaStyle().setMediaSession(s.getSessionToken())).build());
    if (i == null) return START_NOT_STICKY;
    int n = i.getIntExtra("notify", 0);
    PendingIntent pi = PendingIntent.getActivity(this, 5, new Intent(this, Main.class).putExtra("from", "notification"), PendingIntent.FLAG_IMMUTABLE);
    for (int k = 0; k < n; k++) nm.notify("n" + k, 100, new Notification.Builder(this, "a").setSmallIcon(android.R.drawable.ic_dialog_email)
      .setContentTitle(i.hasExtra("ntitle") ? i.getStringExtra("ntitle") : "Audit message " + k).setContentText("Body text for fake notification number " + k).setContentIntent(pi).setGroup("g" + (k % 7)).build());
    if (i.getBooleanExtra("cancel", false)) for (int k = 0; k < 400; k++) nm.cancel("n" + k, 100);
    if (i.getBooleanExtra("media", false)) { meta(i.getStringExtra("title")); state(); s.setActive(true); }
    if (i.getBooleanExtra("mediastop", false)) s.setActive(false);
    Log.i("AUDIT", "fixture notify=" + n);
    return START_NOT_STICKY;
  }
}
