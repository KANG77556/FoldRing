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
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/** 상태 표시줄 위에 링을 그리기 위한 접근성 서비스. 화면 내용이나 입력은 받지 않는다. */
public final class OverlayService extends AccessibilityService
        implements DisplayManager.DisplayListener, SharedPreferences.OnSharedPreferenceChangeListener {
    static OverlayService instance;
    boolean holeFound;
    String info = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private OverlayView view;
    private boolean added, expanded, screenOn = true;
    private Boolean lastMain;
    private float battery = 1;
    private int lastStatus = TimerState.IDLE;

    private final Runnable refresh = this::layout;
    private final Runnable collapse = () -> { expanded = false; layout(); };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            TimerControl.check(OverlayService.this);
            TimerState t = Store.timer(OverlayService.this);
            if (t.status != TimerState.RUNNING || !screenOn) return;
            if (view != null) view.invalidate();
            long left = t.left(TimerControl.now());
            handler.postDelayed(this, left % 1000 + 5);
        }
    };
    private final BroadcastReceiver system = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(a)) {
                int max = Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                battery = i.getIntExtra(BatteryManager.EXTRA_LEVEL, max) / (float) max;
                if (view != null) { view.battery = battery; view.invalidate(); }
            } else {
                screenOn = Intent.ACTION_SCREEN_ON.equals(a);
                if (screenOn) { refresh(); Updater.auto(OverlayService.this); }
            }
        }
    };

    @Override protected void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        view = new OverlayView(this, this::tapped);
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
        if (instance == this) {
            instance = null;
            handler.removeCallbacksAndMessages(null);
            remove();
            unregisterReceiver(system);
            ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(this);
            Store.p(this).unregisterOnSharedPreferenceChangeListener(this);
            if (MainActivity.instance != null) MainActivity.instance.render();
        }
        super.onDestroy();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); refresh(); }
    @Override public void onDisplayAdded(int id) { }
    @Override public void onDisplayRemoved(int id) { }
    @Override public void onDisplayChanged(int id) { if (id == Display.DEFAULT_DISPLAY) refresh(); }
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { refresh(); }

    /** 접고 펼칠 때 신호가 여러 번 오므로 짧게 모아서 한 번만 다시 배치한다. */
    void refresh() {
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, 60);
    }

    static boolean isMain(DisplayMetrics m) { return Hole.unfolded(m.widthPixels, m.heightPixels, m.density); }

    private void layout() {
        if (view == null) return;
        Display display = wm.getDefaultDisplay();
        DisplayMetrics m = new DisplayMetrics();
        display.getRealMetrics(m);
        boolean main = isMain(m);
        TimerState t = Store.timer(this);
        if (lastMain != null && !lastMain && main && t.active() && Store.on(this, Store.BIG) && Store.on(this, Store.AUTO_OPEN)) openApp();
        if (lastMain == null || lastMain != main) {
            // 접거나 펼치면 창을 새로 만들어 이전 화면의 위치가 남지 않게 한다.
            remove();
            if (MainActivity.visible && MainActivity.instance != null) handler.post(() -> { if (MainActivity.instance != null) MainActivity.instance.render(); });
        }
        lastMain = main;
        if (t.status != lastStatus) { lastStatus = t.status; if (t.status == TimerState.IDLE) expanded = false; }

        handler.removeCallbacks(tick);
        if (t.status == TimerState.RUNNING) handler.post(tick);

        Hole h = Api.findHole(display, m.widthPixels, m.heightPixels);
        holeFound = h != null;
        info = m.widthPixels + "x" + m.heightPixels + ", 배율 " + m.density + ", 회전 " + display.getRotation() + ", 구멍 " + Api.describe(display);
        if (h == null) h = Hole.known(m.widthPixels, m.heightPixels);
        boolean ended = t.status == TimerState.ENDED;
        if (h == null && (ended || Store.on(this, Store.FORCE)))
            h = new Hole(m.widthPixels * (main ? 0.75f : 0.5f), 18 * m.density, 6 * m.density);
        boolean sideways = !main && m.widthPixels > m.heightPixels && Store.on(this, Store.HIDE_LAND);
        if (h == null || (sideways && !ended)) { info += ", 링 숨김"; remove(); return; }

        SharedPreferences p = Store.p(this);
        String k = main ? "m_" : "c_";
        h = new Hole(h.x + p.getInt(k + "x", 0), h.y + p.getInt(k + "y", 0), Math.max(2, h.r + p.getInt(k + "r", 0)));
        boolean pill = ended || (Store.design(this) == Design.CAPSULE && t.active());
        boolean open = pill && (expanded || ended);
        float d = m.density, stroke = p.getInt(Store.THICK, 3) * d;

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
            float half = h.r + 2 * (stroke * 1.4f + d) + 3 * d;
            lp.width = lp.height = (int) Math.ceil(half * 2);
            lp.x = Math.round(h.x - half);
            lp.y = Math.round(h.y - half);
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        info += ", 링 " + Math.round(h.x) + "," + Math.round(h.y) + "," + Math.round(h.r);
        view.planX = lp.x; view.planY = lp.y;
        view.hole = h; view.pill = pill; view.expanded = open; view.battery = battery;
        view.setImportantForAccessibility(pill ? View.IMPORTANT_FOR_ACCESSIBILITY_YES : View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        try {
            if (added) wm.updateViewLayout(view, lp); else { wm.addView(view, lp); added = true; }
            view.invalidate();
            view.postInvalidateDelayed(400);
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
