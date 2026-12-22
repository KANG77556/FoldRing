package kr.foldring.testplayer;
import android.app.Activity; import android.graphics.*; import android.media.MediaMetadata; import android.media.session.*; import android.os.*; import android.util.Log;
/** 점검용: 소리 없이 재생 중인 척하는 앱 */
public class Main extends Activity {
    MediaSession s; int song = 1; long at = 60000;
    protected void onCreate(Bundle b) { super.onCreate(b); s = new MediaSession(this, "test");
        s.setFlags(3);
        s.setCallback(new MediaSession.Callback() {
            public void onPlay() { Log.i("TestPlayer", "play"); state(PlaybackState.STATE_PLAYING); } public void onPause() { Log.i("TestPlayer", "pause"); state(PlaybackState.STATE_PAUSED); }
            public void onSkipToNext() { Log.i("TestPlayer", "next"); song++; at = 0; meta(); state(PlaybackState.STATE_PLAYING); } public void onSeekTo(long p) { at = p; Log.i("TestPlayer", "seek"); state(PlaybackState.STATE_PLAYING); } });
        meta(); state(PlaybackState.STATE_PLAYING); s.setActive(true); }
    void meta() { Bitmap b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888); b.eraseColor(song % 2 == 1 ? 0xFF2F7BFF : 0xFFFF6A00);
        s.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Test Song " + song).putString(MediaMetadata.METADATA_KEY_ARTIST, "Artist").putLong(MediaMetadata.METADATA_KEY_DURATION, 200000).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b).build()); }
    void state(int st) { s.setPlaybackState(new PlaybackState.Builder().setActions(0x3FF).setState(st, at, 1).build()); }
}
