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
    private static final int BATTERY = 0, MUSIC = 1, LESSON = 2, TIMER = 3, LEVEL = 4;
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
    private Boolean darkText;
    private final java.util.Map<String, Hole> seats = new java.util.HashMap<>();
    private Set<String> hiddenApps = java.util.Collections.emptySet();
    private boolean added, expanded, screenOn = true;
    private Boolean lastMain;
    private float battery = 1;
    private boolean charging, barHidden, barSeen, known, sweeping;
    private long overrideUntil;
    private float overrideValue;
    private int overrideColor;
    private String overrideText;
    private Boolean seenLight;
    private long peeked;
    private boolean fast;
    private final Runnable peek = this::peek;
    private int source = BATTERY, missed, demo = -1;
    private Schedule schedule;
    private String scheduleText;
    private int lastStatus = TimerState.IDLE;

    private final Runnable refresh = this::layout;
    private final Runnable collapse = () -> { expanded = false; layout(); };
    private final Runnable tick = this::tick;
    /** 자동 꾸밈이 바뀌는 때. 화면이 꺼진 동안에는 맞추지 않고, 켜질 때 한 번에 맞춘다. */
    private final Runnable autoTick = () -> {
        refresh();
        if (MainActivity.visible && MainActivity.instance != null) MainActivity.instance.render();
    };
    private final Runnable charge = new Runnable() {
        @Override public void run() {
            if (!charging || view == null || !screenOn) return;
            if (source == BATTERY && view.motion && !view.still && !view.hidden && Store.on(OverlayService.this, Store.CHARGE)) view.sweep();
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
                if (!plugged) fast = false;
                if (known) extras.power(before, level, was, plugged, 0);
                known = true;
                App.battery(c, Math.round(level * 100), plugged);
                Widgets.update(c);
                refresh();
            } else if (Intent.ACTION_TIME_TICK.equals(a)) {
                Widgets.tick(c);
            } else if (Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) {
                autoTick.run();
                Widgets.update(c);
            } else if (Intent.ACTION_USER_PRESENT.equals(a)) {
                // 잠금을 풀고 같은 화면으로 돌아오면 앱이 바뀌었다는 신호가 없으므로 여기서 다시 그린다.
                refresh();
            } else {
                screenOn = Intent.ACTION_SCREEN_ON.equals(a);
                handler.removeCallbacks(charge);
                if (screenOn && charging) handler.postDelayed(charge, 10000);
                extras.screen(screenOn);
                if (screenOn) {
                    refresh();
                    Widgets.tick(c);
                    if (missed != 0) { int m = missed; missed = 0; handler.postDelayed(() -> pulse(m), 700); }
                    Updater.auto(OverlayService.this);
                }
            }
        }
    };

    @Override protected void onServiceConnected() {
        instance = this;
        Log.i("FoldRing", "connected");
        App.ringLog(this, "링 서비스 시작");
        { Status s = new Status(this); App.battery(this, s.percent(), s.plugged()); s.close(); }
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
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(system, f);
        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).registerDisplayListener(this, handler);
        Store.p(this).registerOnSharedPreferenceChangeListener(this);
        TimerControl.restore(this);
        listen();
        Updater.auto(this);
        refresh();
        if (MainActivity.instance != null) MainActivity.instance.render();
    }
    @Override public void onDestroy() {
        Log.i("FoldRing", "destroyed");
        App.ringLog(this, "사라짐: 접근성에서 꺼지거나 앱이 업데이트됨");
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
        Widgets.update(this);
        super.onDestroy();
    }
    /** 어떤 앱이 앞에 있는지만 본다. 키보드와 시스템 창은 앱이 바뀐 것으로 치지 않는다. */
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED) { peekLater(900); return; }
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        String p = e.getPackageName().toString();
        // 링과 정보 창도 창이므로, 우리 앱은 앱 화면이 열렸을 때만 센다.
        if (p.equals(getPackageName()) && !MainActivity.class.getName().contentEquals(String.valueOf(e.getClassName()))) return;
        if (p.equals("com.samsung.android.app.cocktailbarservice")) return;
        String keyboard = String.valueOf(Settings.Secure.getString(getContentResolver(), "default_input_method"));
        if (p.equals(front) || p.equals("com.android.systemui") || p.equals("android") || keyboard.startsWith(p + "/")) return;
        android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        boolean launcher = r != null && r.activityInfo.packageName.equals(p);
        // 팝업이나 떠 있는 작은 창은 앱이 바뀐 것이 아니다. 화면(액티비티)이 열렸을 때만 센다.
        if (!launcher && !activity(p, e.getClassName())) return;
        front = Store.front = p;
        Store.home = false;
        seenLight = null; // 앞 화면에서 잰 밝기는 버리고 새로 잰다
        home = Store.home = launcher;
        if (home) { wallpaper = Api.wallpaperColor(this); darkText = Api.wallpaperDarkText(this); }
        peekLater(500);
        refresh();
    }
    private boolean activity(String pkg, CharSequence name) {
        if (name == null) return false;
        try { getPackageManager().getActivityInfo(new android.content.ComponentName(pkg, name.toString()), 0); return true; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return false; }
    }
    /** 배경 맞추기를 켰을 때만 쓴다. 링 둘레 밝기만 재고 그림은 바로 버린다. 5초에 한 번까지, 절전 중에는 쉰다. */
    private void peekLater(long wait) {
        if (!Store.on(this, Store.MATCH_BG)) return;
        handler.removeCallbacks(peek);
        handler.postDelayed(peek, Math.max(wait, peeked + 5000 - System.currentTimeMillis()));
    }
    private void peek() {
        if (!screenOn || !added || view.pill || view.hidden || extras.status.saving()) return;
        peeked = System.currentTimeMillis();
        Hole h = view.hole;
        int far = Math.round(view.half + 10 * getResources().getDisplayMetrics().density), x = Math.round(h.x), y = Math.round(h.y);
        Api.peek(this, new android.graphics.Rect(x - far, Math.max(0, y - far), x + far, y + far), b -> {
            long sum = 0; int n = 0;
            for (int i = 0; i < b.getWidth(); i += 3) for (int k = 0; k < b.getHeight(); k += 3) {
                double d = Math.hypot(i - b.getWidth() / 2.0, k - Math.min(far, y));
                if (d < view.half) continue;
                sum += Math.round(Calc.brightness(b.getPixel(i, k)) * 1000); n++;
            }
            if (n == 0) return;
            float bright = sum / n / 1000f;
            handler.post(() -> { boolean light = Calc.bright(bright, seenLight != null && seenLight); Log.i("FoldRing", "background light " + light + " " + bright); if (seenLight == null || seenLight != light) { seenLight = light; refresh(); } });
        });
    }
    /** 스크롤 신호는 배경 맞추기를 켰을 때만 받는다. */
    private void listen() {
        boolean on = Store.on(this, Store.MATCH_BG);
        android.accessibilityservice.AccessibilityServiceInfo i = getServiceInfo();
        if (i == null) return;
        i.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | (on ? AccessibilityEvent.TYPE_VIEW_SCROLLED : 0);
        setServiceInfo(i);
        if (on) peekLater(300); else seenLight = null;
    }
    /** 소리나 밝기를 바꿀 때 링이 잠깐 그 크기를 보여 준다. */
    void show(String text, float value, int color, int time) {
        overrideText = text; overrideValue = value; overrideColor = color; overrideUntil = System.currentTimeMillis() + time;
        layoutNow();
        handler.postDelayed(refresh, time + 30);
    }
    void dots() { boolean had = view.bars >= 0; signal(); if (had != view.bars >= 0) refresh(); else view.invalidate(); }
    private void signal() {
        boolean on = Store.ron(this, Store.DOTS);
        Status.Item i = on ? extras.status.item("signal") : null;
        view.bars = i == null ? -1 : Math.max(0, i.bars);
        view.bars2 = on ? extras.status.second() : -1;
        view.dotColor = Store.light && (Store.on(this, Store.AUTO_COLOR) || Store.on(this, Store.MATCH_BG)) ? 0xFF10151C : 0xFFFFFFFF;
    }
    /** 사용자가 정한 조건 때문에 링을 감춰야 하는지 */
    /** 설정에 따라 링을 숨길 이유. 없으면 null */
    private String unwanted(boolean main) {
        if (!Store.on(this, main ? Store.ON_MAIN : Store.ON_COVER) || !Store.ron(this, Store.RING_ON)) return "설정에서 이 화면의 링을 끔";
        if (home && Store.on(this, Store.HIDE_HOME)) return "홈 화면에서 숨기기";
        if (Store.on(this, Store.HIDE_BANK) && Calc.finance(front)) return "은행·결제 앱에서 숨기기 (" + front + ")";
        if (Store.on(this, Store.HIDE_LOCK) && ((android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked()) return "잠금 화면에서 숨기기";
        if (Store.p(this).getStringSet(Store.HIDE_APPS, hiddenApps).contains(front)) return "숨길 앱으로 고름 (" + front + ")";
        int kind = Store.on(this, Store.HIDE_GAME) || Store.on(this, Store.HIDE_VIDEO) ? Api.category(this, front) : -1;
        return kind == 0 && Store.on(this, Store.HIDE_GAME) ? "게임에서 숨기기 (" + front + ")" : kind == 2 && Store.on(this, Store.HIDE_VIDEO) ? "영상 앱에서 숨기기 (" + front + ")" : null;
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
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { if (Store.MATCH_BG.equals(key)) listen(); refresh(); }

    /** 상태 표시줄을 늘 숨겨 쓰는 휴대폰에서 링이 사라지지 않도록, 보인 적이 있을 때만 숨김으로 판단한다. */
    private void bar() {
        if (!probing) return;
        int[] at = new int[2];
        probe.getLocationOnScreen(at);
        boolean visible = at[1] > 0 || Api.statusBarVisible(probe.getRootWindowInsets());
        if (visible) barSeen = true;
        boolean now = !visible && barSeen;
        handler.removeCallbacks(hideBar);
        if (now == barHidden) return;
        // 화면이 바뀌는 사이 잠깐 숨는 일이 많으므로, 숨은 채로 이어질 때만 전체 화면으로 본다. 다시 보이면 바로 따른다.
        if (now) handler.postDelayed(hideBar, 700); else { Log.i("FoldRing", "full screen false"); barHidden = false; refresh(); }
    }
    private final Runnable hideBar = () -> { Log.i("FoldRing", "full screen true"); barHidden = true; refresh(); };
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
        // 배터리 %를 링 옆 정보로 따로 골랐으면 같은 숫자를 두 번 쓰지 않는다.
        int number = Store.ri(this, "side_battery", 0) > 0 ? 0 : Store.p(this).getInt(Store.NUMBER, 1);
        int bc = batteryColor();
        view.warn = !charging && battery * 100 <= lowAt() && Store.on(this, Store.STATES[0]) || extras.status.heat() >= 43 && Store.on(this, Store.STATES[1]);
        Schedule.Part part = Store.on(this, Store.CLASS) ? lesson() : null;
        float song = Store.on(this, Store.MUSIC) ? RingListener.progress() : -1;
        String text = null;
        boolean over = System.currentTimeMillis() < overrideUntil;
        if (over) { source = LEVEL; view.value = overrideValue; view.color = overrideColor; text = overrideText; }
        else if (demo >= 0) {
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
        boolean two = Store.ringDesign(this) == Design.DOUBLE && source != BATTERY && source != LEVEL && (source == TIMER || Store.on(this, Store.WITH_BATTERY));
        view.inner = two ? battery : -1;
        view.innerColor = bc;
        view.gap = Store.ron(this, Store.GAP) && source == BATTERY ? String.valueOf(Math.round(battery * 100)) : null;
        view.blink = source == BATTERY && !charging && battery * 100 <= lowAt() && Store.on(this, Store.LOW_BLINK) && !view.still;
        signal();
    }
    int lowAt() { return new int[]{5, 10, 15, 20, 25, 30}[Math.max(0, Math.min(5, Store.p(this).getInt(Store.LOW_AT, 2)))]; }
    /** 상태별 색. 여러 가지가 겹치면 목록의 위쪽이 이긴다. */
    private int batteryColor() {
        int own = Store.ringBattery(this);
        boolean full = charging && extras.status.full100();
        if (charging && !fast && !full) fast = extras.status.power(true) >= 10;
        float heat = extras.status.heat();
        boolean[] now = {!charging && battery * 100 <= lowAt(), heat >= 43, heat <= 5, extras.cameraOn(), extras.micOn(), full, charging && fast, charging};
        for (int i = 0; i < now.length; i++) if (now[i] && Store.on(this, Store.STATES[i])) return Store.stateColor(this, i);
        return Store.on(this, Store.LEVEL) && !charging && battery <= 0.3f ? 0xFFFF9500 : own;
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
        Auto.update(this);
        handler.removeCallbacks(autoTick);
        if (screenOn && Auto.next > 0) handler.postDelayed(autoTick, Math.max(200, Auto.next * 60000 - System.currentTimeMillis() + 200));
        Display display = wm.getDefaultDisplay();
        DisplayMetrics m = new DisplayMetrics();
        display.getRealMetrics(m);
        boolean main = isMain(m);
        Store.scope = (main && Store.on(this, Store.SPLIT_SCREEN) ? "@m" : "") + (m.widthPixels > m.heightPixels && Store.on(this, Store.SPLIT_TURN) ? "@l" : "") + (home && Store.on(this, Store.SPLIT_HOME) ? "@h" : "");
        Store.light = home && darkText != null ? darkText : home && wallpaper != 0 ? Calc.bright(Calc.brightness(wallpaper), false)
                : (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        // 홈에서는 휴대폰의 시계와 같은 색이 되도록 휴대폰의 판단을 따르고, 앱에서는 잰 밝기를 쓴다.
        if (seenLight != null && !(home && darkText != null) && Store.on(this, Store.MATCH_BG)) Store.light = seenLight;
        if (front.equals(getPackageName())) Store.light = Ui.on(Store.ownBar) != 0xFFFFFFFF;
        TimerState t = Store.timer(this);
        if (lastMain != null && !lastMain && main && t.active() && Store.on(this, Store.BIG) && Store.on(this, Store.AUTO_OPEN)) openApp();
        boolean moved = lastMain == null || lastMain != main;
        if (moved) {
            // 접거나 펼치면 창을 새로 만들어 이전 화면의 위치가 남지 않게 한다.
            remove();
            handler.removeCallbacks(hideBar);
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
        // 휴대폰이 카메라 위치를 잠깐 알려 주지 않을 때가 있어, 같은 크기와 방향에서 마지막으로 찾은 자리를 쓴다.
        String seat = m.widthPixels + "x" + m.heightPixels + "/" + rotation;
        if (h != null) seats.put(seat, h); else h = seats.get(seat);
        if (h == null && main) h = Hole.known(m.widthPixels, m.heightPixels, turn);
        // 카메라 대신 상태 표시줄의 왼쪽, 가운데, 오른쪽에 두기로 했으면 안쪽에 숫자를 넣는다.
        int place = p.getInt(main ? "place_m" : "place_c", 0);
        int flip = p.getInt(Store.TURN180, 0);
        if (turn == 2 && place == 0 && flip == 1) place = 2;
        view.inside = null;
        if (place > 0) {
            float r = 8 * m.density, side = 30 * m.density;
            h = new Hole(place == 1 ? side : place == 2 ? m.widthPixels / 2f : m.widthPixels - side, 18 * m.density, r);
            // 화면이 눌어붙지 않도록 1분마다 조금씩 옮긴다. 카메라 둘레의 링은 옮기지 않는다.
            if (Store.on(this, Store.BURN)) h = new Hole(h.x + (System.currentTimeMillis() / 60000 % 3 - 1) * m.density, h.y, h.r);
            int what = Store.ri(this, Store.INSIDE, 0);
            view.inside = what == 0 ? String.valueOf(Math.round(battery * 100)) : what == 1 ? extras.status.networkName() : what == 2 ? extras.status.item("clock").text : what == 3 ? Math.round(extras.status.heat()) + "°" : null;
            turn = 0;
        }
        boolean ended = t.status == TimerState.ENDED;
        if (h == null && (ended || Store.on(this, Store.FORCE)))
            h = new Hole(m.widthPixels * (main ? 0.75f : 0.5f), 18 * m.density, 6 * m.density);
        boolean sideways = !main && m.widthPixels > m.heightPixels && Store.on(this, Store.HIDE_LAND);
        if (h == null || (sideways && !ended)) { App.ringLog(this, h == null ? "사라짐: 카메라 위치를 찾지 못함 (" + info + ")" : "사라짐: 접은 가로 화면에서 숨기기"); info += ", 링 숨김"; remove(); extras.clear(); return; }

        // 손으로 맞춘 값은 바로 세운 화면 기준이므로 화면을 돌리면 같이 돌린다.
        String k = (place > 0 ? "s" : "") + (main ? "m_" : "c_");
        float[] move = Hole.turn(p.getInt(k + "x", 0), p.getInt(k + "y", 0), 0, 0, turn);
        boolean tall = main && !wide && place == 0;
        if (tall) { move[0] += p.getInt("p_x", 0); move[1] += p.getInt("p_y", 0); }
        h = new Hole(h.x + move[0], h.y + move[1], Math.max(2, h.r + p.getInt(k + "r", 0) + (tall ? p.getInt("p_r", 0) : 0)));
        positionKey = tall ? "p_" : k;
        positionTurn = tall ? 0 : turn;
        String why = unwanted(main);
        if (why == null && turn == 2 && flip == 2) why = "거꾸로 들었을 때 숨기기";
        if (why == null && barHidden && !home && Store.on(this, Store.HIDE_FULL) && (wide || Store.on(this, Store.HIDE_TALL))) why = "전체 화면에서 숨기기 (" + front + ")";
        view.hidden = !ended && !extras.adjusting() && why != null;
        App.ringLog(this, view.hidden ? "사라짐: " + why : "보임");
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
            float half = h.r + 2 * (stroke * 1.4f + d) + (Store.ri(this, Store.SHAPE, 0) >= 5 || Store.ri(this, Store.MOTION, 0) >= 5 ? 4 * d + stroke * 2.4f : 3 * d) + (view.bars2 >= 0 ? 14 * d : view.bars >= 0 ? 8 * d : 0), extra = view.label == null ? 0 : 62 * d;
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
