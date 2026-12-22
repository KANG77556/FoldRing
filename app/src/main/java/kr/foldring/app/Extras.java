package kr.foldring.app;

import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 링 주변의 덧붙은 창들: 옆 정보, 손길 받는 자리, 동적 링(바), 정보 창. 링 자체와는 따로 움직인다. */
final class Extras {
    private final OverlayService s;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<View> added = new HashSet<>();
    final Status status;
    private final SideView side;
    private final View touch;
    private final BarView bar;
    private LinearLayout panel;
    private Hole hole;
    private DisplayMetrics m;
    private float half, labelRoom;
    private boolean shown, screenOn = true, recording;
    private final Set<String> cameras = new HashSet<>();
    private String lastSong = "", dismissed = "";
    private int lastVolume = -1;
    private long quietUntil = System.currentTimeMillis() + 3000;

    Extras(OverlayService s) {
        this.s = s;
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        status = new Status(s);
        side = new SideView(s);
        bar = new BarView(s);
        touch = new View(s);
        touch.setContentDescription("폴드 링");
        touch.setOnTouchListener(new Touch());

        IntentFilter f = new IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION);
        f.addAction("android.app.action.INTERRUPTION_FILTER_CHANGED");
        f.addAction("android.os.action.POWER_SAVE_MODE_CHANGED");
        f.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        f.addAction("android.media.VOLUME_CHANGED_ACTION");
        f.addAction(Intent.ACTION_USER_PRESENT);
        Api.register(s, system, f);
        s.getContentResolver().registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, bright);
        ((CameraManager) s.getSystemService(Context.CAMERA_SERVICE)).registerAvailabilityCallback(camera, handler);
    }
    /** 손을 떼기를 기다리지 않고 충분히 움직인 순간 바로 반응한다. 상태 표시줄 근처에서는 시스템이 중간에 손길을 가져가기 때문이다. */
    private final class Touch implements View.OnTouchListener {
        float x, y; boolean done, down;
        final Runnable hold = () -> { done = true; touch.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); Actions.run(s, "hold"); };
        @Override public boolean onTouch(View v, MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                x = e.getRawX(); y = e.getRawY(); done = false;
                handler.postDelayed(hold, android.view.ViewConfiguration.getLongPressTimeout());
                return true;
            }
            float dx = e.getRawX() - x, dy = e.getRawY() - y, far = Math.max(Math.abs(dx), Math.abs(dy));
            if (!done && far > dp(18)) {
                done = true;
                handler.removeCallbacks(hold);
                if (Math.abs(dx) > Math.abs(dy)) Actions.run(s, dx < 0 ? "left" : "right"); else if (dy > 0) down = true;
            }
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                handler.removeCallbacks(hold);
                // 손가락이 닿아 있는 동안에는 시스템이 알림 창을 열지 않으므로 뗀 뒤에 실행한다.
                if (down) { down = false; handler.postDelayed(() -> Actions.run(s, "down"), 60); }
                if (!done && a == MotionEvent.ACTION_UP) { v.performClick(); Actions.run(s, "tap"); }
                done = true;
            }
            return true;
        }
    }
    void close() {
        handler.removeCallbacksAndMessages(null);
        clear();
        status.close();
        s.unregisterReceiver(system);
        s.getContentResolver().unregisterContentObserver(bright);
        ((CameraManager) s.getSystemService(Context.CAMERA_SERVICE)).unregisterAvailabilityCallback(camera);
    }
    float dp(float v) { return v * m.density; }

    // ---------- 창 ----------
    static WindowManager.LayoutParams base(int x, int y, int w, int h, boolean touchable) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        if (!touchable) lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        lp.x = x; lp.y = y; lp.width = w; lp.height = h;
        lp.setTitle("FoldRing");
        Api.drawOverCutout(lp);
        return lp;
    }
    private void show(View v, WindowManager.LayoutParams lp) {
        try {
            if (added.contains(v)) wm.updateViewLayout(v, lp); else { wm.addView(v, lp); added.add(v); }
            v.invalidate();
        } catch (RuntimeException e) { Log.e("FoldRing", "extra", e); }
    }
    private void hide(View v) {
        if (v == null || !added.remove(v)) return;
        try { wm.removeViewImmediate(v); } catch (RuntimeException e) { Log.w("FoldRing", "extra", e); }
    }
    void clear() { shown = false; stopAdjust(false); hide(side); hide(touch); hide(bar); closePanel(); handler.removeCallbacks(tick); }

    /** 링 자리가 정해질 때마다 불린다. visible이 아니면 모두 감춘다. */
    void place(Hole h, DisplayMetrics metrics, float half, float labelRoom, boolean visible, boolean moved) {
        if (moved) clear();
        m = metrics; hole = h; this.half = half; this.labelRoom = labelRoom;
        if (!visible) { clear(); return; }
        shown = true;
        if (Actions.any(s)) {
            float r = Math.max(half, dp(22));
            show(touch, base(Math.round(h.x - r), Math.round(Math.max(0, h.y - r)), Math.round(2 * r), Math.round(h.y + r - Math.max(0, h.y - r)), true));
        } else hide(touch);
        handler.removeCallbacks(tick);
        handler.post(tick);
        music();
    }
    void screen(boolean on) {
        screenOn = on;
        handler.removeCallbacks(tick);
        if (on) { quietUntil = System.currentTimeMillis() + 1500; if (shown) handler.post(tick); } else { hide(bar); closePanel(); }
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!shown || !screenOn) return;
            long wait = 60050 - System.currentTimeMillis() % 60000;
            boolean any = side.load();
            if (any) {
                float h = Math.max(half, dp(10));
                show(side, base(0, Math.round(hole.y - h), m.widthPixels, Math.round(2 * h), false));
                wait = Math.min(wait, side.fast ? 2000 : 15000);
            } else hide(side);
            if (Store.on(s, Store.DYN) && Store.on(s, Store.EV_USE)) {
                boolean now = Api.recording(s);
                if (now && !recording) event("마이크", "사용 중", 0xFFFF9500, 1, null, 4000);
                recording = now;
                wait = Math.min(wait, 5000);
            }
            if (RingListener.playing() != null && on(Store.EV_MUSIC) && Store.on(s, Store.MUSIC_KEEP)) {
                music();
                if (added.contains(bar) && bar.body.equals(lastSong)) { bar.value = Math.max(0, RingListener.progress()); bar.invalidate(); }
                wait = Math.min(wait, 2000);
            }
            handler.postDelayed(this, wait);
        }
    };

    /** 링 양옆에 고른 정보를 한 줄로 그린다. */
    private final class SideView extends View {
        final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final java.util.ArrayList<Status.Item> left = new java.util.ArrayList<>(), right = new java.util.ArrayList<>();
        final int[] at = new int[2];
        boolean fast;
        Bitmap art; String artSong = "";
        /** 재생 중인 앨범 표지를 작고 둥글게 줄여 둔다. 곡이 같으면 다시 만들지 않는다. */
        private Bitmap cover() {
            MediaController c = RingListener.playing();
            MediaMetadata d = c == null ? null : c.getMetadata();
            if (d == null) { artSong = ""; return null; }
            String name = song(c);
            if (name.equals(artSong) && art != null) return art;
            Bitmap b = d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (b == null) b = d.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (b == null) return null;
            artSong = name;
            int z = Math.round(dp(22));
            Bitmap small = Bitmap.createScaledBitmap(b, z, z, true).copy(Bitmap.Config.ARGB_8888, false), out = Bitmap.createBitmap(z, z, Bitmap.Config.ARGB_8888);
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setShader(new android.graphics.BitmapShader(small, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
            new Canvas(out).drawCircle(z / 2f, z / 2f, z / 2f, q);
            return out;
        }
        SideView(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        boolean load() {
            left.clear(); right.clear(); fast = false;
            boolean any = false;
            for (String k : Status.KEYS) {
                int where = Store.ri(s, "side_" + k, 0);
                if (where == 0) continue;
                any = true;
                if (k.equals("speed") || k.equals("watt") || k.equals("rec")) fast = true;
                Status.Item i = status.item(k);
                if (!i.text.isEmpty()) (where == 1 ? left : right).add(i);
            }
            art = Store.on(s, Store.ALBUM) ? cover() : null;
            return any || art != null;
        }
        @Override protected void onDraw(Canvas c) {
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextSize(dp(Store.ri(s, "sideSize", 13)));
            boolean labelRight = labelRoom > 0;
            float gap = dp(6);
            row(c, right, hole.x + half + gap + (labelRight ? labelRoom : 0), getWidth() - dp(10), true);
            float from = hole.x - half - gap - (labelRoom < 0 ? -labelRoom : 0);
            if (art != null && from - art.getWidth() > 0) {
                c.drawBitmap(art, from - art.getWidth(), (getHeight() - art.getHeight()) / 2f, null);
                from -= art.getWidth() + gap;
            }
            row(c, left, from, dp(10), false);
        }
        /** 자리가 모자라면 뒤쪽 항목부터 줄이거나 뺀다. */
        private void row(Canvas c, List<Status.Item> items, float from, float limit, boolean right) {
            float x = from, y = getHeight() / 2f, base = y - (text.ascent() + text.descent()) / 2, bars = dp(15);
            for (Status.Item i : items) {
                float room = Math.abs(limit - x) - (i.bars >= 0 ? bars + dp(3) : 0);
                if ((limit - x) * (right ? 1 : -1) <= dp(20)) return;
                String t = TextUtils.ellipsize(i.text, text, room, TextUtils.TruncateAt.END).toString();
                float w = text.measureText(t) + (i.bars >= 0 ? bars + dp(3) : 0), l = right ? x : x - w;
                boolean bg = Store.ron(s, Store.SIDE_BG);
                if (bg) { fill.setColor(0xFF000000); c.drawRoundRect(l - dp(5), y - dp(10), l + w + dp(5), y + dp(10), dp(10), dp(10), fill); }
                else text.setShadowLayer(dp(2), 0, 0, 0xCC000000);
                text.setColor(0xFFFFFFFF);
                c.drawText(t, l, base, text);
                text.clearShadowLayer();
                if (i.bars >= 0) for (int k = 0; k < 4; k++) {
                    fill.setColor(k < i.bars ? 0xFFFFFFFF : 0x66FFFFFF);
                    float bx = l + w - bars + k * dp(4), bh = dp(4 + 2 * k);
                    c.drawRect(bx, y + dp(5) - bh, bx + dp(3), y + dp(5), fill);
                }
                x += (w + dp(bg ? 14 : 8)) * (right ? 1 : -1);
            }
        }
    }

    // ---------- 동적 링 ----------
    private final class BarView extends View {
        String title = "", body = "";
        int color; float value; Runnable tap;
        final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        final RingPainter ring = new RingPainter();
        final RectF rect = new RectF();
        int planX; float downX;
        BarView(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            rect.set(0, 0, getWidth(), getHeight());
            text.setColor(0xFF000000);
            c.drawRoundRect(rect, getHeight() / 2f, getHeight() / 2f, text);
            float cx = hole.x - planX, cy = getHeight() / 2f, w = dp(Store.ri(s, Store.THICK, 3)), edge = hole.r + w + dp(8), pad = dp(14);
            ring.arc(c, cx, cy, hole.r + dp(1) + w / 2, w, value, color);
            float l = cx - edge - pad, r = getWidth() - cx - edge - pad;
            text.setTextSize(dp(14));
            float base = cy - (text.ascent() + text.descent()) / 2;
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setColor(color);
            if (l < dp(50) || r < dp(50)) {
                // 카메라가 가장자리에 있으면 넓은 쪽에 모아 쓴다.
                boolean right = r > l;
                String all = TextUtils.ellipsize(title + "  " + body, text, Math.max(l, r), TextUtils.TruncateAt.END).toString();
                c.drawText(all, right ? cx + edge : pad, base, text);
                return;
            }
            c.drawText(TextUtils.ellipsize(title, text, l, TextUtils.TruncateAt.END).toString(), pad, base, text);
            text.setTypeface(Typeface.DEFAULT);
            text.setColor(0xFFFFFFFF);
            String b = TextUtils.ellipsize(body, text, r, TextUtils.TruncateAt.END).toString();
            c.drawText(b, getWidth() - pad - text.measureText(b), base, text);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) downX = e.getX();
            if (e.getAction() == MotionEvent.ACTION_UP) {
                Runnable r = tap;
                boolean swipe = Math.abs(e.getX() - downX) > dp(30);
                if (swipe && bar.body.equals(lastSong)) dismissed = lastSong;
                fold();
                if (!swipe) { performClick(); if (r != null) r.run(); else togglePanel(); }
            }
            return true;
        }
        @Override public boolean performClick() { return super.performClick(); }
    }
    private final Runnable foldBar = this::fold;
    private void fold() { handler.removeCallbacks(foldBar); hide(bar); }

    /** 링이 옆으로 펼쳐지며 소식을 알린다. time이 0이면 다른 소식이 올 때까지 남는다. */
    void event(String title, String body, int color, float value, Runnable tap, int time) {
        if (!shown || !screenOn || !Store.on(s, Store.DYN) || System.currentTimeMillis() < quietUntil || panel != null || sheet != null) {
            Log.i("FoldRing", "event skipped shown=" + shown + " screen=" + screenOn + " quiet=" + (quietUntil - System.currentTimeMillis()) + " panel=" + (panel != null));
            return;
        }
        Log.i("FoldRing", "event " + color);
        float h = 2 * (half + dp(1)), w = Math.min(m.widthPixels - dp(16), dp(340));
        float x = Math.max(dp(8), Math.min(m.widthPixels - dp(8) - w, hole.x - w / 2));
        boolean fresh = !added.contains(bar);
        bar.title = title; bar.body = body; bar.color = color; bar.value = value; bar.tap = tap; bar.planX = Math.round(x);
        bar.setContentDescription(title + " " + body);
        show(bar, base(Math.round(x), Math.round(hole.y - h / 2), Math.round(w), Math.round(h), true));
        if (fresh) { bar.setPivotX(hole.x - x); bar.setScaleX(0.3f); bar.setAlpha(0); bar.animate().scaleX(1).alpha(1).setDuration(220).start(); }
        handler.removeCallbacks(foldBar);
        if (time > 0) handler.postDelayed(foldBar, time);
    }
    private boolean on(String key) { return Store.on(s, Store.DYN) && Store.on(s, key); }

    void power(float before, float now, boolean was, boolean is, int color) {
        if (!on(Store.EV_POWER)) return;
        String p = Math.round(now * 100) + "%";
        if (is && !was) handler.postDelayed(() -> {
            String full = status.full();
            event("충전 " + p, status.watts() + (full.isEmpty() ? "" : " · " + full), 0xFF2FE07F, now, null, 6000);
        }, 2500);
        else if (is && now >= 1 && before < 1) event("충전 완료", p, 0xFF2FE07F, 1, null, 5000);
        else if (!is && now <= 0.15f && before > 0.15f) event("배터리 부족", p, 0xFFFF3B30, now, null, 6000);
    }
    /** 알림 내용 표시를 켰을 때만 불린다. 잠긴 화면에서는 앱 이름만 보여 준다. */
    void notification(String app, String title, String body, int color, PendingIntent open) {
        if (!on(Store.EV_NOTI)) return;
        boolean locked = ((KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked();
        event(app, locked ? "새 알림" : (title + " " + body).trim(), color, 1, locked ? null : () -> {
            try { if (open != null) open.send(); } catch (PendingIntent.CanceledException e) { Log.w("FoldRing", "noti", e); }
        }, 5000);
    }
    /** 곡이 바뀌거나 재생이 시작되면 알리고, 계속 표시를 켰으면 남겨 둔다. */
    void music() {
        MediaController c = RingListener.playing();
        boolean keep = on(Store.EV_MUSIC) && Store.on(s, Store.MUSIC_KEEP);
        if (c == null || !on(Store.EV_MUSIC)) {
            if (!lastSong.isEmpty() && added.contains(bar) && bar.body.equals(lastSong)) fold();
            lastSong = "";
            dismissed = "";
            return;
        }
        String song = song(c);
        if (song.equals(lastSong) && !(keep && !added.contains(bar))) return;
        if (keep && song.equals(dismissed)) return;
        lastSong = song;
        event("재생 중", song, 0xFFFF4F9A, Math.max(0, RingListener.progress()), this::togglePanel, keep ? 0 : 4000);
    }
    private static String song(MediaController c) {
        MediaMetadata d = c.getMetadata();
        if (d == null) return "음악";
        String t = d.getString(MediaMetadata.METADATA_KEY_TITLE), a = d.getString(MediaMetadata.METADATA_KEY_ARTIST);
        return (t == null ? "음악" : t) + (a == null || a.isEmpty() ? "" : " - " + a);
    }
    private final BroadcastReceiver system = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = String.valueOf(i.getAction());
            Log.i("FoldRing", "system " + a + " " + i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1));
            if (a.equals(Intent.ACTION_USER_PRESENT)) { s.refresh(); return; }
            if (a.equals("android.media.VOLUME_CHANGED_ACTION")) {
                if (!on(Store.EV_LEVEL) || i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_MUSIC) return;
                AudioManager m = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                int v = m.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / Math.max(1, m.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                if (v == lastVolume) return;
                lastVolume = v;
                event("소리", v + "%", 0xFF2F9BFF, v / 100f, null, 1500);
                return;
            }
            if (!on(Store.EV_MODE)) return;
            if (a.equals(AudioManager.RINGER_MODE_CHANGED_ACTION)) event("소리 모드", status.sound().isEmpty() ? "소리" : status.sound(), 0xFFFFC400, 1, null, 2500);
            else if (a.endsWith("INTERRUPTION_FILTER_CHANGED")) event("방해금지", status.quiet() ? "켜짐" : "꺼짐", 0xFFB79BFF, status.quiet() ? 1 : 0, null, 2500);
            else if (a.endsWith("POWER_SAVE_MODE_CHANGED")) event("절전 모드", status.saving() ? "켜짐" : "꺼짐", 0xFFFFC400, status.saving() ? 1 : 0, null, 2500);
            else event("비행기 모드", status.airplane() ? "켜짐" : "꺼짐", 0xFF35D6E6, status.airplane() ? 1 : 0, null, 2500);
        }
    };
    private final ContentObserver bright = new ContentObserver(handler) {
        @Override public void onChange(boolean self) {
            // 자동 밝기에서는 끊임없이 바뀌므로 손으로 조절할 때만 보여 준다.
            if (!on(Store.EV_LEVEL) || Settings.System.getInt(s.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0) != 0) return;
            float v = Math.min(1, Settings.System.getInt(s.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 0) / 255f);
            event("밝기", Math.round(v * 100) + "%", 0xFFFFC400, v, null, 1500);
        }
    };
    private final CameraManager.AvailabilityCallback camera = new CameraManager.AvailabilityCallback() {
        @Override public void onCameraUnavailable(String id) {
            boolean first = cameras.isEmpty();
            cameras.add(id);
            if (first && on(Store.EV_USE)) event("카메라", "사용 중", 0xFF2FE07F, 1, null, 3000);
        }
        @Override public void onCameraAvailable(String id) { cameras.remove(id); }
    };

    // ---------- 끌어서 위치 맞추기 ----------
    private android.widget.FrameLayout sheet;
    private int[] before;
    private String key;
    boolean adjusting() { return sheet != null; }
    /** 화면 어디를 끌어도 링이 손가락의 1/3만큼 움직인다. 손가락에 링이 가려지지 않고 세밀하게 맞출 수 있다. */
    void startAdjust() {
        if (!shown || sheet != null) return;
        closePanel(); fold();
        key = s.positionKey;
        android.content.SharedPreferences p = Store.p(s);
        before = new int[]{p.getInt(key + "x", 0), p.getInt(key + "y", 0), p.getInt(key + "r", 0)};
        Context c = new ContextThemeWrapper(s, R.style.App);
        Ui ui = new Ui(c, Design.DOUBLE);
        android.widget.FrameLayout f = new android.widget.FrameLayout(c);
        f.setBackgroundColor(0xE0101114);
        TextView t = ui.text("아무 곳이나 끌면 링이 천천히 움직입니다.\n두 손가락을 벌리거나 오므리면 크기가 바뀝니다.", 17, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        f.addView(t, new android.widget.FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER));
        LinearLayout r = ui.row();
        r.addView(ui.button("취소", 17, 0xFF2A2D34, 0xFFFFFFFF, v -> stopAdjust(true)), ui.cell(56, 1, 0));
        r.addView(ui.button("이대로 저장", 17, 0xFFFF8A2A, 0xFF000000, v -> stopAdjust(false)), ui.cell(56, 1.4f, 10));
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(Math.min(m.widthPixels - ui.dp(48), ui.dp(440)), Ui.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = ui.dp(72);
        f.addView(r, lp);
        f.setOnTouchListener(new View.OnTouchListener() {
            float x, y, gap, mx, my, mr;
            int count;
            @Override public boolean onTouch(View v, MotionEvent e) {
                int n = e.getPointerCount();
                if (e.getActionMasked() != MotionEvent.ACTION_MOVE || n != count) { count = n; mark(e); return true; }
                if (n == 1) { mx += (e.getX() - x) / 3; my += (e.getY() - y) / 3; }
                else mr += (gap(e) - gap) / 12;
                mark(e);
                float[] d = Hole.turn(mx, my, 0, 0, (4 - s.positionTurn) % 4);
                Store.p(s).edit().putInt(key + "x", before[0] + Math.round(d[0])).putInt(key + "y", before[1] + Math.round(d[1]))
                        .putInt(key + "r", Math.max(-60, Math.min(200, before[2] + Math.round(mr)))).apply();
                s.layoutNow();
                return true;
            }
            private void mark(MotionEvent e) { x = e.getX(); y = e.getY(); if (e.getPointerCount() > 1) gap = gap(e); }
            private float gap(MotionEvent e) { return e.getPointerCount() < 2 ? gap : (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)); }
        });
        sheet = f;
        show(f, base(0, 0, m.widthPixels, m.heightPixels, true));
        s.bringUp();
    }
    private void stopAdjust(boolean undo) {
        if (sheet == null) return;
        View old = sheet;
        sheet = null;
        hide(old);
        if (undo) Store.p(s).edit().putInt(key + "x", before[0]).putInt(key + "y", before[1]).putInt(key + "r", before[2]).apply();
        s.refresh();
        if (MainActivity.visible && MainActivity.instance != null) MainActivity.instance.render();
    }

    // ---------- 정보 창 ----------
    private final Runnable closeLater = this::closePanel;
    private Runnable panelTick;
    void closePanel() {
        handler.removeCallbacks(closeLater);
        if (panelTick != null) handler.removeCallbacks(panelTick);
        panelTick = null;
        hide(panel);
        panel = null;
    }
    private void stay() { handler.removeCallbacks(closeLater); handler.postDelayed(closeLater, 8000); }
    void togglePanel() {
        if (panel != null) { closePanel(); return; }
        if (!shown) return;
        fold();
        Context c = new ContextThemeWrapper(s, R.style.App);
        Design d = Design.DOUBLE;
        Ui ui = new Ui(c, d);
        LinearLayout p = ui.column();
        p.setBackground(ui.round(0xFF101114, 26));
        p.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16));
        MediaController mc = RingListener.playing();
        if (mc == null) mc = RingListener.last();
        SeekBar seek = null;
        if (mc != null) seek = musicRows(ui, p, mc);

        TimerState t = Store.timer(s);
        TextView clock = null;
        if (t.status != TimerState.IDLE) {
            clock = ui.text(TimerState.format(t.left(TimerControl.now())), 34, 0xFFFF8A2A, true);
            p.addView(clock);
            LinearLayout r = ui.row();
            r.addView(ui.button(t.status == TimerState.PAUSED ? "계속" : t.status == TimerState.ENDED ? "끄기" : "멈춤", 15, 0xFFFF8A2A, 0xFF000000, v -> {
                if (Store.timer(s).status == TimerState.ENDED) TimerControl.stop(s); else TimerControl.toggle(s);
                reopen(); }), ui.cell(46, 1, 0));
            r.addView(ui.button("1분 추가", 15, 0xFF2A2D34, 0xFFFFFFFF, v -> { TimerControl.addMinute(s); reopen(); }), ui.cell(46, 1, 8));
            r.addView(ui.button("종료", 15, 0xFF2A2D34, 0xFFFFFFFF, v -> { TimerControl.stop(s); reopen(); }), ui.cell(46, 1, 8));
            p.addView(r, ui.line(-1, 6));
        }
        TextView info = ui.text(TextUtils.join("\n", status.lines()), 14, 0xFFE4E7EC, false);
        info.setLineSpacing(0, 1.35f);
        p.addView(info, ui.line(-1, 8));
        LinearLayout b = ui.row();
        b.addView(ui.button(Actions.torchOn() ? "손전등 끄기" : "손전등", 14, 0xFF2A2D34, 0xFFFFFFFF, v -> { Actions.torch(s, !Actions.torchOn()); reopen(); }), ui.cell(46, 1, 0));
        if (t.status == TimerState.IDLE) {
            int min = Store.p(s).getInt(Store.LAST_MIN, 5);
            b.addView(ui.button(min + "분 타이머", 14, 0xFF2A2D34, 0xFFFFFFFF, v -> { TimerControl.start(s, "타이머", min); reopen(); }), ui.cell(46, 1, 8));
        }
        b.addView(ui.button("앱 열기", 14, 0xFF2A2D34, 0xFFFFFFFF, v -> { closePanel(); Actions.open(s, new Intent(s, MainActivity.class)); }), ui.cell(46, 1, 8));
        p.addView(b, ui.line(-1, 12));
        p.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE) closePanel(); else stay(); return true; });

        panel = p;
        int w = Math.round(Math.min(m.widthPixels - dp(20), dp(370)));
        int x = Math.round(Math.max(dp(10), Math.min(m.widthPixels - dp(10) - w, hole.x - w / 2f)));
        float below = hole.y + half + dp(8);
        WindowManager.LayoutParams lp = base(x, Math.round(below < m.heightPixels * 0.55f ? below : dp(60)), w, WindowManager.LayoutParams.WRAP_CONTENT, true);
        lp.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        show(p, lp);
        p.setAlpha(0);
        p.animate().alpha(1).setDuration(160).start();
        stay();
        TextView clockView = clock;
        SeekBar seekView = seek;
        panelTick = new Runnable() {
            @Override public void run() {
                if (panel != p) return;
                info.setText(TextUtils.join("\n", status.lines()));
                if (clockView != null) clockView.setText(TimerState.format(Store.timer(s).left(TimerControl.now())));
                float f = RingListener.progress();
                if (seekView != null && !seekView.isPressed() && f >= 0) seekView.setProgress(Math.round(f * 1000));
                handler.postDelayed(this, 1000);
            }
        };
        handler.postDelayed(panelTick, 1000);
    }
    private void reopen() { closePanel(); handler.postDelayed(this::togglePanel, 80); }

    private SeekBar musicRows(Ui ui, LinearLayout p, MediaController mc) {
        MediaMetadata d = mc.getMetadata();
        LinearLayout r = ui.row();
        Bitmap art = d == null ? null : d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null && d != null) art = d.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art != null) {
            ImageView i = new ImageView(ui.c);
            i.setImageBitmap(art);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP);
            r.addView(i, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        }
        TextView name = ui.text(song(mc), 16, 0xFFFFFFFF, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(name, ui.cell(-1, 1, art == null ? 0 : 12));
        p.addView(r);
        SeekBar bar = new SeekBar(ui.c);
        bar.setMax(1000);
        bar.setProgress(Math.round(Math.max(0, RingListener.progress()) * 1000));
        bar.setContentDescription("재생 위치");
        android.content.res.ColorStateList pink = android.content.res.ColorStateList.valueOf(0xFFFF4F9A);
        bar.setProgressTintList(pink);
        bar.setThumbTintList(pink);
        long length = d == null ? 0 : d.getLong(MediaMetadata.METADATA_KEY_DURATION);
        bar.setEnabled(length > 0);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) { if (user) stay(); }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) { mc.getTransportControls().seekTo(length * b.getProgress() / 1000); }
        });
        p.addView(bar, ui.line(36, 4));
        PlaybackState st = mc.getPlaybackState();
        boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
        LinearLayout k = ui.row();
        k.addView(ui.button("이전", 15, 0xFF2A2D34, 0xFFFFFFFF, v -> { mc.getTransportControls().skipToPrevious(); stay(); }), ui.cell(46, 1, 0));
        k.addView(ui.button(playing ? "멈춤" : "재생", 15, 0xFFFF4F9A, 0xFF10151C, v -> {
            if (playing) mc.getTransportControls().pause(); else mc.getTransportControls().play();
            handler.postDelayed(this::reopenIfOpen, 350); }), ui.cell(46, 1, 8));
        k.addView(ui.button("다음", 15, 0xFF2A2D34, 0xFFFFFFFF, v -> { mc.getTransportControls().skipToNext(); handler.postDelayed(this::reopenIfOpen, 700); }), ui.cell(46, 1, 8));
        p.addView(k, ui.line(-1, 4));
        return bar;
    }
    private void reopenIfOpen() { if (panel != null) reopen(); }
}
