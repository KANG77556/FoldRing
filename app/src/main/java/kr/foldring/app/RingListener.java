package kr.foldring.app;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import java.util.List;

/** 알림이 왔다는 사실과 색, 음악 진행률만 쓴다. 알림의 제목과 내용은 읽거나 저장하지 않는다. */
public final class RingListener extends NotificationListenerService {
    private static MediaController playing;
    private MediaSessionManager sessions;
    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::choose;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { rescan(); }
        @Override public void onMetadataChanged(MediaMetadata m) { ping(); }
        @Override public void onSessionDestroyed() { rescan(); }
    };
    private List<MediaController> watched;

    static boolean allowed(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName() + "/");
    }
    /** 0~1 진행률. 재생 중이 아니거나 길이를 모르면 -1 */
    static float progress() {
        MediaController c = playing;
        if (c == null) return -1;
        try {
            PlaybackState s = c.getPlaybackState();
            MediaMetadata m = c.getMetadata();
            if (s == null || m == null || s.getState() != PlaybackState.STATE_PLAYING) return -1;
            long length = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            if (length <= 0 || s.getPosition() < 0) return -1;
            float now = s.getPosition() + (SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed();
            return Math.max(0, Math.min(1, now / length));
        } catch (RuntimeException e) { return -1; }
    }

    @Override public void onListenerConnected() {
        sessions = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        ComponentName me = new ComponentName(this, RingListener.class);
        try {
            sessions.removeOnActiveSessionsChangedListener(changed);
            sessions.addOnActiveSessionsChangedListener(changed, me);
            choose(sessions.getActiveSessions(me));
        } catch (SecurityException e) { Log.w("FoldRing", "media", e); }
    }
    @Override public void onDestroy() {
        if (sessions != null) sessions.removeOnActiveSessionsChangedListener(changed);
        unwatch();
        playing = null;
        ping();
        super.onDestroy();
    }
    private void unwatch() {
        if (watched != null) for (MediaController c : watched) c.unregisterCallback(callback);
        watched = null;
    }
    private void choose(List<MediaController> list) {
        unwatch();
        watched = list;
        if (list != null) for (MediaController c : list) c.registerCallback(callback);
        rescan();
    }
    private void rescan() {
        MediaController found = null;
        if (watched != null) for (MediaController c : watched) {
            PlaybackState s = c.getPlaybackState();
            if (found == null && s != null && s.getState() == PlaybackState.STATE_PLAYING) found = c;
        }
        playing = found;
        ping();
    }
    private static void ping() { if (OverlayService.instance != null) OverlayService.instance.refresh(); }

    @Override public void onNotificationPosted(StatusBarNotification n, RankingMap map) {
        OverlayService o = OverlayService.instance;
        if (o == null || !Store.on(this, Store.NOTIFY) || n.isOngoing() || n.getPackageName().equals(getPackageName())) return;
        Notification x = n.getNotification();
        if ((x.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Ranking r = new Ranking();
        if (map != null && map.getRanking(n.getKey(), r) && (r.isAmbient() || !r.matchesInterruptionFilter())) return;
        o.pulse(x.color);
    }
}
