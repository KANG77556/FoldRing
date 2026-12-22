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
    private long minute;
    private boolean micSaid, barAway;
    boolean cameraOn() { return !cameras.isEmpty(); }
    boolean micOn() { return recording; }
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
                if (Math.abs(dx) > Math.abs(dy)) { if (!recall()) Actions.run(s, dx < 0 ? "left" : "right"); } else if (dy > 0) down = true;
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
    void clear() { shown = false; stopAdjust(false); hide(side); hide(touch); hide(bar); hide(falling); closePanel(); handler.removeCallbacks(tick); }

    /** 링 자리가 정해질 때마다 불린다. visible이 아니면 모두 감춘다. */
    void place(Hole h, DisplayMetrics metrics, float half, float labelRoom, boolean visible, boolean moved) {
        if (moved) clear();
        m = metrics; hole = h; this.half = half; this.labelRoom = labelRoom;
        if (!visible) { clear(); return; }
        shown = true;
        drawn = "";
        if (Actions.any(s) || on(Store.EV_MUSIC) || on(Store.TIMER_BAR)) {
            float r = Math.max(half, dp(22));
            show(touch, base(Math.round(h.x - r), Math.round(Math.max(0, h.y - r)), Math.round(2 * r), Math.round(h.y + r - Math.max(0, h.y - r)), true));
        } else hide(touch);
        handler.removeCallbacks(tick);
        handler.post(tick);
        music();
        timerBar();
        darkChanged();
        hint(hinting);
    }
    private boolean hinting;
    /** 누르기 동작 설정을 보는 동안 손길을 받는 자리를 색으로 보여 준다. */
    void hint(boolean on) { hinting = on; touch.setBackground(on ? new Ui(s, Design.DOUBLE).round(0x66FF8A2A, 16) : null); }
    void screen(boolean on) {
        screenOn = on;
        handler.removeCallbacks(tick);
        if (on) { quietUntil = System.currentTimeMillis() + 1500; if (shown) handler.post(tick); } else { hide(bar); closePanel(); }
    }
    /** 지금 그려진 옆 정보의 내용. 비우면 다음에 무조건 다시 그린다. */
    private String drawn = "";
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!shown || !screenOn) return;
            long wait = 60050 - System.currentTimeMillis() % 60000;
            boolean any = side.load();
            if (any) {
                float up = Math.max(half, side.line() * 0.7f) + side.line() * side.at.get(ABOVE).size(), down = Math.max(half, side.line() * 0.7f) + side.line() * (side.at.get(BELOW).size() + 0.4f);
                side.top = Math.max(0, hole.y - up);
                // 적힌 것이 그대로면 창을 건드리지 않아 배터리를 아낀다.
                String now = side.sign();
                if (!added.contains(side) || !now.equals(drawn)) { drawn = now; show(side, base(0, Math.round(side.top), m.widthPixels, Math.round(hole.y + down - side.top), false)); }
                wait = Math.min(wait, side.fast ? 1000 : 10000);
            } else hide(side);
            if (Store.ron(s, Store.DOTS)) { s.dots(); wait = Math.min(wait, 15000); }
            if (Store.p(s).getInt("place_m", 0) + Store.p(s).getInt("place_c", 0) > 0 && System.currentTimeMillis() / 60000 != minute) { minute = System.currentTimeMillis() / 60000; s.refresh(); }
            if (on(Store.EV_USE) || Store.on(s, "stMic")) {
                boolean now = Api.recording(s);
                if (now != recording) { recording = now; s.refresh(); }
                else recording = now;
                if (now && !micSaid && on(Store.EV_USE)) event("마이크", "사용 중", 0xFFFF9500, 1, null, 4000);
                micSaid = now;
                wait = Math.min(wait, 5000);
            }
            if (Store.timer(s).active() && on(Store.TIMER_BAR)) { timerBar(); wait = Math.min(wait, 1000); }
            if (RingListener.playing() != null && on(Store.EV_MUSIC) && Store.on(s, Store.MUSIC_KEEP)) {
                music();
                if (added.contains(bar) && bar.body.equals(lastSong)) { bar.value = Math.max(0, RingListener.progress()); bar.invalidate(); }
                wait = Math.min(wait, 2000);
            }
            handler.postDelayed(this, wait);
        }
    };

    static final String[] FONTS = {"휴대폰 글꼴", "좁은 글꼴", "가는 글꼴", "굵은 글꼴", "명조", "고정폭", "필기체"};
    private static final String[] FAMILIES = {"sans-serif", "sans-serif-condensed", "sans-serif-light", "sans-serif-black", "serif", "monospace", "cursive"};
    static final int LEFT = 1, RIGHT = 2, ABOVE = 3, BELOW = 4;

    /** 링의 왼쪽, 오른쪽, 위, 아래에 고른 정보를 그린다. */
    private final class SideView extends View {
        final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Icons icons = new Icons();
        final java.util.ArrayList<java.util.ArrayList<Status.Item>> at = new java.util.ArrayList<>();
        boolean fast;
        /** 이 창의 위쪽 끝(화면 좌표) */
        float top;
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
        SideView(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); for (int i = 0; i < 5; i++) at.add(new java.util.ArrayList<>()); }
        float line() { return dp(Store.ri(s, "sideSize", 13)) * 1.35f; }
        boolean load() {
            for (java.util.ArrayList<Status.Item> l : at) l.clear();
            fast = false;
            boolean any = false;
            java.util.List<String> order = new java.util.ArrayList<>(java.util.Arrays.asList(Store.p(s).getString(Store.SIDE_ORDER, "").split(",")));
            for (String k : Status.KEYS) if (!order.contains(k)) order.add(k);
            for (String k : order) {
                int where = k.isEmpty() ? 0 : Math.max(0, Math.min(4, Store.ri(s, "side_" + k, 0)));
                if (where == 0) continue;
                any = true;
                if (k.equals("speed") || k.equals("watt") || k.equals("rec") || k.equals("timer") || k.equals("clock") && Store.p(s).getInt(Store.CLOCK_FORMAT, 0) == 4) fast = true;
                Status.Item i = status.item(k);
                i.key = k;
                if (!i.text.isEmpty() || i.icons != null && !i.icons.isEmpty()) at.get(where).add(i);
            }
            // 카메라가 화면 끝에 붙어 위쪽에 자리가 없으면 아래로 옮긴다.
            if (hole.y - half < line() * at.get(ABOVE).size()) { at.get(BELOW).addAll(0, at.get(ABOVE)); at.get(ABOVE).clear(); }
            art = Store.on(s, Store.ALBUM) ? cover() : null;
            return any || art != null;
        }
        String sign() {
            StringBuilder b = new StringBuilder().append(top).append('/').append(ink()).append('/').append(artSong).append(art != null);
            boolean turning = false;
            for (int k = 0; k < at.size(); k++) for (Status.Item i : at.get(k)) { b.append('|').append(k).append(i.key).append(i.text).append(i.bars).append(i.icons); turning |= i.icons != null && i.icons.size() > 1; }
            // 자리가 모자라 아이콘을 번갈아 보여 줄 때는 10초마다 바뀐다.
            return turning ? b.append(System.currentTimeMillis() / 10000).toString() : b.toString();
        }
        int ink() {
            int k = Store.ri(s, Store.TEXT_COLOR, 0);
            return k == 1 ? Store.light ? 0xFF10151C : 0xFFFFFFFF : k == 2 ? 0xFF10151C : k == 3 ? Store.ringBattery(s) : k == 4 ? Store.ri(s, "sideInk", 0xFFFFFFFF) : 0xFFFFFFFF;
        }
        @Override protected void onDraw(Canvas c) {
            text.setTypeface(Typeface.create(FAMILIES[Math.max(0, Math.min(FAMILIES.length - 1, Store.ri(s, Store.TEXT_FONT, 0)))], Store.ri(s, Store.TEXT_WEIGHT, 1) == 1 ? Typeface.BOLD : Typeface.NORMAL));
            text.setTextSize(dp(Store.ri(s, "sideSize", 13)));
            float gap = dp(Store.ri(s, Store.SIDE_GAP, 6)), y = hole.y - top, from = hole.x - half - gap - (labelRoom < 0 ? -labelRoom : 0);
            // 눌어붙지 않도록 1분마다 1픽셀 남짓 옮긴다.
            if (Store.on(s, Store.BURN)) c.translate((System.currentTimeMillis() / 60000 % 3 - 1) * dp(0.7f), 0);
            row(c, at.get(RIGHT), hole.x + half + gap + (labelRoom > 0 ? labelRoom : 0), getWidth() - edge(false), y, 1);
            if (art != null && from - art.getWidth() > 0) {
                c.drawBitmap(art, from - art.getWidth(), y - art.getHeight() / 2f, null);
                from -= art.getWidth() + gap;
            }
            row(c, at.get(LEFT), from, edge(true), y, -1);
            stack(c, at.get(ABOVE), y - half - line() * (at.get(ABOVE).size() - 0.4f));
            stack(c, at.get(BELOW), y + half + line() * 0.7f);
        }
        /** 위아래 항목은 한 줄에 하나씩, 화면 밖으로 나가지 않게 안쪽으로 옮긴다. */
        private void stack(Canvas c, List<Status.Item> items, float y) {
            for (Status.Item i : items) {
                float w = Math.min(width(i), getWidth() - dp(20)), x = Math.max(dp(10), Math.min(getWidth() - dp(10) - w, hole.x - w / 2));
                item(c, i, x, y, getWidth() - dp(20));
                y += line();
            }
        }
        private float width(Status.Item i) {
            float n = i.icons == null ? 0 : i.icons.size() * line();
            return n + (i.text.isEmpty() ? 0 : text.measureText(i.text)) + (i.bars >= 0 ? dp(18) : 0);
        }
        /** 휴대폰의 통신사 이름, 알림, 배터리가 있는 양 끝은 비워 둔다. */
        private float edge(boolean left) { return dp(left ? Store.ri(s, Store.SIDE_EDGE, 82) : Store.ri(s, Store.SIDE_EDGE_R, 42)); }
        private void row(Canvas c, List<Status.Item> items, float x, float limit, float y, int dir) {
            for (Status.Item i : items) {
                float room = (limit - x) * dir;
                if (room <= dp(16)) return;
                // 시각이나 날짜가 잘려 엉뚱한 값으로 보이지 않게, 짧은 글은 다 들어갈 때만 쓴다.
                if (i.icons == null && width(i) > room && i.text.length() <= 14) return;
                float w = Math.min(width(i), room);
                item(c, i, dir > 0 ? x : x - w, y, room);
                x += (w + dp(Store.ron(s, Store.SIDE_BG) ? 14 : 8)) * dir;
            }
        }
        private int edgeInk(int ink) { return Calc.brightness(ink) > 0.5f ? 0xCC14181E : 0xCCFFFFFF; }
        private void item(Canvas c, Status.Item i, float x, float y, float room) {
            int ink = ink();
            boolean bg = Store.ron(s, Store.SIDE_BG);
            float w = Math.min(width(i), room);
            if (bg) { fill.setColor(0xFF000000); c.drawRoundRect(x - dp(5), y - line() * 0.6f, x + w + dp(5), y + line() * 0.6f, line() * 0.6f, line() * 0.6f, fill); ink = 0xFFFFFFFF; }
            if (i.icons != null) {
                int fit = Math.max(1, (int) (room / line())), n = i.icons.size(), start = n > fit ? (int) (System.currentTimeMillis() / 10000 % n) : 0;
                for (int k = 0; k < Math.min(fit, n); k++) {
                    int style = Store.ri(s, Store.ICON_STYLE, 0); String key = i.icons.get((start + k) % n);
                    if (!bg && !Store.home && style == 0) for (int q = 0; q < 4; q++) icons.draw(c, key, x + k * line() + (q % 2 == 0 ? dp(0.9f) : -dp(0.9f)), y - line() * 0.45f + (q < 2 ? dp(0.9f) : -dp(0.9f)), line() * 0.9f, edgeInk(ink), 0);
                    icons.draw(c, i.icons.get((start + k) % n), x + k * line(), y - line() * 0.45f, line() * 0.9f, ink, style);
                }
                return;
            }
            String t = TextUtils.ellipsize(i.text, text, room - (i.bars >= 0 ? dp(18) : 0), TextUtils.TruncateAt.END).toString();
            if (!bg) text.setShadowLayer(dp(2), 0, 0, Calc.brightness(ink) > 0.5f ? 0xCC000000 : 0x99FFFFFF);
            if (!bg && !Store.home) {
                // 앱의 배경색은 알 수 없을 때가 많으므로 테두리를 둘러 흰 바탕에서도 읽히게 한다.
                text.setStyle(Paint.Style.STROKE); text.setStrokeJoin(Paint.Join.ROUND); text.setStrokeWidth(dp(2.4f)); text.setColor(edgeInk(ink));
                c.drawText(t, x, y - (text.ascent() + text.descent()) / 2, text);
                text.setStyle(Paint.Style.FILL); text.clearShadowLayer();
            }
            text.setColor(ink);
            c.drawText(t, x, y - (text.ascent() + text.descent()) / 2, text);
            text.clearShadowLayer();
            if (i.bars >= 0) for (int k = 0; k < 4; k++) {
                fill.setColor(k < i.bars ? ink : ink & 0x55FFFFFF);
                float bx = x + w - dp(15) + k * dp(4), bh = dp(4 + 2 * k);
                c.drawRect(bx, y + dp(5) - bh, bx + dp(3), y + dp(5), fill);
            }
        }
    }

    // ---------- 동적 링 ----------
    static final String[] BAR_SHAPES = {"둥근 끝", "조금 둥근 끝", "비스듬한 끝"}, BAR_ANIMS = {"흐르는 빛", "꼬리", "조각", "숨쉬기", "없음"}, MUSIC_ANIMS = {"막대", "점", "물결", "없음"};
    private int barColor() {
        int k = Store.ri(s, Store.BAR_COLOR, 0);
        return k == 1 ? 0xFFF4F6F9 : k == 2 ? status.dark() ? 0xFF000000 : 0xFFF4F6F9 : k == 3 ? Store.ri(s, "barInk", 0xFF1B2A4A) : 0xFF000000;
    }
    private final class BarView extends View {
        String title = "", body = "";
        int color; float value; Runnable tap;
        boolean music;
        final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        final RingPainter ring = new RingPainter();
        final android.graphics.Path path = new android.graphics.Path();
        final RectF rect = new RectF();
        int planX; float downX;
        BarView(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            int back = barColor(), ink = Ui.on(back), kind = Store.ri(s, Store.BAR_SHAPE, 0), lead = Calc.brightness(back) > 0.5f ? Calc.darken(color) : color;
            rect.set(0, 0, w, h);
            text.setStyle(Paint.Style.FILL);
            text.setColor(back);
            if (kind == 2) {
                path.reset(); path.moveTo(h * 0.45f, 0); path.lineTo(w, 0); path.lineTo(w - h * 0.45f, h); path.lineTo(0, h); path.close();
                c.drawPath(path, text);
            } else c.drawRoundRect(rect, kind == 0 ? h / 2 : h * 0.22f, kind == 0 ? h / 2 : h * 0.22f, text);
            float cx = hole.x - planX, cy = h / 2f, line = dp(Store.ri(s, Store.THICK, 3)), edge = hole.r + line + dp(8), pad = dp(kind == 2 ? 20 : 14), r = hole.r + dp(1) + line / 2;
            long t = android.os.SystemClock.uptimeMillis();
            boolean move = Settings.Global.getFloat(s.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) > 0 && !status.saving();
            int anim = Store.ri(s, Store.BAR_ANIM, 0);
            ring.arc(c, cx, cy, r, line, value, lead);
            if (move && anim < 4) { ring.motion(c, new int[]{1, 3, 9, 2}[anim], cx, cy, r, line, Math.max(0.2f, value), t); postInvalidateDelayed(66); }
            float right = w - pad;
            if (music && Store.ri(s, Store.MUSIC_ANIM, 0) < 3) { right -= dp(26); wave(c, right + dp(6), cy, lead, move ? t : 0); if (move) postInvalidateDelayed(66); }
            float l = cx - edge - pad, room = right - cx - edge;
            text.setTextSize(dp(Store.ri(s, Store.BAR_TEXT, 14)));
            float base = cy - (text.ascent() + text.descent()) / 2;
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setColor(lead);
            if (l < dp(50) || room < dp(50)) {
                // 카메라가 가장자리에 있으면 넓은 쪽에 모아 쓴다.
                boolean side = room > l;
                c.drawText(TextUtils.ellipsize(title + "  " + body, text, Math.max(l, room), TextUtils.TruncateAt.END).toString(), side ? cx + edge : pad, base, text);
                return;
            }
            c.drawText(TextUtils.ellipsize(title, text, l, TextUtils.TruncateAt.END).toString(), pad, base, text);
            text.setTypeface(Typeface.DEFAULT);
            text.setColor(ink);
            String b = TextUtils.ellipsize(body, text, room, TextUtils.TruncateAt.END).toString();
            c.drawText(b, right - text.measureText(b), base, text);
        }
        private void wave(Canvas c, float x, float cy, int color, long t) {
            text.setColor(color);
            int kind = Store.ri(s, Store.MUSIC_ANIM, 0);
            for (int i = 0; i < 4; i++) {
                float k = 0.35f + 0.65f * (float) Math.abs(Math.sin(t / 260.0 + i * 1.3)), bx = x + i * dp(5);
                if (kind == 0) c.drawRoundRect(bx, cy - dp(7) * k, bx + dp(3), cy + dp(7) * k, dp(1.5f), dp(1.5f), text);
                else if (kind == 1) c.drawCircle(bx + dp(1.5f), cy, dp(2.4f) * k, text);
                else c.drawCircle(bx + dp(1.5f), cy + dp(5) * (float) Math.sin(t / 220.0 + i), dp(1.8f), text);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) downX = e.getX();
            if (e.getAction() == MotionEvent.ACTION_UP) {
                Runnable r = tap;
                boolean swipe = Math.abs(e.getX() - downX) > dp(30);
                if (swipe && body.equals(lastSong)) dismissed = lastSong;
                if (swipe) barAway = true;
                fold();
                if (!swipe) { performClick(); if (r != null) r.run(); else togglePanel(); }
            }
            return true;
        }
        @Override public boolean performClick() { return super.performClick(); }
    }
    /** 옆으로 밀어 치운 음악·타이머 바를 다시 부른다. 되살릴 것이 없으면 false */
    private boolean recall() {
        if (!barAway) return false;
        barAway = false; dismissed = "";
        music(); timerBar();
        return added.contains(bar);
    }
    /** 타이머가 도는 동안 바를 펼쳐 둔다. */
    void timerBar() {
        TimerState t = Store.timer(s);
        boolean mine = added.contains(bar) && bar.title.equals("타이머");
        if (!on(Store.TIMER_BAR) || !t.active() || barAway) { if (mine) fold(); return; }
        if (added.contains(bar) && !mine) return;
        String left = TimerState.format(t.left(TimerControl.now()));
        if (mine) { bar.body = left; bar.value = t.fraction(TimerControl.now()); bar.invalidate(); }
        else event("타이머", left, Store.ringTimer(s), t.fraction(TimerControl.now()), this::togglePanel, 0);
    }
    private final Runnable foldBar = this::fold;
    private void fold() { handler.removeCallbacks(foldBar); hide(bar); }

    /** 링이 옆으로 펼쳐지며 소식을 알린다. time이 0이면 다른 소식이 올 때까지 남는다. */
    void event(String title, String body, int color, float value, Runnable tap, int time) {
        if (!shown || !screenOn || !Store.ron(s, Store.DYN) || System.currentTimeMillis() < quietUntil || panel != null || sheet != null) {
            Log.i("FoldRing", "event skipped shown=" + shown + " screen=" + screenOn + " quiet=" + (quietUntil - System.currentTimeMillis()) + " panel=" + (panel != null));
            return;
        }
        Log.i("FoldRing", "event " + color);
        float h = 2 * (half + dp(1)), w = Math.min(m.widthPixels - dp(16), dp(new int[]{240, 290, 340, 420, 520}[Math.max(0, Math.min(4, Store.ri(s, Store.BAR_LEN, 2)))]));
        float x = Math.max(dp(8), Math.min(m.widthPixels - dp(8) - w, hole.x - w / 2));
        boolean fresh = !added.contains(bar);
        bar.title = title; bar.body = body; bar.color = color; bar.value = value; bar.tap = tap; bar.planX = Math.round(x);
        bar.music = title.equals("재생 중");
        bar.setContentDescription(title + " " + body);
        show(bar, base(Math.round(x), Math.round(hole.y - h / 2), Math.round(w), Math.round(h), true));
        if (fresh) { bar.setPivotX(hole.x - x); bar.setScaleX(0.3f); bar.setAlpha(0); bar.animate().scaleX(1).alpha(1).setDuration(220).start(); }
        handler.removeCallbacks(foldBar);
        if (time > 0) handler.postDelayed(foldBar, time);
    }
    private boolean on(String key) { return Store.ron(s, Store.DYN) && Store.on(s, key); }

    void power(float before, float now, boolean was, boolean is, int color) {
        if (!on(Store.EV_POWER)) return;
        String p = Math.round(now * 100) + "%";
        if (is && !was) handler.postDelayed(() -> {
            String full = status.full();
            event("충전 " + p, status.watts() + (full.isEmpty() ? "" : " · " + full), 0xFF2FE07F, now, null, 20000);
        }, 2500);
        else if (is && now >= 1 && before < 1) event("충전 완료", p, 0xFF2FE07F, 1, null, 5000);
        else if (!is && now <= 0.15f && before > 0.15f) event("배터리 부족", p, 0xFFFF3B30, now, null, 6000);
    }
    private boolean locked() { return ((KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked(); }
    private int seconds(String key, int def) { return new int[]{3, 5, 8, 15, 30}[Math.max(0, Math.min(4, Store.p(s).getInt(key, def)))] * 1000; }
    /** 알림 내용 표시를 켰을 때만 불린다. 잠긴 화면에서는 따로 허용하지 않으면 앱 이름만 보여 준다. */
    void notification(RingListener.Note n) {
        if (!on(Store.EV_NOTI)) return;
        boolean secret = locked() && !Store.on(s, Store.LOCK_TEXT);
        int how = Store.p(s).getInt(Store.NOTI_OPEN, 0);
        if (how == 2 && !secret) { openNotes(seconds(Store.WIN_TIME, 1)); return; }
        event(n.app, secret ? "새 알림" : how == 1 ? "눌러서 보기 ›" : (n.title + " " + n.text).trim(), n.color, 1, secret ? null : () -> openNotes(0), seconds(Store.NOTI_TIME, 1));
    }
    private int noteAt;
    /** 알림을 한 건씩 보여 주는 창. 옆으로 밀거나 버튼으로 넘긴다. time이 0이면 8초 뒤에 닫힌다. */
    void openNotes(int time) {
        closePanel(); fold();
        if (!shown) return;
        noteAt = 0;
        notes(time > 0 ? time : 8000);
    }
    private void notes(int time) {
        List<RingListener.Note> all = RingListener.notes();
        Ui ui = panelUi();
        LinearLayout p = panelBox(ui);
        if (locked() && !Store.on(s, Store.LOCK_TEXT) || all.isEmpty()) {
            p.addView(ui.text(all.isEmpty() ? Store.on(s, Store.EV_NOTI) ? "새 알림이 없습니다." : "'동적 링'에서 '새 알림의 제목과 내용'을 켜면 여기에서 볼 수 있습니다." : "잠금을 풀면 볼 수 있습니다.", 15, panelInk(), false));
            openPanel(p, 4000);
            return;
        }
        noteAt = (noteAt % all.size() + all.size()) % all.size();
        RingListener.Note n = all.get(noteAt);
        p.addView(ui.text(n.app + "   " + (noteAt + 1) + "/" + all.size(), 14, Calc.brightness(barColor()) > 0.5f ? Calc.darken(n.color) : n.color, true));
        if (!n.title.isEmpty()) p.addView(ui.text(n.title, 17, panelInk(), true), ui.line(-1, 4));
        TextView body = ui.text(n.text, 15, panelInk(), false);
        body.setMaxLines(1 + Math.max(0, Math.min(5, Store.p(s).getInt(Store.NOTI_LINES, 2))));
        body.setEllipsize(TextUtils.TruncateAt.END);
        p.addView(body, ui.line(-1, 4));
        LinearLayout r = ui.row();
        if (all.size() > 1) r.addView(panelButton(ui, "‹", () -> { noteAt--; swap(time); }), ui.cell(46, 0.6f, 0));
        r.addView(panelButton(ui, "지우기", () -> { RingListener.dismiss(n.key); handler.postDelayed(() -> swap(time), 250); }), ui.cell(46, 1, all.size() > 1 ? 8 : 0));
        r.addView(panelButton(ui, "열기", () -> { closePanel(); try { if (n.open != null) n.open.send(); } catch (PendingIntent.CanceledException e) { Log.w("FoldRing", "noti", e); } }), ui.cell(46, 1, 8));
        if (all.size() > 1) r.addView(panelButton(ui, "›", () -> { noteAt++; swap(time); }), ui.cell(46, 0.6f, 8));
        p.addView(r, ui.line(-1, 12));
        float[] down = new float[1];
        p.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_OUTSIDE) closePanel();
            else if (e.getAction() == MotionEvent.ACTION_DOWN) { down[0] = e.getRawX(); stay(); }
            else if (e.getAction() == MotionEvent.ACTION_UP && Math.abs(e.getRawX() - down[0]) > dp(40)) { noteAt += e.getRawX() < down[0] ? 1 : -1; swap(time); }
            return true;
        });
        openPanel(p, time);
    }
    private void swap(int time) { closePanel(); notes(Math.max(8000, time)); }

    // ---------- 창 공통 ----------
    private int panelInk() { return Ui.on(barColor()); }
    private Ui panelUi() { return new Ui(new ContextThemeWrapper(s, R.style.App), Design.DOUBLE); }
    private int panelCard() { return Calc.brightness(barColor()) > 0.5f ? 0xFFDDE2EA : 0xFF2A2D34; }
    private View panelButton(Ui ui, String t, Runnable r) { return ui.button(t, 14, panelCard(), Ui.on(panelCard()), v -> r.run()); }
    private LinearLayout panelBox(Ui ui) {
        LinearLayout p = ui.column();
        int back = barColor();
        p.setBackground(ui.round(back == 0xFF000000 ? 0xFF101114 : back, Store.ri(s, Store.BAR_SHAPE, 0) == 0 ? 26 : 12));
        p.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16));
        p.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE) closePanel(); else stay(); return true; });
        return p;
    }
    private void openPanel(LinearLayout p, int time) {
        panel = p;
        int w = Math.round(Math.min(m.widthPixels - dp(20), dp(370)));
        int x = Math.round(Math.max(dp(10), Math.min(m.widthPixels - dp(10) - w, hole.x - w / 2f)));
        float below = hole.y + half + dp(8);
        WindowManager.LayoutParams lp = base(x, Math.round(below < m.heightPixels * 0.55f ? below : dp(60)), w, WindowManager.LayoutParams.WRAP_CONTENT, true);
        lp.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        show(p, lp);
        p.setAlpha(0);
        p.animate().alpha(1).setDuration(160).start();
        handler.removeCallbacks(closeLater);
        handler.postDelayed(closeLater, time);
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
        barAway = false;
        event("재생 중", song, 0xFFFF4F9A, Math.max(0, RingListener.progress()), this::togglePanel, keep ? 0 : 4000);
    }
    static String song(MediaController c) {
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
                level("소리", v / 100f, 0xFF2F9BFF);
                return;
            }
            if (!on(Store.EV_MODE)) return;
            if (Store.p(s).getInt(Store.MODE_STYLE, 0) == 0) {
                String sound = status.sound();
                if (a.equals(AudioManager.RINGER_MODE_CHANGED_ACTION)) drop(sound.equals("무음") ? "mute" : sound.isEmpty() ? "sound" : "vibrate", true);
                else if (a.endsWith("INTERRUPTION_FILTER_CHANGED")) drop("quiet", status.quiet());
                else if (a.endsWith("POWER_SAVE_MODE_CHANGED")) drop("save", status.saving());
                else drop("plane", status.airplane());
                return;
            }
            if (a.equals(AudioManager.RINGER_MODE_CHANGED_ACTION)) event("소리 모드", status.sound().isEmpty() ? "소리" : status.sound(), 0xFFFFC400, 1, null, 2500);
            else if (a.endsWith("INTERRUPTION_FILTER_CHANGED")) event("방해금지", status.quiet() ? "켜짐" : "꺼짐", 0xFFB79BFF, status.quiet() ? 1 : 0, null, 2500);
            else if (a.endsWith("POWER_SAVE_MODE_CHANGED")) event("절전 모드", status.saving() ? "켜짐" : "꺼짐", 0xFFFFC400, status.saving() ? 1 : 0, null, 2500);
            else event("비행기 모드", status.airplane() ? "켜짐" : "꺼짐", 0xFF35D6E6, status.airplane() ? 1 : 0, null, 2500);
        }
    };
    private void level(String name, float v, int color) {
        if (!shown || !screenOn || System.currentTimeMillis() < quietUntil) return;
        if (Store.p(s).getInt(Store.LEVEL_STYLE, 0) == 0) s.show(Math.round(v * 100) + "%", v, color, 1500); else event(name, Math.round(v * 100) + "%", color, v, null, 1500);
    }
    private Boolean wasDark;
    /** 다크 모드는 따로 신호가 없어 화면을 다시 배치할 때 비교한다. */
    private void darkChanged() {
        boolean now = status.dark();
        if (wasDark != null && wasDark != now && on(Store.EV_MODE)) { if (Store.p(s).getInt(Store.MODE_STYLE, 0) == 0) drop("dark", now); else event("다크 모드", now ? "켜짐" : "꺼짐", 0xFF9FA8FF, now ? 1 : 0, null, 2500); }
        wasDark = now;
    }
    private View falling;
    /** 바뀐 모드의 아이콘이 링에서 아래로 떨어지며 사라진다. 꺼질 때는 흐린 색에 빗금을 긋는다. */
    void drop(String key, boolean on) {
        if (!shown || !screenOn || System.currentTimeMillis() < quietUntil || sheet != null) return;
        hide(falling);
        Icons icons = new Icons();
        long start = android.os.SystemClock.uptimeMillis();
        int z = Math.round(dp(30)), far = Math.round(dp(64));
        View v = new View(s) {
            @Override protected void onDraw(Canvas c) {
                float k = Math.min(1, (android.os.SystemClock.uptimeMillis() - start) / 1300f), y = far * (1 - (1 - k) * (1 - k));
                c.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * (k < 0.7f ? 1 : (1 - k) / 0.3f)));
                Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
                q.setColor(0xE6101114); c.drawCircle(getWidth() / 2f, y + z / 2f, z / 2f, q);
                icons.draw(c, key, getWidth() / 2f - z * 0.3f, y + z * 0.2f, z * 0.6f, on ? 0xFFFFFFFF : 0xFF8A93A0, Store.ri(s, Store.ICON_STYLE, 0));
                if (!on) { q.setColor(0xFFFFFFFF); q.setStrokeWidth(dp(2)); c.drawLine(getWidth() / 2f - z * 0.28f, y + z * 0.22f, getWidth() / 2f + z * 0.28f, y + z * 0.78f, q); }
                c.restore();
                if (k < 1) postInvalidateDelayed(16); else handler.post(() -> hide(this));
            }
        };
        falling = v;
        show(v, base(Math.round(hole.x - z), Math.round(hole.y + half - dp(6)), z * 2, far + z, false));
    }
    private final ContentObserver bright = new ContentObserver(handler) {
        @Override public void onChange(boolean self) {
            // 자동 밝기에서는 끊임없이 바뀌므로 손으로 조절할 때만 보여 준다.
            if (!on(Store.EV_LEVEL) || Settings.System.getInt(s.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0) != 0) return;
            float v = Math.min(1, Settings.System.getInt(s.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 0) / 255f);
            level("밝기", v, 0xFFFFC400);
        }
    };
    private final CameraManager.AvailabilityCallback camera = new CameraManager.AvailabilityCallback() {
        @Override public void onCameraUnavailable(String id) {
            boolean first = cameras.isEmpty();
            cameras.add(id);
            if (first) s.refresh();
            if (first && on(Store.EV_USE)) event("카메라", "사용 중", 0xFF2FE07F, 1, null, 3000);
        }
        @Override public void onCameraAvailable(String id) { if (cameras.remove(id) && cameras.isEmpty()) s.refresh(); }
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
        r.addView(ui.button("취소", 17, panelCard(), Ui.on(panelCard()), v -> stopAdjust(true)), ui.cell(56, 1, 0));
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
        Ui ui = panelUi();
        LinearLayout p = panelBox(ui);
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
            r.addView(ui.button("1분 추가", 15, panelCard(), Ui.on(panelCard()), v -> { TimerControl.addMinute(s); reopen(); }), ui.cell(46, 1, 8));
            r.addView(ui.button("종료", 15, panelCard(), Ui.on(panelCard()), v -> { TimerControl.stop(s); reopen(); }), ui.cell(46, 1, 8));
            p.addView(r, ui.line(-1, 6));
        }
        TextView info = ui.text(TextUtils.join("\n", status.lines()), 14, panelInk(), false);
        info.setLineSpacing(0, 1.35f);
        p.addView(info, ui.line(-1, 8));
        LinearLayout b = ui.row();
        b.addView(ui.button(Actions.torchOn() ? "손전등 끄기" : "손전등", 14, panelCard(), Ui.on(panelCard()), v -> { Actions.torch(s, !Actions.torchOn()); reopen(); }), ui.cell(46, 1, 0));
        if (t.status == TimerState.IDLE) {
            int min = Store.p(s).getInt(Store.LAST_MIN, 5);
            b.addView(ui.button(min + "분 타이머", 14, panelCard(), Ui.on(panelCard()), v -> { TimerControl.start(s, "타이머", min); reopen(); }), ui.cell(46, 1, 8));
        }
        b.addView(ui.button("앱 열기", 14, panelCard(), Ui.on(panelCard()), v -> { closePanel(); Actions.open(s, new Intent(s, MainActivity.class)); }), ui.cell(46, 1, 8));
        p.addView(b, ui.line(-1, 12));
        openPanel(p, 8000);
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
        TextView name = ui.text(song(mc), 16, panelInk(), true);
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
        k.addView(ui.button("이전", 15, panelCard(), Ui.on(panelCard()), v -> { mc.getTransportControls().skipToPrevious(); stay(); }), ui.cell(46, 1, 0));
        k.addView(ui.button(playing ? "멈춤" : "재생", 15, 0xFFFF4F9A, 0xFF10151C, v -> {
            if (playing) mc.getTransportControls().pause(); else mc.getTransportControls().play();
            handler.postDelayed(this::reopenIfOpen, 350); }), ui.cell(46, 1, 8));
        k.addView(ui.button("다음", 15, panelCard(), Ui.on(panelCard()), v -> { mc.getTransportControls().skipToNext(); handler.postDelayed(this::reopenIfOpen, 700); }), ui.cell(46, 1, 8));
        int jump = new int[]{5, 10, 15, 30}[Math.max(0, Math.min(3, Store.p(s).getInt(Store.SEEK_SEC, 1)))] * 1000;
        for (int side = 0; side < 2; side++) {
            int sign = side == 0 ? -1 : 1;
            View b = k.getChildAt(side == 0 ? 0 : 2);
            b.setOnLongClickListener(v -> {
                new Runnable() {
                    @Override public void run() {
                        if (!b.isPressed() || panel == null) return;
                        long now = (long) (RingListener.progress() * length);
                        if (length > 0 && now >= 0) mc.getTransportControls().seekTo(Math.max(0, Math.min(length, now + sign * jump)));
                        stay();
                        handler.postDelayed(this, 700);
                    }
                }.run();
                return true;
            });
        }
        p.addView(k, ui.line(-1, 4));
        // 반복, 섞기처럼 음악 앱이 스스로 내놓은 버튼
        if (st != null && !st.getCustomActions().isEmpty()) {
            LinearLayout more = ui.row();
            for (PlaybackState.CustomAction x : st.getCustomActions()) {
                if (more.getChildCount() == 3) break;
                more.addView(panelButton(ui, String.valueOf(x.getName()), () -> { mc.getTransportControls().sendCustomAction(x, null); handler.postDelayed(this::reopenIfOpen, 400); }), ui.cell(42, 1, more.getChildCount() == 0 ? 0 : 8));
            }
            p.addView(more, ui.line(-1, 8));
        }
        return bar;
    }
    private void reopenIfOpen() { if (panel != null) reopen(); }
}
