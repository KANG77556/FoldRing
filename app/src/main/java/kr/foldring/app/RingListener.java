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

/** 알림이 왔다는 사실과 색, 음악 정보를 쓴다. 알림의 제목과 내용은 사용자가 켰을 때만 화면에 띄우고 저장하지 않는다. */
public final class RingListener extends NotificationListenerService {
    private static MediaController playing, last;
    private static RingListener self;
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
    private static long recordingSince;
    /** 화면 녹화가 시작된 시각. 녹화 중이 아니면 0 */
    static long recording() { return recordingSince; }
    /** 안드로이드가 녹화 여부를 직접 알려 주지 않아, 녹화 앱이 계속 띄워 두는 알림으로 판단한다. */
    private static boolean recorder(StatusBarNotification n) {
        String p = n.getPackageName();
        return n.isOngoing() && (p.contains("screenrecord") || p.equals("com.samsung.android.app.smartcapture"));
    }
    @Override public void onNotificationRemoved(StatusBarNotification n) {
        if (recordingSince > 0 && recorder(n)) { recordingSince = 0; ping(); }
    }
    static MediaController playing() { return playing; }
    /** 방금 멈춘 음악도 다시 재생할 수 있게 기억한다. */
    static MediaController last() { return last; }
    /** 지울 수 있는 알림의 개수 */
    static int count() {
        if (self == null) return 0;
        try {
            int n = 0;
            for (StatusBarNotification x : self.getActiveNotifications())
                if (x.isClearable() && (x.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) == 0) n++;
            return n;
        } catch (RuntimeException e) { return 0; }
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
        self = this;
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
        self = null;
        recordingSince = 0;
        playing = null;
        last = null;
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
        if (found != null) last = found; else if (watched == null || watched.isEmpty()) last = null;
        ping();
    }
    private static void ping() { if (OverlayService.instance != null) OverlayService.instance.refresh(); }

    @Override public void onNotificationPosted(StatusBarNotification n, RankingMap map) {
        OverlayService o = OverlayService.instance;
        Log.i("FoldRing", "posted " + n.isOngoing());
        if (recorder(n) && recordingSince == 0) {
            recordingSince = System.currentTimeMillis();
            if (o != null && Store.on(this, Store.EV_REC)) o.extras.event("화면 녹화", "시작", 0xFFFF3B30, 1, null, 3000);
            ping();
        }
        if (o == null || n.isOngoing() || n.getPackageName().equals(getPackageName())) return;
        Notification x = n.getNotification();
        if ((x.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Ranking r = new Ranking();
        if (map != null && map.getRanking(n.getKey(), r) && (r.isAmbient() || !r.matchesInterruptionFilter())) return;
        Log.i("FoldRing", "notification");
        if (Store.on(this, Store.NOTIFY)) o.pulse(x.color);
        if (!Store.on(this, Store.EV_NOTI) || o.extras == null) return;
        CharSequence title = x.extras.getCharSequence(Notification.EXTRA_TITLE), body = x.extras.getCharSequence(Notification.EXTRA_TEXT);
        String app = n.getPackageName();
        try { app = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(app, 0)).toString(); }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { app = "새 알림"; }
        int color = (x.color | 0xFF000000) == 0xFF000000 ? 0xFFFFC400 : x.color | 0xFF000000;
        o.extras.notification(app, title == null ? "" : title.toString(), body == null ? "" : body.toString(), color, x.contentIntent);
    }
}
