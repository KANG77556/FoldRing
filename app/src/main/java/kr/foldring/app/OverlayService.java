package kr.foldring.app;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import java.util.Calendar;
import java.util.Set;

/** 상태 표시줄 위에 링을 그리기 위한 접근성 서비스. 화면 내용이나 입력은 받지 않는다. */
public final class OverlayService extends AccessibilityService
        implements DisplayManager.DisplayListener, SharedPreferences.OnSharedPreferenceChangeListener {
    static OverlayService instance;
    private static final int BATTERY = 0, MUSIC = 1, LESSON = 2, TIMER = 3;
    boolean holeFound;
    /** 지금 화면의 위치 설정 이름 앞부분과, 그 값을 돌려 적용한 횟수 */
    String positionKey = "c_";
    int positionTurn;
    String info = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private OverlayView view;
    private View probe;
    private boolean probing;
    Extras extras;
    private String front = "";
    private boolean home;
    private int wallpaper;
    private Set<String> hiddenApps = java.util.Collections.emptySet();
    private boolean added, expanded, screenOn = true;
    private Boolean lastMain;
    private float battery = 1;
    private boolean charging, barHidden, barSeen, known, sweeping;
    private int source = BATTERY, missed, demo = -1;
    private Schedule schedule;
    private String scheduleText;
    private int lastStatus = TimerState.IDLE;

    private final Runnable refresh = this::layout;
    private final Runnable collapse = () -> { expanded = false; layout(); };
    private final Runnable tick = this::tick;
    private final Runnable charge = new Runnable() {
        @Override public void run() {
            if (!charging || view == null) return;
            if (screenOn && source == BATTERY && view.motion && !view.still && !view.hidden && Store.on(OverlayService.this, Store.CHARGE)) view.sweep();
            handler.postDelayed(this, 10000);
        }
    };
    private final BroadcastReceiver system = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(a)) {
                int max = Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                float level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, max) / (float) max;
                boolean plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                if (level == battery && plugged == charging) return;
                float before = battery; boolean was = charging;
                battery = level; charging = plugged;
                if (known) extras.power(before, level, was, plugged, 0);
                known = true;
                Widgets.update(c);
                refresh();
            } else {
                screenOn = Intent.ACTION_SCREEN_ON.equals(a);
                extras.screen(screenOn);
                if (screenOn) {
                    refresh();
                    if (missed != 0) { int m = missed; missed = 0; handler.postDelayed(() -> pulse(m), 700); }
                    Updater.auto(OverlayService.this);
                }
            }
        }
    };

    @Override protected void onServiceConnected() {
        instance = this;
        Log.i("FoldRing", "connected");
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        view = new OverlayView(this, this::tapped);
        // 상태 표시줄 아래에 맞춰지는 폭 1픽셀 창. 표시줄이 사라지면 위 끝까지 늘어나므로 전체 화면인지 알 수 있다.
        probe = new View(this);
        probe.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        probe.setOnApplyWindowInsetsListener((v, i) -> { handler.post(this::bar); return i; });
        probe.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> handler.post(this::bar));
        extras = new Extras(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(system, f);
        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).registerDisplayListener(this, handler);
        Store.p(this).registerOnSharedPreferenceChangeListener(this);
        TimerControl.restore(this);
        Updater.auto(this);
        refresh();
        if (MainActivity.instance != null) MainActivity.instance.render();
    }
    @Override public void onDestroy() {
        Log.i("FoldRing", "destroyed");
        if (instance == this) {
            instance = null;
            handler.removeCallbacksAndMessages(null);
            remove();
            probe(false);
            extras.close();
            unregisterReceiver(system);
            ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(this);
            Store.p(this).unregisterOnSharedPreferenceChangeListener(this);
            if (MainActivity.instance != null) MainActivity.instance.render();
        }
        super.onDestroy();
    }
    /** 어떤 앱이 앞에 있는지만 본다. 키보드와 시스템 창은 앱이 바뀐 것으로 치지 않는다. */
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        String p = e.getPackageName().toString();
        // 링과 정보 창도 창이므로, 우리 앱은 앱 화면이 열렸을 때만 센다.
        if (p.equals(getPackageName()) && !MainActivity.class.getName().contentEquals(String.valueOf(e.getClassName()))) return;
        if (p.equals("com.samsung.android.app.cocktailbarservice")) return;
        String keyboard = String.valueOf(Settings.Secure.getString(getContentResolver(), "default_input_method"));
        if (p.equals(front) || p.equals("com.android.systemui") || p.equals("android") || keyboard.startsWith(p + "/")) return;
        front = Store.front = p;
        android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        home = r != null && r.activityInfo.packageName.equals(p);
        if (home) wallpaper = Api.wallpaperColor(this);
        refresh();
    }
    /** 사용자가 정한 조건 때문에 링을 감춰야 하는지 */
    private boolean unwanted(boolean main) {
        if (!Store.on(this, main ? Store.ON_MAIN : Store.ON_COVER)) return true;
        if (Store.on(this, Store.HIDE_LOCK) && ((android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked()) return true;
        if (Store.p(this).getStringSet(Store.HIDE_APPS, hiddenApps).contains(front)) return true;
        int kind = Store.on(this, Store.HIDE_GAME) || Store.on(this, Store.HIDE_VIDEO) ? Api.category(this, front) : -1;
        return kind == 0 && Store.on(this, Store.HIDE_GAME) || kind == 2 && Store.on(this, Store.HIDE_VIDEO);
    }
    /** 링 옆에 적을 지금 수업. 없으면 빈 글 */
    String lessonText() {
        Schedule.Part p = lesson();
        return p == null ? "" : p.name + " " + p.minutes(second()) + "분";
    }
    @Override public void onInterrupt() { }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); refresh(); }
    @Override public void onDisplayAdded(int id) { }
    @Override public void onDisplayRemoved(int id) { }
    @Override public void onDisplayChanged(int id) { if (id == Display.DEFAULT_DISPLAY) refresh(); }
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { refresh(); }

    /** 상태 표시줄을 늘 숨겨 쓰는 휴대폰에서 링이 사라지지 않도록, 보인 적이 있을 때만 숨김으로 판단한다. */
    private void bar() {
        if (!probing) return;
        int[] at = new int[2];
        probe.getLocationOnScreen(at);
        boolean visible = at[1] > 0 || Api.statusBarVisible(probe.getRootWindowInsets());
        if (visible) barSeen = true;
        boolean now = !visible && barSeen;
        if (now != barHidden) { Log.i("FoldRing", "full screen " + now); barHidden = now; refresh(); }
    }
    /** 권한을 막 허용하고 돌아왔을 때 감지를 시작한다. */
    void startProbe() { if (!probing) probe(true); }
    private void probe(boolean on) {
        try {
            // 서비스의 창 관리자는 무엇이든 접근성 층에 붙이므로 앱의 것을 쓴다.
            WindowManager below = (WindowManager) getApplicationContext().getSystemService(WINDOW_SERVICE);
            if (probing) { probing = false; below.removeViewImmediate(probe); }
            // 접근성 창은 상태 표시줄보다 위에 있어 표시줄이 사라져도 알 수 없다. 아래쪽에 놓이는 일반 덧창이라야 한다.
            if (!on || !Settings.canDrawOverlays(this)) return;
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(1, WindowManager.LayoutParams.MATCH_PARENT, 2038 /* TYPE_APPLICATION_OVERLAY */,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.setTitle("FoldRingProbe");
            Api.belowStatusBar(lp);
            below.addView(probe, lp);
            probing = true;
            Log.i("FoldRing", "probe on");
        } catch (RuntimeException e) { Log.w("FoldRing", "probe", e); }
    }

    /** 링 창을 다시 붙여 방금 띄운 창보다 위에 오게 한다. */
    void bringUp() { remove(); layoutNow(); }
    void layoutNow() { handler.removeCallbacks(refresh); layout(); }

    /** 접고 펼칠 때 신호가 여러 번 오므로 짧게 모아서 한 번만 다시 배치한다. */
    void refresh() {
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, 60);
    }

    // ---------- 무엇을 보여 줄지 ----------
    private void tick() {
        TimerControl.check(this);
        if (!screenOn || view == null) return;
        boolean had = view.label != null;
        model();
        if (had != (view.label != null)) { refresh(); return; }
        view.invalidate();
        next();
    }
    private void next() {
        handler.removeCallbacks(tick);
        if (!screenOn) return;
        TimerState t = Store.timer(this);
        if (t.status == TimerState.RUNNING) handler.postDelayed(tick, t.left(TimerControl.now()) % 1000 + 5);
        else if (source == MUSIC) handler.postDelayed(tick, 1000);
        else if (Store.on(this, Store.CLASS)) handler.postDelayed(tick, 10000);
    }
    /** 겹치면 타이머, 수업, 음악, 배터리 순으로 하나만 고른다. 알림은 그 위에 잠깐 반짝인다. */
    private void model() {
        TimerState t = Store.timer(this);
        long now = TimerControl.now();
        int number = Store.p(this).getInt(Store.NUMBER, 1);
        int bc = batteryColor();
        Schedule.Part part = Store.on(this, Store.CLASS) ? lesson() : null;
        float song = Store.on(this, Store.MUSIC) ? RingListener.progress() : -1;
        String text = null;
        if (demo >= 0) {
            source = demo;
            float[] v = {battery, 0.4f, 0.7f, 0.55f};
            int[] c = {bc, 0xFFFF4F9A, 0xFF2F9BFF, Store.ringTimer(this)};
            String[] n = {"배터리", "음악", "수업", "타이머"};
            view.value = v[demo]; view.color = c[demo]; text = n[demo];
        } else if (t.active()) {
            source = TIMER; view.value = t.fraction(now); view.color = Store.ringTimer(this);
            if (number == 2) text = TimerState.format(t.left(now));
        } else if (part != null) {
            int s = second();
            source = LESSON; view.value = part.left(s);
            view.color = part.rest ? 0xFF35D6E6 : part.end - s <= 300 ? 0xFFFF8A2A : 0xFF2F9BFF;
            if (number == 2) text = part.minutes(s) + "분";
        } else if (song >= 0) {
            source = MUSIC; view.value = song; view.color = 0xFFFF4F9A;
        } else {
            source = BATTERY; view.value = battery; view.color = bc;
            if (number == 2 || (number == 1 && charging)) text = Math.round(battery * 100) + "%";
        }
        view.label = text;
        boolean two = Store.ringDesign(this) == Design.DOUBLE && source != BATTERY && (source == TIMER || Store.on(this, Store.WITH_BATTERY));
        view.inner = two ? battery : -1;
        view.innerColor = bc;
    }
    private int batteryColor() {
        if (battery <= 0.15f) return 0xFFFF3B30;
        if (Store.on(this, Store.LEVEL) && !charging && battery <= 0.3f) return 0xFFFF9500;
        return Store.ringBattery(this);
    }
    private static int second() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 3600 + c.get(Calendar.MINUTE) * 60 + c.get(Calendar.SECOND);
    }
    /** 월~금에만 시간표를 적용한다. */
    private Schedule.Part lesson() {
        String text = Store.p(this).getString(Store.SCHEDULE, "");
        if (!text.equals(scheduleText)) {
            scheduleText = text;
            try { schedule = Schedule.parse(text); } catch (IllegalArgumentException e) { schedule = null; }
        }
        int day = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        return schedule == null || day == Calendar.SATURDAY || day == Calendar.SUNDAY ? null : schedule.at(second());
    }
    /** 새 알림. 화면이 꺼져 있으면 켤 때 한 번 보여 준다. */
    void pulse(int color) {
        int c = (color | 0xFF000000) == 0xFF000000 ? 0xFFFFFFFF : color | 0xFF000000;
        if (!screenOn) { missed = c; return; }
        if (view != null) view.pulse(c);
    }
    /** 설정의 미리보기: 배터리, 음악, 수업, 타이머, 알림 순서로 보여 준다. */
    void preview() {
        for (int i = 0; i <= 4; i++) {
            int step = i;
            handler.postDelayed(() -> {
                demo = step < 4 ? step : -1;
                layout();
                if (step == 0 && view != null) view.sweep();
                if (step == 4) pulse(0xFFFFC400);
            }, i * 1800L);
        }
    }

    static boolean isMain(DisplayMetrics m) { return Hole.unfolded(m.widthPixels, m.heightPixels, m.density); }

    private void layout() {
        if (view == null) return;
        Display display = wm.getDefaultDisplay();
        DisplayMetrics m = new DisplayMetrics();
        display.getRealMetrics(m);
        boolean main = isMain(m);
        Store.scope = (main && Store.on(this, Store.SPLIT_SCREEN) ? "@m" : "") + (home && Store.on(this, Store.SPLIT_HOME) ? "@h" : "");
        Store.light = home && wallpaper != 0 ? Calc.brightness(wallpaper) > 0.5f
                : (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        TimerState t = Store.timer(this);
        if (lastMain != null && !lastMain && main && t.active() && Store.on(this, Store.BIG) && Store.on(this, Store.AUTO_OPEN)) openApp();
        boolean moved = lastMain == null || lastMain != main;
        if (moved) {
            // 접거나 펼치면 창을 새로 만들어 이전 화면의 위치가 남지 않게 한다.
            remove();
            barHidden = barSeen = false;
            probe(true);
            if (MainActivity.visible && MainActivity.instance != null) handler.post(() -> { if (MainActivity.instance != null) MainActivity.instance.render(); });
        }
        lastMain = main;
        if (t.status != lastStatus) { lastStatus = t.status; if (t.status == TimerState.IDLE) expanded = false; }

        view.motion = Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) > 0;
        model();
        next();
        // 이미 돌고 있으면 그대로 둔다. 다시 배치할 때마다 새로 시작하면 빛이 너무 자주 지나간다.
        if (charging != sweeping) { sweeping = charging; handler.removeCallbacks(charge); if (charging) handler.post(charge); }

        SharedPreferences p = Store.p(this);
        boolean wide = m.widthPixels > m.heightPixels;
        int rotation = display.getRotation();
        // 폴드8 펼친 화면은 처음 본 가로 방향을 바로 세운 방향으로 기억해, 세로로 돌려도 카메라를 따라간다.
        if (main && wide && p.getInt(Store.UPRIGHT, -1) < 0) p.edit().putInt(Store.UPRIGHT, rotation).apply();
        int upright = p.getInt(Store.UPRIGHT, -1);
        int turn = main ? (upright < 0 ? 0 : (rotation - upright + 4) % 4) : rotation;
        Hole h = Api.findHole(display, m.widthPixels, m.heightPixels);
        holeFound = h != null;
        info = m.widthPixels + "x" + m.heightPixels + ", 배율 " + m.density + ", 회전 " + rotation + "/" + upright + (barHidden ? ", 상태줄 숨김" : barSeen ? ", 상태줄 보임" : ", 상태줄 모름") + ", 구멍 " + Api.describe(display);
        if (h == null && main) h = Hole.known(m.widthPixels, m.heightPixels, turn);
        // 카메라 대신 상태 표시줄의 왼쪽, 가운데, 오른쪽에 두기로 했으면 안쪽에 숫자를 넣는다.
        int place = p.getInt(main ? "place_m" : "place_c", 0);
        view.inside = null;
        if (place > 0) {
            float r = 8 * m.density, side = 30 * m.density;
            h = new Hole(place == 1 ? side : place == 2 ? m.widthPixels / 2f : m.widthPixels - side, 18 * m.density, r);
            view.inside = String.valueOf(Math.round(battery * 100));
            turn = 0;
        }
        boolean ended = t.status == TimerState.ENDED;
        if (h == null && (ended || Store.on(this, Store.FORCE)))
            h = new Hole(m.widthPixels * (main ? 0.75f : 0.5f), 18 * m.density, 6 * m.density);
        boolean sideways = !main && m.widthPixels > m.heightPixels && Store.on(this, Store.HIDE_LAND);
        if (h == null || (sideways && !ended)) { info += ", 링 숨김"; remove(); extras.clear(); return; }

        // 손으로 맞춘 값은 바로 세운 화면 기준이므로 화면을 돌리면 같이 돌린다.
        String k = (place > 0 ? "s" : "") + (main ? "m_" : "c_");
        float[] move = Hole.turn(p.getInt(k + "x", 0), p.getInt(k + "y", 0), 0, 0, turn);
        boolean tall = main && !wide && place == 0;
        if (tall) { move[0] += p.getInt("p_x", 0); move[1] += p.getInt("p_y", 0); }
        h = new Hole(h.x + move[0], h.y + move[1], Math.max(2, h.r + p.getInt(k + "r", 0) + (tall ? p.getInt("p_r", 0) : 0)));
        positionKey = tall ? "p_" : k;
        positionTurn = tall ? 0 : turn;
        view.hidden = !ended && !extras.adjusting() && (unwanted(main) || barHidden && Store.on(this, Store.HIDE_FULL));
        boolean night = Store.on(this, Store.NIGHT) && Calc.night(Calendar.getInstance().get(Calendar.HOUR_OF_DAY), p.getInt(Store.NIGHT_FROM, 22), p.getInt(Store.NIGHT_TO, 7));
        view.still = night || App.safe(this) || ((android.os.PowerManager) getSystemService(POWER_SERVICE)).isPowerSaveMode();
        view.setAlpha(night && !ended ? 0.35f : 1);
        boolean pill = ended || (!view.hidden && demo < 0 && Store.ringDesign(this) == Design.CAPSULE && t.active());
        boolean open = pill && (expanded || ended);
        float d = m.density, stroke = Store.ri(this, Store.THICK, 3) * d;

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        lp.setTitle("FoldRing");
        Api.drawOverCutout(lp);
        if (pill) {
            float bar = 2 * (h.r + stroke + 5 * d);
            lp.width = (int) Math.min(m.widthPixels - 16 * d, (open ? 330 : 230) * d);
            lp.height = (int) (open ? bar + 64 * d : bar);
            lp.x = (int) Math.max(8 * d, Math.min(m.widthPixels - 8 * d - lp.width, h.x - lp.width / 2f));
            lp.y = (int) Math.max(0, h.y - bar / 2);
            lp.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
            view.barHeight = bar;
        } else {
            float half = h.r + 2 * (stroke * 1.4f + d) + (Store.ri(this, Store.SHAPE, 0) >= 5 ? 3 * d + stroke * 2 : 3 * d), extra = view.label == null ? 0 : 62 * d;
            boolean right = h.x + half + extra <= m.widthPixels;
            lp.height = (int) Math.ceil(half * 2);
            lp.width = (int) Math.ceil(half * 2 + extra);
            lp.x = Math.round(h.x - half - (right ? 0 : extra));
            view.half = h.r + (view.inner >= 0 ? 2 : 1) * (stroke * 1.4f + d) + 4 * d;
            lp.y = Math.round(h.y - half);
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        info += ", 링 " + Math.round(h.x) + "," + Math.round(h.y) + "," + Math.round(h.r);
        view.planX = lp.x; view.planY = lp.y;
        view.hole = h; view.pill = pill; view.expanded = open;
        view.setImportantForAccessibility(pill ? View.IMPORTANT_FOR_ACCESSIBILITY_YES : View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        try {
            if (added) wm.updateViewLayout(view, lp); else { wm.addView(view, lp); added = true; }
            view.invalidate();
            view.postInvalidateDelayed(400);
            boolean labelRight = view.planX + lp.width / 2f >= h.x;
            extras.place(h, m, view.half, view.label == null ? 0 : labelRight ? 62 * d : -62 * d, !view.hidden && !pill && !App.safe(this), moved);
        } catch (RuntimeException e) { info += ", 창 오류 " + e.getClass().getSimpleName(); Log.e("FoldRing", "overlay", e); }
    }
    private void remove() {
        if (!added) return;
        added = false;
        try { wm.removeViewImmediate(view); } catch (RuntimeException e) { Log.w("FoldRing", "remove", e); }
    }
    private void tapped(int b) {
        handler.removeCallbacks(collapse);
        int status = Store.timer(this).status;
        if (b == OverlayView.OPEN) {
            expanded = true;
            handler.postDelayed(collapse, 5000);
        } else if (b == OverlayView.OUTSIDE) {
            if (status == TimerState.ENDED) return;
            expanded = false;
        } else if (status == TimerState.ENDED) {
            if (b == 0) TimerControl.stop(this); else TimerControl.addMinute(this);
            expanded = false;
        } else {
            if (b == 0) TimerControl.toggle(this); else if (b == 1) TimerControl.addMinute(this); else TimerControl.stop(this);
            handler.postDelayed(collapse, 5000);
        }
        refresh();
    }
    private void openApp() {
        try {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) { Log.w("FoldRing", "open", e); }
    }
}
