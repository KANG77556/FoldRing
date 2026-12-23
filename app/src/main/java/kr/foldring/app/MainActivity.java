package kr.foldring.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** 앱 화면: 홈, 펼친 화면용 큰 타이머, 설정. */
public final class MainActivity extends Activity {
    static MainActivity instance;
    static volatile boolean visible;
    private static boolean settings, timerTab = true;
    static int tab;
    private static int dial = 20;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<View> live = new ArrayList<>();
    private Design d;
    private Ui ui;
    private HeroView hero;
    private int scrollY;
    private long shownSecond = -1;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            TimerControl.check(MainActivity.this);
            TimerState t = Store.timer(MainActivity.this);
            long now = t.left(TimerControl.now()) / 1000;
            for (View v : live) {
                if (!(v instanceof TextView)) { if (now != shownSecond) v.invalidate(); continue; }
                String s = TimerState.format(t.left(TimerControl.now()));
                if (!s.contentEquals(((TextView) v).getText())) ((TextView) v).setText(s);
            }
            shownSecond = now;
            handler.postDelayed(this, 200);
        }
    };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); instance = this; shortcuts(); startFrom(getIntent()); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); startFrom(i); }
    /** 앱 아이콘을 길게 누르면 나오는 바로가기 */
    private void shortcuts() {
        List<android.content.pm.ShortcutInfo> list = new ArrayList<>();
        for (int m : new int[]{5, 15, 25})
            list.add(new android.content.pm.ShortcutInfo.Builder(this, "timer" + m).setShortLabel(m + "분 타이머")
                    .setIcon(android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher))
                    .setIntent(new Intent(this, MainActivity.class).setAction("kr.foldring.app.TIMER").putExtra("minutes", m)).build());
        try { ((android.content.pm.ShortcutManager) getSystemService("shortcut")).setDynamicShortcuts(list); }
        catch (RuntimeException e) { android.util.Log.w("FoldRing", "shortcut", e); }
    }
    private void startFrom(Intent i) {
        if (i != null && "lessons".equals(i.getStringExtra("page"))) { i.removeExtra("page"); SettingsUi.page = "lessons"; settings = true; scrollY = 0; }
        // 최근 앱에서 다시 열 때 타이머가 또 시작되지 않게 한다.
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0 || !"kr.foldring.app.TIMER".equals(i.getAction())) return;
        int m = i.getIntExtra("minutes", 0);
        i.setAction(Intent.ACTION_MAIN);
        if (m > 0 && m <= 300) TimerControl.start(this, m + "분 타이머", m);
    }
    @Override protected void onResume() { super.onResume(); instance = this; visible = true; { Status s = new Status(this); App.battery(this, s.percent(), s.plugged()); s.close(); } if (OverlayService.instance != null) OverlayService.instance.startProbe(); render(); handler.post(tick); Updater.auto(this); }
    @Override protected void onPause() { visible = false; if (OverlayService.instance != null) OverlayService.instance.extras.hint(false); handler.removeCallbacks(tick); super.onPause(); }
    @Override protected void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }
    /** 화면을 나가면 그림과 단추를 비워 메모리를 돌려준다. 돌아오면 onResume에서 다시 그린다. */
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN && !visible && PhotoView.source == null) setContentView(new View(this));
    }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (visible) render(); }
    @Override public void onBackPressed() {
        PhotoView.source = null;
        if (settings && SettingsUi.page.equals("autoedit")) open("auto");
        else if (settings && SettingsUi.page.equals("auto")) open("kits");
        else if (settings) { SettingsUi.page = ""; settings = false; scrollY = 0; render(); }
        else if (tab != 0) { tab = 0; render(); }
        else super.onBackPressed();
    }

    /** 펼친 화면이면서 화면 분할 등으로 창이 너무 작지 않을 때만 큰 타이머를 쓴다. */
    void open(String page) { SettingsUi.page = page; settings = true; scrollY = 0; render(); }

    private boolean wide() {
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        Configuration c = getResources().getConfiguration();
        return OverlayService.isMain(m) && c.screenWidthDp >= 480 && c.screenHeightDp >= 400;
    }

    void render() {
        Auto.update(this);
        if (hero != null) dial = hero.minutes;
        live.clear(); hero = null;
        d = Store.design(this); ui = new Ui(this, d);
        TimerState t = Store.timer(this);
        boolean big = !settings && wide() && t.status != TimerState.IDLE && Store.on(this, Store.BIG);
        boolean home = !settings && tab == 0;
        int bg = big ? d.accent : d.bg, bar0 = !big && home ? Scenes.top(Auto.scene(this)) : bg;
        getWindow().setStatusBarColor(bar0);
        if (Store.ownBar != bar0) { Store.ownBar = bar0; if (OverlayService.instance != null) OverlayService.instance.refresh(); }
        getWindow().setNavigationBarColor(bg);
        int flags = 0;
        if (Ui.on(bar0) != 0xFFFFFFFF) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Ui.on(bg) != 0xFFFFFFFF) flags |= 0x10; // 0x10: 밝은 탐색 막대(Android 8+)
        if (big) flags |= View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        if (big) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Api.useCutout(getWindow(), big);
        if (big) { setContentView(bigTimer(t)); return; }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bg);
        FrameLayout center = new FrameLayout(this);
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(home ? 20 : 24), ui.dp(home ? 16 : 28), ui.dp(home ? 20 : 24), ui.dp(home ? 12 : 24));
        page.setClipToPadding(!home);
        int max = ui.dp(480), screen = getResources().getDisplayMetrics().widthPixels;
        boolean split = home && getResources().getConfiguration().screenWidthDp >= 700;
        android.widget.FrameLayout stage = home ? new SettingsUi(this, ui, d).stage() : null;
        if (home && !split) {
            // 좁은 화면: 장면이 화면 폭을 모두 쓰고, 그 위로 둥근 판이 겹친다.
            LinearLayout both = ui.column();
            both.addView(stage, new LinearLayout.LayoutParams(Ui.MATCH, ui.dp(290)));
            page.setBackground(ui.round(bg, 26));
            LinearLayout.LayoutParams low = new LinearLayout.LayoutParams(Math.min(max, screen), Ui.WRAP, 1);
            low.topMargin = -ui.dp(26); low.gravity = Gravity.CENTER_HORIZONTAL;
            both.addView(page, low);
            center.addView(both, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        } else
        center.addView(page, new FrameLayout.LayoutParams(split ? Ui.MATCH : Math.min(max, screen), Ui.MATCH, Gravity.CENTER_HORIZONTAL));
        scroll.addView(center, new ViewGroup.LayoutParams(Ui.MATCH, Ui.WRAP));
        if (settings) new SettingsUi(this, ui, d).show(page); else if (home) new SettingsUi(this, ui, d).sheet(page); else new SettingsUi(this, ui, d).tab(page, tab);
        if (OverlayService.instance != null) OverlayService.instance.extras.hint(settings && SettingsUi.page.equals("touch"));
        LinearLayout all = ui.column();
        all.setBackgroundColor(bg);
        if (split) {
            LinearLayout two = new LinearLayout(this);
            two.addView(stage, new LinearLayout.LayoutParams(0, Ui.MATCH, 1));
            two.addView(scroll, new LinearLayout.LayoutParams(0, Ui.MATCH, 1));
            all.addView(two, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        } else all.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        if (!settings) {
            LinearLayout bar = ui.row();
            bar.setPadding(ui.dp(16), ui.dp(6), ui.dp(16), ui.dp(10));
            String[] names = {"링", "위젯", "더보기"};
            for (int i = 0; i < 3; i++) {
                int k = i;
                Button b = ui.button(names[i], 16, i == tab ? d.accent : d.card, i == tab ? d.onAccent : d.text, v -> { tab = k; scrollY = 0; render(); });
                b.setContentDescription(names[i] + (i == tab ? " 탭, 선택됨" : " 탭"));
                bar.addView(b, ui.cell(52, 1, i == 0 ? 0 : 8));
            }
            all.addView(bar, new LinearLayout.LayoutParams(Math.min(max, screen), Ui.WRAP));
            ((LinearLayout.LayoutParams) bar.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        }
        setContentView(all);
        if (settings) {
            scroll.post(() -> scroll.scrollTo(0, scrollY));
            scroll.getViewTreeObserver().addOnScrollChangedListener(() -> { if (settings) scrollY = scroll.getScrollY(); });
        }
    }

    // ---------- 타이머 ----------
    void timer(LinearLayout page) {
        TimerState t = Store.timer(this);
        boolean idle = t.status == TimerState.IDLE;
        if (d == Design.SINGLE) {
            LinearLayout tabs = ui.row();
            tabs.setBackground(ui.round(d.card, 22));
            tabs.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
            tabs.addView(ui.button("타이머", 16, timerTab ? d.bg : d.card, d.text, v -> { timerTab = true; render(); }), ui.cell(48, 1, 0));
            tabs.addView(ui.button("배터리", 16, timerTab ? d.card : d.bg, d.text, v -> { timerTab = false; render(); }), ui.cell(48, 1, 4));
            page.addView(tabs, ui.line(-1, 20));
        }
        if (d == Design.SINGLE || d == Design.DOUBLE || d == Design.TICKS) {
            hero = new HeroView(this, d);
            hero.battery = battery(); hero.timerTab = timerTab; hero.minutes = dial;
            live.add(hero);
            page.addView(hero, ui.line(d == Design.TICKS ? 300 : 236, 24));
        }
        if (d == Design.DOUBLE) {
            LinearLayout r = ui.row();
            r.addView(number("타이머", Store.timerColor(this), TimerState.format(t.left(TimerControl.now())), true), ui.cell(-1, 1, 0));
            r.addView(number("배터리", Store.batteryColor(this), Math.round(battery() * 100) + "%", false), ui.cell(-1, 1, 12));
            page.addView(r, ui.line(-1, 18));
        }
        if (d == Design.UNFOLD || (d == Design.CAPSULE && !idle)) {
            LinearLayout box = ui.column();
            box.setBackground(ui.round(idle ? d.card : d.accent, 24));
            box.setPadding(ui.dp(22), ui.dp(18), ui.dp(22), ui.dp(18));
            int fg = idle ? d.text : d.onAccent;
            if (idle) {
                box.addView(ui.text("배터리", 16, fg, false));
                box.addView(ui.text(Math.round(battery() * 100) + "%", 56, fg, true));
            } else {
                box.addView(ui.text(HeroView.state(t), 16, fg, false));
                TextView clock = ui.text(TimerState.format(t.left(TimerControl.now())), 56, fg, true);
                live.add(clock);
                box.addView(clock);
            }
            page.addView(box, ui.line(-1, 20));
        }

        if (!idle) page.addView(controls(t, d.accent, d.onAccent, d.card, d.text, 60, 18), ui.line(-1, 20));
        if (idle && d == Design.TICKS)
            page.addView(ui.button("시작", 22, d.text, d.accent, v -> TimerControl.start(this, "타이머", hero.minutes)), ui.line(68, 20));

        page.addView(ui.text("바로 시작", 16, d.sub, false), ui.line(-1, 24));
        presets(page);
        page.addView(ui.button("타이머 추가", 16, d.card, d.text, v -> addPreset()), ui.line(56, 12));
    }
    private View number(String name, int color, String value, boolean isLive) {
        LinearLayout l = ui.column();
        l.addView(ui.text(name, 15, color, true));
        TextView t = ui.text(value, 36, d.text, true);
        if (isLive) live.add(t);
        l.addView(t);
        return l;
    }
    private LinearLayout controls(TimerState t, int main, int onMain, int other, int onOther, int h, float sp) {
        LinearLayout r = ui.row();
        boolean ended = t.status == TimerState.ENDED;
        String first = ended ? "끄기" : t.status == TimerState.PAUSED ? "계속" : "일시정지";
        r.addView(ui.button(first, sp, main, onMain, v -> { if (ended) TimerControl.stop(this); else TimerControl.toggle(this); }), ui.cell(h, 1.4f, 0));
        r.addView(ui.button(ended ? "1분 더" : "1분 추가", sp - 1, other, onOther, v -> TimerControl.addMinute(this)), ui.cell(h, 1.1f, 8));
        if (!ended) r.addView(ui.button("종료", sp - 1, other, onOther, v -> TimerControl.stop(this)), ui.cell(h, 0.9f, 8));
        return r;
    }
    private void presets(LinearLayout page) {
        List<Store.Preset> list = Store.presets(this);
        int columns = d == Design.CAPSULE ? 1 : d == Design.UNFOLD ? 2 : 4;
        int height = d == Design.UNFOLD ? 84 : d == Design.CAPSULE ? 72 : 64;
        for (int i = 0; i < list.size(); i += columns) {
            LinearLayout r = ui.row();
            for (int k = 0; k < columns; k++) {
                if (i + k >= list.size()) { r.addView(new View(this), ui.cell(1, 1, k == 0 ? 0 : 8)); continue; }
                final int index = i + k;
                Store.Preset x = list.get(index);
                String s = columns == 4 ? x.minutes + "분" : columns == 2 ? x.minutes + "분\n" + x.name : x.name + "    " + x.minutes + "분";
                Button b = ui.button(s, columns == 4 ? 16 : 18, d.card, d.text, v -> TimerControl.start(this, x.name, x.minutes));
                b.setContentDescription(x.name + " " + x.minutes + "분 시작");
                b.setOnLongClickListener(v -> { removePreset(index); return true; });
                r.addView(b, ui.cell(height, 1, k == 0 ? 0 : 8));
            }
            page.addView(r, ui.line(-1, 8));
        }
    }
    private void addPreset() {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        EditText name = new EditText(this), min = new EditText(this);
        name.setHint("이름 (예: 모둠 활동)");
        name.setSingleLine();
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        min.setHint("분 (1~300)");
        min.setInputType(InputType.TYPE_CLASS_NUMBER);
        min.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        box.addView(name); box.addView(min);
        AlertDialog a = new AlertDialog.Builder(this).setTitle("타이머 추가").setView(box)
                .setPositiveButton("저장", null).setNegativeButton("취소", null).create();
        a.show();
        a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String raw = min.getText().toString();
            int m = raw.isEmpty() ? 0 : Integer.parseInt(raw);
            if (m < 1 || m > 300) { min.setError("1에서 300 사이로 적어 주세요"); return; }
            String n = name.getText().toString().trim();
            List<Store.Preset> list = Store.presets(this);
            list.add(new Store.Preset(n.isEmpty() ? m + "분 타이머" : n, m));
            Store.savePresets(this, list);
            a.dismiss();
            render();
        });
    }
    private void removePreset(int index) {
        List<Store.Preset> list = Store.presets(this);
        if (index >= list.size()) return;
        new AlertDialog.Builder(this).setTitle("'" + list.get(index).name + "' 타이머를 삭제할까요?")
                .setPositiveButton("삭제", (x, y) -> { list.remove(index); Store.savePresets(this, list); render(); })
                .setNegativeButton("취소", null).show();
    }
    /** 링 화면 맨 위: 켜짐 상태, 안전 모드, 새 버전 */
    void status(LinearLayout page) {
        if (OverlayService.instance == null)
            page.addView(ui.button("카메라 링이 꺼져 있어요. 켜기", 16, d.accent, d.onAccent, v -> open("start")), ui.line(56, 16));
        if (App.safe(this)) page.addView(ui.button("오류가 되풀이되어 기본 링만 켰어요. 다시 켜기", 15, d.card, d.text, v -> {
            App.p(this).edit().remove(App.SAFE).remove(App.TIMES).apply();
            if (OverlayService.instance != null) OverlayService.instance.refresh();
            render();
        }), ui.line(56, 10));
        String update = Updater.ready(this);
        if (update != null) {
            page.addView(ui.button("새 버전 " + update + " 설치", 16, d.card, d.text, v -> Updater.manual(this)), ui.line(56, 10));
            if (!Updater.message.isEmpty()) page.addView(ui.text(Updater.message, 14, d.sub, false), ui.line(-1, 6));
        }
        if (Store.timer(this).status != TimerState.IDLE) {
            TextView clock = ui.text(TimerState.format(Store.timer(this).left(TimerControl.now())), 34, d.text, true);
            live.add(clock);
            page.addView(clock, ui.line(-1, 12));
            page.addView(controls(Store.timer(this), d.accent, d.onAccent, d.card, d.text, 54, 16), ui.line(-1, 6));
        }
    }
    void askEnable() {
        new AlertDialog.Builder(this).setTitle("카메라 링 켜기")
                .setMessage("상태 표시줄 위에 그리려면 접근성 권한이 필요합니다.\n\n1. 접근성 > 설치된 앱 > '폴드 링 표시'를 켭니다.\n2. '제한된 설정'이라고 나오면 앱 정보 > 오른쪽 위 점 3개 > '제한된 설정 허용'을 누른 뒤 다시 켭니다.\n\n화면 내용은 읽지 않습니다. '배경에 맞추기'를 켰을 때만 링 둘레의 밝기를 재고 바로 버립니다. 인터넷은 업데이트 확인에만 씁니다.")
                .setPositiveButton("접근성 열기", (x, y) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNeutralButton("앱 정보", (x, y) -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("닫기", null).show();
    }
    private float battery() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return 1;
        return i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) / (float) Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
    }

    // ---------- 펼친 화면 큰 타이머 ----------
    private View bigTimer(TimerState t) {
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(d.accent);
        BigTimerView v = new BigTimerView(this, d, ui.dp(150));
        live.add(v);
        f.addView(v, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        LinearLayout top = ui.row();
        top.addView(ui.text(t.status == TimerState.RUNNING ? t.label : HeroView.state(t), 26, d.onAccent, true), ui.cell(-1, 1, 0));
        top.addView(ui.button("설정", 17, 0x1A000000, d.onAccent, x -> open("timer")), new LinearLayout.LayoutParams(ui.dp(84), ui.dp(48)));
        FrameLayout.LayoutParams a = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP);
        a.setMargins(ui.dp(48), ui.dp(42), ui.dp(48), 0);
        f.addView(top, a);
        FrameLayout.LayoutParams b = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM);
        b.setMargins(ui.dp(48), 0, ui.dp(48), ui.dp(48));
        f.addView(controls(t, d.onAccent, d.accent, 0x26000000, d.onAccent, 84, 24), b);
        return f;
    }

    // ---------- 설정 ----------
    static final int PICK_SOUND = 1, SAVE = 2, LOAD = 3, CALENDAR = 4, PHOTO = 5;
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result == RESULT_OK && data != null) new SettingsUi(this, ui, d).result(code, data);
        render();
    }
    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        Devices.forget(); render(); }
}
