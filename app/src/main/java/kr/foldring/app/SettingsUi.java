package kr.foldring.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.RingtoneManager;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 설정 화면. 첫 화면에서 묶음을 고르면 그 묶음만 보여 준다. */
final class SettingsUi {
    static String page = "", scope = "";
    private final MainActivity a;
    private final Ui ui;
    private final Design d;
    private final SharedPreferences p;

    SettingsUi(MainActivity a, Ui ui, Design d) { this.a = a; this.ui = ui; this.d = d; p = Store.p(a); }

    private static final String[][] RING = {{"kits", "꾸밈", "모양, 색, 옆 정보를 한 번에"}, {"look", "모양과 색", "링 모양 45종, 움직임 9종, 굵기, 색"}, {"battery", "배터리", "오늘 기록, 남은 시간, 이어폰과 워치"}, {"pos", "링 맞추기", "카메라에 맞추기, 상태 표시줄에 두기"},
            {"screens", "화면별 설정", "접음·펼침, 세로·가로, 홈·앱을 따로"}, {"side", "링 옆 정보", "시각, 날짜, 신호, 아이콘 등 25가지"}, {"dyn", "다이나믹 링", "음악, 알림, 충전을 펼쳐 보기"},
            {"states", "상태별 색", "충전, 부족, 온도, 카메라 사용"}, {"touch", "누르기 동작", "누르기, 길게 누르기, 밀기"}, {"hide", "숨기기와 밤", "은행 앱, 전체 화면, 밤에 흐리게"},
            {"show", "링에 표시할 내용", "수업 시간, 알림, 음악 진행"}, {"timer", "타이머", "남은 시간만큼 줄어드는 링"}};
    private static final String[][] MORE = {{"lessons", "수업 시간표", "교시 시간과 요일별 수업. 위젯, 링, 자동 꾸밈이 함께 씀"}, {"start", "권한 점검과 처음 설정", "링이 안 보일 때 먼저 확인"}, {"icons", "휴대폰 아이콘 숨기기", "상태 표시줄의 기본 아이콘"},
            {"data", "백업과 업데이트", ""}, {"help", "도움말", "기능 설명과 문제 해결"}, {"news", "바뀐 점", "버전별 기록"}};

    /** 아래 탭: 0 링, 1 위젯, 2 더보기 */
    void tab(LinearLayout v, int tab) {
        if (tab == 1) { v.addView(ui.text("위젯", 28, d.text, true)); widget(v); return; }
        if (tab == 2) { v.addView(ui.text("더보기", 28, d.text, true)); list(v, MORE); return; }
    }
    private static int stripX = -1;
    /** 첫 화면의 무대: 장면과 큰 링, 켜기, 남은 시간 */
    FrameLayout stage() {
        FrameLayout f = new FrameLayout(a);
        boolean on = OverlayService.instance != null;
        int scene = Auto.scene(a);
        StageView s = new StageView(a, scene, shown(), true);
        Status status = new Status(a);
        s.value = status.percent() / 100f;
        for (String k : Status.KEYS) {
            int where = shown().number("side_" + k, 0);
            if (where != Extras.LEFT && where != Extras.RIGHT || (where == Extras.LEFT ? s.left : s.right).length() > 0) continue;
            String t = status.item(k).text;
            if (where == Extras.LEFT) s.left = t; else s.right = t;
        }
        String summary = status.summary();
        status.close();
        s.setContentDescription("링 " + RingPainter.SHAPES[Math.max(0, Math.min(RingPainter.SHAPES.length - 1, shown().number(Store.SHAPE, 0)))] + ". 누르면 모양과 색을 고칩니다.");
        s.setOnClickListener(x -> a.open("look"));
        f.addView(s, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        TextView title = ui.text("폴드 링", 20, Scenes.bright(scene) ? 0xFF10151C : 0xFFFFFFFF, true);
        FrameLayout.LayoutParams t = new FrameLayout.LayoutParams(Ui.WRAP, ui.dp(44), Gravity.TOP | Gravity.LEFT);
        t.setMargins(ui.dp(22), ui.dp(10), 0, 0);
        title.setGravity(Gravity.CENTER_VERTICAL);
        if (!Scenes.bright(scene)) title.setShadowLayer(ui.dp(4), 0, 0, 0x99000000);
        f.addView(title, t);
        if (Auto.now != null) {
            TextView auto = ui.text(Auto.paused ? "자동 꾸밈 쉬는 중" : "자동 꾸밈: " + Auto.now.kit.name, 14, Scenes.bright(scene) ? 0xFF10151C : 0xFFFFFFFF, true);
            if (!Scenes.bright(scene)) auto.setShadowLayer(ui.dp(4), 0, 0, 0x99000000);
            auto.setPadding(ui.dp(22), 0, ui.dp(12), ui.dp(10));
            auto.setMinHeight(ui.dp(36));
            auto.setClickable(true); auto.setFocusable(true);
            auto.setOnClickListener(x -> a.open("auto"));
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.TOP | Gravity.LEFT);
            at.topMargin = ui.dp(48);
            f.addView(auto, at);
        }
        String key = on && !OverlayService.instance.positionKey.contains("c_") ? Store.ON_MAIN : Store.ON_COVER;
        boolean shown = on && Store.on(a, key);
        Button power = ui.button(!on ? "켜기" : shown ? "켜짐" : "꺼짐", 15, shown || !on ? 0xFFFFFFFF : 0xB3000000, shown || !on ? 0xFF10151C : 0xFFFFFFFF, x -> { if (!on) a.open("start"); else { p.edit().putBoolean(key, !shown).apply(); a.render(); } });
        power.setContentDescription(!on ? "카메라 링 켜기" : shown ? "링 표시 켜짐. 누르면 끕니다." : "링 표시 꺼짐. 누르면 켭니다.");
        FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(ui.dp(84), ui.dp(48), Gravity.TOP | Gravity.RIGHT);
        q.setMargins(0, ui.dp(10), ui.dp(18), 0);
        f.addView(power, q);
        LinearLayout low = ui.row();
        Button time = ui.button(summary, 15, 0xB3000000, 0xFFFFFFFF, x -> a.open("battery"));
        time.setPadding(ui.dp(16), 0, ui.dp(16), 0); time.setContentDescription("배터리 " + summary + ". 누르면 기록을 봅니다.");
        low.addView(time, new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48)));
        low.addView(new View(a), ui.cell(1, 1, 0));
        if (on) {
            Button look = ui.button("카메라에서 보기", 15, 0xB3000000, 0xFFFFFFFF, x -> OverlayService.instance.preview());
            look.setPadding(ui.dp(16), 0, ui.dp(16), 0);
            low.addView(look, new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48)));
        }
        FrameLayout.LayoutParams b = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM);
        b.setMargins(ui.dp(18), 0, ui.dp(18), ui.dp(38));
        f.addView(low, b);
        return f;
    }
    /** 무대 아래: 알림 단추, 모양 띠, 기능 아이콘 */
    void sheet(LinearLayout v) {
        a.status(v);
        android.widget.HorizontalScrollView h = new android.widget.HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        h.setClipToPadding(false); h.setPadding(ui.dp(20), 0, ui.dp(20), 0);
        LinearLayout strip = ui.row();
        int now = shown().number(Store.SHAPE, 0);
        for (int i = 0; i < RingPainter.SHAPES.length; i++) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ui.dp(76), ui.dp(88));
            l.rightMargin = ui.dp(8);
            strip.addView(tile(i, now), l);
        }
        h.addView(strip);
        h.post(() -> h.scrollTo(stripX >= 0 ? stripX : Math.max(0, now * ui.dp(84) - ui.dp(150)), 0));
        h.setOnScrollChangeListener((x, l, t, ol, ot) -> stripX = l);
        LinearLayout.LayoutParams wide = ui.line(-1, 4);
        wide.leftMargin = wide.rightMargin = -ui.dp(20);
        v.addView(h, wide);
        LinearLayout row = null;
        for (int i = 0; i < RING.length; i++) {
            if (i % 4 == 0) { row = ui.row(); v.addView(row, ui.line(-1, i == 0 ? 14 : 2)); }
            String[] m = RING[i];
            LinearLayout one = ui.column();
            one.setGravity(Gravity.CENTER);
            one.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33808080), null, ui.round(0xFFFFFFFF, 20)));
            one.addView(icon(m[0], 48, 24), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            TextView t = ui.text(m[1].equals("링에 표시할 내용") ? "표시 내용" : m[1].replace("링 옆 정보", "옆 정보").replace("누르기 동작", "누르기").replace("화면별 설정", "화면별").replace("숨기기와 밤", "숨기기"), 14, d.text, true);
            t.setGravity(Gravity.CENTER); t.setMaxLines(1); t.setPadding(0, ui.dp(5), 0, 0);
            one.addView(t, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
            one.setClickable(true); one.setFocusable(true);
            one.setContentDescription(m[1] + ", " + m[2]);
            one.setOnClickListener(x -> a.open(m[0]));
            row.addView(one, ui.cell(78, 1, i % 4 == 0 ? 0 : 4));
        }
    }
    /** 둥근 바탕 위의 선 그림 */
    private View icon(String name, int size, int line) {
        android.widget.ImageView i = new android.widget.ImageView(a);
        int id = a.getResources().getIdentifier("m_" + name, "drawable", a.getPackageName());
        if (id != 0) i.setImageDrawable(a.getDrawable(id).mutate());
        i.setColorFilter(d == Design.TICKS ? d.text : d.accent);
        i.setBackground(ui.round(d.card, size / 2f));
        int pad = ui.dp((size - line) / 2f);
        i.setPadding(pad, pad, pad, pad);
        i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return i;
    }
    /** 지금 링에 실제로 나오는 모습. 자동 꾸밈이 겹쳐 있으면 그 값을 먼저 쓴다. */
    private PreviewView.Look shown() {
        PreviewView.Look own = rings();
        return new PreviewView.Look() {
            @Override public int number(String key, int def) { Object o = Auto.value(key); return o instanceof Integer ? (Integer) o : own.number(key, def); }
            @Override public boolean on(String key) { Object o = Auto.value(key); return o instanceof Boolean ? (Boolean) o : own.on(key); }
            @Override public Design design() { Object o = Auto.value("design"); return o instanceof Integer ? Design.values()[Math.max(0, Math.min(4, (Integer) o))] : own.design(); }
        };
    }
    private PreviewView.Look rings() {
        return new PreviewView.Look() {
            @Override public int number(String key, int def) { return p.getInt(rk(key), def); }
            @Override public boolean on(String key) { return p.getBoolean(rk(key), Store.initial(key)); }
            @Override public Design design() { return current(); }
        };
    }
    private static PreviewView.Look rings(JSONObject o, Design d) {
        return new PreviewView.Look() {
            @Override public int number(String key, int def) { return o.optInt(key, def); }
            @Override public boolean on(String key) { return !key.equals(Store.DOTS) && o.optBoolean(key, Store.initial(key)); }
            @Override public Design design() { return d; }
        };
    }

    // ---------- 꾸밈 ----------
    private void kits(LinearLayout v) {
        row(v, "시간대별 자동 꾸밈", Auto.now == null ? Store.on(a, Auto.ON) ? "켜짐" : "꺼짐" : Auto.paused ? "쉬는 중" : Auto.now.kit.name, () -> a.open("auto"));
        note(v, "고르면 링 모양, 색, 굵기와 첫 화면 그림이 한 번에 바뀝니다. 위치와 크기는 그대로입니다.");
        which(v);
        String last = Kits.undoName(a);
        if (last != null) v.addView(ui.button("'" + last + "' 적용 전으로 되돌리기", 16, d.accent, d.onAccent, x -> { Kits.undo(a); a.render(); }), ui.line(56, 12));
        button(v, "지금 모습을 내 꾸밈으로 저장", this::saveKit);
        List<Kits.Kit> mine = Kits.mine(a);
        if (!mine.isEmpty()) { section(v, "내 꾸밈"); posters(v, mine, true, null, this::applyKit); note(v, "길게 누르면 지울 수 있습니다."); }
        section(v, "추천 꾸밈");
        posters(v, Kits.ready(), false, null, this::applyKit);
    }
    private interface PickKit { void kit(Kits.Kit k); }
    /** chosen이 있으면 자동 꾸밈에서 하나를 고르는 목록이다. */
    private void posters(LinearLayout v, List<Kits.Kit> all, boolean mine, Kits.Kit chosen, PickKit then) {
        for (int i = 0; i < all.size(); i += 2) {
            LinearLayout r = ui.row();
            for (int k = 0; k < 2; k++) {
                if (i + k >= all.size()) { r.addView(new View(a), ui.cell(1, 1, 10)); continue; }
                Kits.Kit kit = all.get(i + k);
                int n = i + k;
                FrameLayout f = new FrameLayout(a);
                f.setBackground(ui.round(Scenes.top(kit.scene), 22));
                f.setClipToOutline(true);
                f.addView(new StageView(a, kit.scene, rings(kit.values, mine ? current() : Design.SINGLE), false), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
                TextView t = ui.text(kit.name, 17, 0xFFFFFFFF, true);
                t.setBackground(ui.round(0xB3000000, 14)); t.setPadding(ui.dp(11), ui.dp(4), ui.dp(11), ui.dp(5)); t.setMaxLines(1);
                FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.LEFT);
                q.setMargins(ui.dp(10), 0, ui.dp(10), ui.dp(10));
                f.addView(t, q);
                f.setClickable(true); f.setFocusable(true);
                boolean is = chosen != null && chosen.name.equals(kit.name) && chosen.values.toString().equals(kit.values.toString());
                f.setContentDescription(kit.name + " 꾸밈" + (is ? ", 선택됨" : ""));
                f.setOnClickListener(x -> then.kit(kit));
                if (is) {
                    View edge = new View(a);
                    GradientDrawable g = ui.round(0, 22); g.setStroke(ui.dp(5), d == Design.TICKS ? d.text : d.accent);
                    edge.setBackground(g);
                    f.addView(edge, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
                }
                if (mine && chosen == null) f.setOnLongClickListener(x -> { new AlertDialog.Builder(a).setTitle("'" + kit.name + "' 꾸밈을 지울까요?").setPositiveButton("지우기", (z, y) -> { List<Kits.Kit> l = Kits.mine(a); if (n < l.size()) l.remove(n); Kits.saveMine(a, l); a.render(); }).setNegativeButton("취소", null).show(); return true; });
                r.addView(f, ui.cell(228, 1, k == 0 ? 0 : 10));
            }
            v.addView(r, ui.line(-1, 10));
        }
    }
    private void applyKit(Kits.Kit kit) {
        StringBuilder side = new StringBuilder();
        for (int i = 0; i < Status.KEYS.length; i++) if (kit.values.optInt("side_" + Status.KEYS[i], 0) > 0) side.append(side.length() == 0 ? "" : ", ").append(Status.NAMES[i]);
        new AlertDialog.Builder(a).setTitle(kit.name).setMessage(side.length() == 0 ? "링 모양과 색을 바꿉니다." : "링 옆 정보까지 바꾸면 지금 고른 옆 정보 대신 다음이 나옵니다.\n" + side)
                .setPositiveButton("링만 바꾸기", (x, y) -> { Kits.apply(a, kit, scope, false); stripX = -1; a.render(); })
                .setNeutralButton(side.length() == 0 ? null : "옆 정보까지", side.length() == 0 ? null : (x, y) -> { Kits.apply(a, kit, scope, true); stripX = -1; a.render(); })
                .setNegativeButton("취소", null).show();
    }
    private void saveKit() {
        EditText box = new EditText(a);
        box.setHint("이름 (예: 시험 기간)"); box.setSingleLine();
        box.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(12)});
        FrameLayout w = new FrameLayout(a);
        w.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), 0); w.addView(box);
        new AlertDialog.Builder(a).setTitle("내 꾸밈 저장").setView(w).setPositiveButton("저장", (x, y) -> {
            String n = box.getText().toString().trim();
            List<Kits.Kit> l = Kits.mine(a);
            JSONObject look = Kits.now(p, scope);
            // 자동 꾸밈이 겹쳐 있을 때는 눈에 보이는 그대로 저장한다.
            if (Auto.active()) for (java.util.Iterator<String> i = Auto.now.kit.values.keys(); i.hasNext(); ) {
                String k = i.next();
                if (Auto.value(k) != null) try { look.put(k, Auto.value(k)); } catch (JSONException e) { android.util.Log.w("FoldRing", "kit", e); }
            }
            l.add(0, new Kits.Kit(n.isEmpty() ? "내 꾸밈 " + (l.size() + 1) : n, Auto.scene(a), look));
            Kits.saveMine(a, l); a.render();
        }).setNegativeButton("취소", null).show();
    }

    // ---------- 자동 꾸밈 ----------
    private static int editing = -1;
    private void auto(LinearLayout v) {
        List<Auto.Rule> all = Auto.rules(a);
        note(v, "요일과 시간에 따라 꾸밈이 저절로 바뀝니다. 지금 설정은 지우지 않고 위에 겹쳐 보여 주므로, 시간이 끝나거나 끄면 평소 모습으로 돌아옵니다.");
        if (all.isEmpty()) {
            v.addView(ui.button("추천 시간으로 시작", 17, d.accent, d.onAccent, x -> { Auto.save(a, Auto.starter(a)); p.edit().putBoolean(Auto.ON, true).apply(); a.render(); }), ui.line(60, 14));
            note(v, "수업, 저녁, 주말 세 가지를 만듭니다. 시간과 꾸밈은 나중에 고칠 수 있습니다.");
            button(v, "직접 만들기", this::addRule);
            return;
        }
        toggle(v, "시간대별 자동 꾸밈", Auto.ON, null, a::render);
        if (Store.on(a, Auto.ON)) {
            row(v, "지금", Auto.summary(a), null);
            if (Auto.paused) v.addView(ui.button("지금 다시 켜기", 16, d.accent, d.onAccent, x -> { Auto.resume(a); a.render(); }), ui.line(56, 8));
            else if (Auto.active()) button(v, Auto.next == 0 ? "오늘은 쉬기" : "이번에는 쉬기", () -> { Auto.pause(a); a.render(); });
        }
        section(v, "시간");
        if (all.size() > 1) note(v, "겹치면 위에 있는 것이 나옵니다.");
        for (int i = 0; i < all.size(); i++) {
            Auto.Rule r = all.get(i);
            int n = i;
            LinearLayout one = ui.row();
            boolean live = Auto.active() && Auto.now.name.equals(r.name) && Auto.now.when.toString().equals(r.when.toString());
            GradientDrawable g = ui.round(d.card, 20);
            if (live) g.setStroke(ui.dp(3), d == Design.TICKS ? d.text : d.accent);
            one.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33808080), g, null));
            one.setPadding(ui.dp(10), ui.dp(10), ui.dp(16), ui.dp(10));
            FrameLayout pic = new FrameLayout(a);
            pic.setBackground(ui.round(Scenes.top(r.kit.scene), 14)); pic.setClipToOutline(true);
            pic.addView(new StageView(a, r.kit.scene, rings(r.kit.values, r.kit.values.has("design") ? current() : Design.SINGLE), false));
            pic.setAlpha(r.when.on ? 1 : 0.4f);
            one.addView(pic, new LinearLayout.LayoutParams(ui.dp(96), ui.dp(84)));
            LinearLayout words = ui.column();
            words.addView(ui.text(r.name + (live ? " (지금)" : ""), 17, d.text, true));
            words.addView(ui.text(r.when.toString() + (r.when.on ? "" : ", 꺼 둠"), 15, d.sub, false), ui.line(-1, 2));
            words.addView(ui.text(r.kit.name + (r.side ? ", 옆 정보까지" : ""), 15, d.sub, false), ui.line(-1, 2));
            one.addView(words, ui.cell(-1, 1, 14));
            one.setClickable(true); one.setFocusable(true);
            one.setContentDescription(r.name + ", " + r.when + ", " + r.kit.name + (live ? ", 지금 쓰는 중" : ""));
            one.setOnClickListener(x -> { editing = n; a.open("autoedit"); });
            v.addView(one, ui.line(-1, 10));
        }
        button(v, "시간 추가", this::addRule);
        note(v, "접은 화면과 펼친 화면, 홈과 앱에 똑같이 나옵니다. 링 모양이나 색을 직접 고치면 다음 시간까지 쉽니다. 공휴일은 구분하지 않습니다.");
        for (Auto.Rule r : all) if (r.when.kind != AutoRule.CLOCK) { button(v, "수업 시간표 고치기", () -> editSchedule(false)); break; }
    }
    private void addRule() {
        List<Auto.Rule> all = Auto.rules(a);
        all.add(0, new Auto.Rule("시간 " + (all.size() + 1), new AutoRule(31, 9 * 60, 12 * 60, AutoRule.CLOCK, true), Kits.ready().get(0), false));
        Auto.save(a, all);
        p.edit().putBoolean(Auto.ON, true).apply();
        editing = 0;
        a.open("autoedit");
    }
    private void change(Auto.Rule r) {
        List<Auto.Rule> all = Auto.rules(a);
        if (editing < all.size()) { all.set(editing, r); Auto.save(a, all); }
        a.render();
    }
    private void autoEdit(LinearLayout v) {
        List<Auto.Rule> all = Auto.rules(a);
        if (editing < 0 || editing >= all.size()) { note(v, "지워진 시간입니다. 뒤로 가 주세요."); return; }
        Auto.Rule r = all.get(editing);
        AutoRule w = r.when;
        Switch on = plain("이 시간 쓰기", w.on);
        on.setOnCheckedChangeListener((x, y) -> change(r.with(new AutoRule(w.days, w.from, w.to, w.kind, y))));
        v.addView(on, ui.line(54, 10));
        row(v, "이름", r.name, () -> {
            EditText box = new EditText(a);
            box.setText(r.name); box.setSingleLine(); box.setSelection(r.name.length());
            box.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(10)});
            FrameLayout f = new FrameLayout(a);
            f.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), 0); f.addView(box);
            new AlertDialog.Builder(a).setTitle("이름").setView(f).setPositiveButton("저장", (x, y) -> { String s = box.getText().toString().trim(); change(new Auto.Rule(s.isEmpty() ? r.name : s, w, r.kit, r.side)); }).setNegativeButton("취소", null).show();
        });
        String[] kinds = {"시각으로 정하기", "수업 중 (시간표)", "쉬는 시간 (시간표)"};
        row(v, "언제", kinds[w.kind], () -> new AlertDialog.Builder(a).setTitle("언제").setSingleChoiceItems(kinds, w.kind, (x, i) -> {
            x.dismiss();
            change(r.with(new AutoRule(w.days, w.from, w.to, i, w.on)));
            if (i > 0 && p.getString(Store.SCHEDULE, "").isEmpty()) editSchedule(false);
        }).show());
        if (w.kind == AutoRule.CLOCK) {
            Switch day = plain("종일", w.from == w.to);
            day.setOnCheckedChangeListener((x, y) -> change(r.with(y ? new AutoRule(w.days, 0, 0, w.kind, w.on) : new AutoRule(w.days, 9 * 60, 18 * 60, w.kind, w.on))));
            v.addView(day, ui.line(54, 6));
            if (w.from != w.to) {
                row(v, "시작", AutoRule.clock(w.from), () -> clock(w.from, m -> { if (m == w.to) say("시작과 끝이 같습니다. 하루 내내 쓰려면 '종일'을 켜 주세요."); else change(r.with(new AutoRule(w.days, m, w.to, w.kind, w.on))); }));
                row(v, "끝", (w.to < w.from ? "다음 날 " : "") + AutoRule.clock(w.to), () -> clock(w.to, m -> { if (m == w.from) say("시작과 끝이 같습니다. 하루 내내 쓰려면 '종일'을 켜 주세요."); else change(r.with(new AutoRule(w.days, w.from, m, w.kind, w.on))); }));
            }
        } else {
            note(v, w.kind == AutoRule.LESSON ? "시간표에 적은 수업 시간에만 나옵니다. 쉬는 시간과 점심에는 나오지 않습니다." : "수업 사이의 쉬는 시간과 시간표에 '점심'이라고 적은 시간에 나옵니다.");
            button(v, p.getString(Store.SCHEDULE, "").isEmpty() ? "수업 시간표 입력" : "수업 시간표 고치기", () -> editSchedule(false));
        }
        section(v, "요일");
        LinearLayout week = ui.row();
        int count = w.kind == AutoRule.CLOCK ? 7 : 5;
        for (int i = 0; i < count; i++) {
            boolean is = (w.days >> i & 1) == 1;
            int bit = 1 << i;
            Button b = ui.button("월화수목금토일".substring(i, i + 1), 17, is ? d.accent : d.card, is ? d.onAccent : d.text, x -> change(r.with(new AutoRule(w.days ^ bit, w.from, w.to, w.kind, w.on))));
            b.setPadding(0, 0, 0, 0);
            b.setContentDescription("월화수목금토일".charAt(i) + "요일" + (is ? ", 선택됨" : ""));
            week.addView(b, ui.cell(52, 1, i == 0 ? 0 : 6));
        }
        v.addView(week, ui.line(-1, 10));
        if ((w.days & (count == 7 ? 127 : 31)) == 0) note(v, "요일을 하나 이상 골라야 나옵니다.");
        section(v, "꾸밈");
        boolean side = false;
        for (String k : Status.KEYS) side |= r.kit.values.optInt("side_" + k, 0) > 0;
        if (side) {
            Switch s = plain("옆 정보도 꾸밈대로 바꾸기", r.side);
            s.setOnCheckedChangeListener((x, y) -> change(new Auto.Rule(r.name, w, r.kit, y)));
            v.addView(s, ui.line(54, 6));
        }
        PickKit pick = k -> change(new Auto.Rule(r.name, w, k, r.side));
        List<Kits.Kit> mine = Kits.mine(a);
        if (!mine.isEmpty()) posters(v, mine, true, r.kit, pick);
        posters(v, Kits.ready(), false, r.kit, pick);
        section(v, "순서와 지우기");
        if (all.size() > 1) {
            LinearLayout move = ui.row();
            move.addView(ui.button("위로", 16, d.card, d.text, x -> move(-1)), ui.cell(52, 1, 0));
            move.addView(ui.button("아래로", 16, d.card, d.text, x -> move(1)), ui.cell(52, 1, 8));
            v.addView(move, ui.line(-1, 8));
            note(v, "지금 " + all.size() + "개 중 " + (editing + 1) + "번째입니다. 시간이 겹치면 위에 있는 것이 나옵니다.");
        }
        button(v, "이 시간 지우기", () -> new AlertDialog.Builder(a).setTitle("'" + r.name + "' 시간을 지울까요?").setPositiveButton("지우기", (x, y) -> {
            List<Auto.Rule> l = Auto.rules(a);
            if (editing < l.size()) l.remove(editing);
            Auto.save(a, l); editing = -1; a.open("auto");
        }).setNegativeButton("취소", null).show());
    }
    private void move(int by) {
        List<Auto.Rule> l = Auto.rules(a);
        int to = editing + by;
        if (to < 0 || to >= l.size()) return;
        java.util.Collections.swap(l, editing, to);
        Auto.save(a, l); editing = to; a.render();
    }
    private interface Minute { void set(int m); }
    private void clock(int now, Minute then) { new android.app.TimePickerDialog(a, (x, h, m) -> then.set(h * 60 + m), now / 60, now % 60, true).show(); }

    // ---------- 배터리 ----------
    private void battery(LinearLayout v) {
        Status s = new Status(a);
        List<BatteryLog.Point> log = BatteryLog.read(App.log(a));
        List<Devices.Device> all = Devices.list(a);
        List<Integer> values = new java.util.ArrayList<>(), colors = new java.util.ArrayList<>();
        List<String> names = new java.util.ArrayList<>();
        int own = Store.batteryColor(a);
        values.add(s.percent()); colors.add(own <= 2 && own >= 0 ? d.battery : own); names.add("휴대폰");
        int[] more = {0xFF2FA4F0, 0xFFFF8A1F, 0xFFD04BE0};
        for (Devices.Device x : all) if (x.percent >= 0 && values.size() < 4) { colors.add(more[values.size() - 1]); values.add(x.percent); names.add(x.name); }
        LinearLayout top = ui.row();
        BatteryView r = new BatteryView(a, d);
        r.values = new int[values.size()]; r.colors = new int[values.size()];
        LinearLayout words = ui.column();
        for (int i = 0; i < values.size(); i++) {
            r.values[i] = values.get(i); r.colors[i] = colors.get(i);
            LinearLayout one = ui.row();
            View dot = new View(a); dot.setBackground(ui.round(colors.get(i), 6));
            one.addView(dot, new LinearLayout.LayoutParams(ui.dp(12), ui.dp(12)));
            TextView n = ui.text(names.get(i), 15, d.sub, true); n.setMaxLines(1); n.setPadding(ui.dp(8), 0, 0, 0);
            one.addView(n);
            words.addView(one, ui.line(-1, i == 0 ? 0 : 8));
            words.addView(ui.text(values.get(i) + "%", i == 0 ? 38 : 22, d.text, true));
        }
        r.setContentDescription("기기별 배터리");
        top.addView(r, new LinearLayout.LayoutParams(ui.dp(190), ui.dp(190)));
        LinearLayout.LayoutParams q = ui.cell(-1, 1, 22);
        top.addView(words, q);
        v.addView(top, ui.line(-1, 18));
        section(v, "지난 24시간");
        long day = new java.util.Date().getTime() / 60000, midnight = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond() / 60;
        LinearLayout box = ui.column();
        box.setBackground(ui.round(d.card, 22)); box.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(8));
        box.addView(ui.text(s.summary(), 18, d.text, true));
        BatteryView g = new BatteryView(a, d);
        g.log = log; g.left = s.leftMinutes(); g.colors = new int[]{colors.get(0), 0xFFFFA31F};
        g.setContentDescription("지난 24시간 배터리 그래프");
        box.addView(g, ui.line(150, 10));
        v.addView(box, ui.line(-1, 10));
        ui.row(v, "오늘 쓴 배터리", BatteryLog.used(log, midnight) + "%", null);
        ui.row(v, "오늘 충전", BatteryLog.charges(log, midnight) + "번", null);
        if (log.size() < 2 || day - log.get(0).minute < 60) note(v, "기록을 막 시작했습니다. 한두 시간 쓰면 그래프와 남은 시간이 나옵니다.");
        else if (s.leftMinutes() < 0 && !s.plugged()) note(v, "남은 시간은 기록이 조금 더 쌓이면 나옵니다.");
        note(v, "남은 시간은 최근 여섯 시간에 쓴 속도로 짐작한 값입니다. 주황 부분은 충전한 때입니다. 링이 켜져 있을 때만 빠짐없이 기록되며, 이레치를 휴대폰 안에만 둡니다.");
        section(v, "이어폰과 워치");
        if (!Devices.allowed(a)) {
            note(v, "연결된 기기의 배터리를 읽으려면 '근처 기기' 권한이 필요합니다. 주변 기기를 찾거나 위치를 알아내는 데 쓰지 않습니다.");
            v.addView(ui.button("권한 허용하기", 16, d.accent, d.onAccent, x -> askDevices()), ui.line(56, 8));
        } else {
            if (all.isEmpty()) note(v, "연결된 기기가 없습니다. 이어폰이나 워치를 연결한 뒤 다시 읽어 주세요.");
            for (Devices.Device x : all) ui.row(v, x.name, x.percent < 0 ? "알려 주지 않음" : x.percent + "%", null);
            button(v, "다시 읽기", () -> { Devices.forget(); a.render(); });
        }
        note(v, "링 옆에 띄우려면 '옆 정보'에서 이어폰 잔량이나 워치 잔량을 고르세요. 잔량을 휴대폰에 알려 주지 않는 기기도 있습니다.");
        button(v, "옆 정보 열기", () -> a.open("side"));
        button(v, "배터리 기록 지우기", () -> { App.forgetBattery(a); App.battery(a, Math.round(r.values[0]), new Status(a).plugged()); a.render(); });
        s.close();
    }
    private void askDevices() { if (!Devices.allowed(a)) { Devices.forget(); a.requestPermissions(new String[]{Devices.PERMISSION}, MainActivity.CALENDAR); } }

    // ---------- 내 사진 ----------
    private void photo(LinearLayout v) {
        note(v, "고른 사진을 도넛 모양으로 오려 링으로 씁니다. 남은 배터리만큼만 또렷하게 보입니다. 잘라 낸 작은 그림만 앱 안에 저장하고 원본은 건드리지 않습니다.");
        button(v, PhotoView.source == null ? "사진 고르기" : "다른 사진 고르기", () -> file(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), MainActivity.PHOTO));
        if (PhotoView.source != null) {
            PhotoView w = new PhotoView(a);
            v.addView(w, ui.line(320, 14));
            note(v, "끌어서 옮기고, 두 손가락을 벌려 키우세요. 흰 원과 검은 원 사이가 링이 됩니다.");
            v.addView(ui.button("이 사진으로 링 만들기", 17, d.accent, d.onAccent, x -> {
                if (!w.save()) { say("저장하지 못했습니다. 저장 공간을 확인해 주세요."); return; }
                SharedPreferences.Editor e = p.edit().putInt(wk(Store.SHAPE), Shapes.PHOTO);
                if (p.getInt(rk(Store.THICK), 3) < 5) e.putInt(wk(Store.THICK), 5);
                e.apply();
                stripX = -1;
                if (OverlayService.instance != null) OverlayService.instance.refresh();
                a.render();
            }), ui.line(60, 10));
        } else if (Shapes.photo != null) {
            sample(v);
            button(v, "저장한 사진 지우기", () -> { if (PhotoView.file(a).delete()) Shapes.photo = null; if (p.getInt(rk(Store.SHAPE), 0) == Shapes.PHOTO) p.edit().putInt(wk(Store.SHAPE), 0).apply(); a.render(); });
        }
    }
    private void list(LinearLayout v, String[][] rows) {
        for (String[] m : rows) {
            LinearLayout r = ui.column(), line = ui.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            line.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33808080), ui.round(d.card, 20), null));
            line.setPadding(ui.dp(10), 0, ui.dp(18), 0);
            line.addView(icon(m[0], 48, 24), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            line.addView(r, ui.cell(-1, 1, 10));
            String sub = m[0].equals("data") ? "버전 " + Updater.self(a).versionName : m[2];
            r.addView(ui.text(m[1], 17, d.text, true));
            r.addView(ui.text(sub, 14, d.sub, false));
            line.setClickable(true); line.setFocusable(true);
            line.setContentDescription(m[1] + ", " + sub);
            line.setOnClickListener(x -> a.open(m[0]));
            v.addView(line, ui.line(72, m == rows[0] ? 18 : 9));
        }
    }
    void show(LinearLayout v) {
        String title = page.equals("photo") ? "내 사진으로 링 만들기" : page.equals("auto") ? "자동 꾸밈" : page.equals("autoedit") ? "시간 고치기" : "설정";
        for (String[][] g : new String[][][]{RING, MORE}) for (String[] m : g) if (m[0].equals(page)) title = m[1];
        LinearLayout head = ui.row();
        head.addView(ui.text(title, 26, d.text, true), ui.cell(-1, 1, 0));
        head.addView(ui.button("뒤로", 16, d.card, d.text, x -> a.onBackPressed()), new LinearLayout.LayoutParams(ui.dp(76), ui.dp(48)));
        v.addView(head);
        switch (page) {
            case "look": look(v); break;
            case "kits": kits(v); break;
            case "auto": auto(v); break;
            case "autoedit": autoEdit(v); break;
            case "battery": battery(v); break;
            case "photo": photo(v); break;
            case "screens": screens(v); break;
            case "states": states(v); break;
            case "show": contents(v); break;
            case "side": side(v); break;
            case "touch": touch(v); break;
            case "dyn": dynamic(v); break;
            case "pos": position(v); break;
            case "hide": hide(v); break;
            case "timer": a.timer(v); timer(v); break;
            case "lessons": lessons(v); break;
            case "icons": icons(v); break;
            case "start": start(v); break;
            case "help": help(v); break;
            case "news": news(v); break;
            default: data(v);
        }
    }

    // ---------- 화면마다 다르게 ----------
    private static final java.util.List<String> LOOKS = java.util.Arrays.asList("design", Store.THICK, Store.SHAPE, Store.MOTION, Store.GLOW, Store.SMOOTH, Store.OUTLINE, Store.COLOR_B, Store.COLOR_T,
            Store.DYN, Store.RING_ON, Store.DOTS, Store.GAP, Store.INSIDE, Store.MUSIC_ANIM);
    static boolean look(String key) { return key.startsWith("side") && !key.equals(Store.SIDE_ORDER) || key.startsWith("bar") || LOOKS.contains(key); }
    /** 저장할 이름과 읽을 이름. 고치는 화면에 따로 둔 값이 없으면 넓은 범위의 값을 보여 준다. */
    private String wk(String key) {
        if (Auto.value(key) != null && Auto.pause(a)) say("직접 고친 모습을 보여 줍니다. 자동 꾸밈은 " + Auto.when(Auto.next) + "까지 쉽니다.");
        return look(key) ? key + scope : key;
    }
    private String rk(String key) { return look(key) ? Store.find(p, key, scope) : key; }
    private Design current() { return Design.values()[Math.max(0, Math.min(4, p.getInt(rk("design"), Design.UNFOLD.ordinal())))]; }

    private Map<String, String> scopes() {
        boolean screen = Store.on(a, Store.SPLIT_SCREEN), turn = Store.on(a, Store.SPLIT_TURN), home = Store.on(a, Store.SPLIT_HOME);
        Map<String, String> m = new LinkedHashMap<>();
        for (int s = 0; s <= (screen ? 1 : 0); s++) for (int t = 0; t <= (turn ? 1 : 0); t++) for (int h = 0; h <= (home ? 1 : 0); h++) {
            String name = ((screen ? s == 1 ? "펼친 화면 " : "접은 화면 " : "") + (turn ? t == 1 ? "가로 " : "세로 " : "") + (home ? h == 1 ? "홈" : "앱" : "")).trim();
            m.put((s == 1 ? "@m" : "") + (t == 1 ? "@l" : "") + (h == 1 ? "@h" : ""), name.isEmpty() ? "모든 화면" : name);
        }
        if (!m.containsKey(scope)) scope = "";
        return m;
    }
    /** 모양을 바꾸는 화면 위쪽에 두는, 지금 고치는 화면 고르기 */
    private void which(LinearLayout v) {
        Map<String, String> m = scopes();
        if (m.size() == 1) { note(v, "모든 화면에 같이 적용됩니다. 화면마다 다르게 하려면 '화면별 설정'에서 나누세요."); return; }
        String[] keys = m.keySet().toArray(new String[0]), names = m.values().toArray(new String[0]);
        int now = java.util.Arrays.asList(keys).indexOf(scope);
        v.addView(ui.button("지금 고치는 화면: " + names[now], 16, d.accent, d.onAccent, x -> new AlertDialog.Builder(a).setTitle("고칠 화면").setSingleChoiceItems(names, now, (q, i) -> { q.dismiss(); scope = keys[i]; a.render(); }).setNegativeButton("취소", null).show()), ui.line(56, 12));
    }
    private void screens(LinearLayout v) {
        note(v, "나누면 화면마다 링 모양, 색, 옆 정보, 다이나믹 링을 따로 정할 수 있습니다. 따로 정하지 않은 것은 기본 화면을 따릅니다.");
        toggle(v, "접은 화면과 펼친 화면을 다르게", Store.SPLIT_SCREEN);
        toggle(v, "세로와 가로를 다르게", Store.SPLIT_TURN);
        toggle(v, "홈 화면과 앱을 다르게", Store.SPLIT_HOME);
        which(v);
        Map<String, String> m = scopes();
        toggle(v, "이 화면에서 링 표시", Store.RING_ON);
        toggle(v, "이 화면에서 다이나믹 링 사용", Store.DYN);
        button(v, "모양과 색 고치기", () -> a.open("look"));
        button(v, "옆 정보 고치기", () -> a.open("side"));
        if (m.size() == 1) return;
        button(v, "이 화면 설정을 다른 화면에 복사", () -> {
            List<String> keys = new java.util.ArrayList<>(m.keySet()), names = new java.util.ArrayList<>(m.values());
            names.remove(keys.indexOf(scope)); keys.remove(scope);
            boolean[] on = new boolean[keys.size()];
            new AlertDialog.Builder(a).setTitle("어디에 복사할까요?").setMultiChoiceItems(names.toArray(new String[0]), on, (x, i, c) -> on[i] = c)
                    .setPositiveButton("복사", (x, y) -> { for (int i = 0; i < on.length; i++) if (on[i]) copy(scope, keys.get(i)); say("복사했습니다. 링의 위치와 크기는 그대로입니다."); }).setNegativeButton("취소", null).show();
        });
        if (!scope.isEmpty()) button(v, "이 화면만의 설정 지우기", () -> {
            SharedPreferences.Editor e = p.edit();
            for (String k : p.getAll().keySet()) if (k.endsWith(scope) && look(k.substring(0, k.length() - scope.length()))) e.remove(k);
            e.apply();
            a.render();
        });
    }
    private void copy(String from, String to) {
        Set<String> names = new HashSet<>();
        for (String k : p.getAll().keySet()) { String n = k.contains("@") ? k.substring(0, k.indexOf('@')) : k; if (look(n)) names.add(n); }
        SharedPreferences.Editor e = p.edit();
        for (String n : names) {
            Object x = p.getAll().get(Store.find(p, n, from));
            if (x instanceof Boolean) e.putBoolean(n + to, (Boolean) x); else if (x instanceof Integer) e.putInt(n + to, (Integer) x); else e.remove(n + to);
        }
        e.apply();
    }

    // ---------- 묶음 ----------
    private void sample(LinearLayout v) {
        v.addView(new PreviewView(a, rings()), ui.line(150, 18));
    }
    private void look(LinearLayout v) {
        sample(v);
        if (Auto.active()) note(v, "지금 링은 자동 꾸밈 '" + Auto.now.kit.name + "'입니다. 여기에는 평소 모습이 보이며, 고치면 자동 꾸밈이 다음 시간까지 쉽니다.");
        which(v);
        section(v, "링 모양");
        shapes(v);
        note(v, "크롬부터 불꽃까지와 내 사진은 제 색이 있어 아래에서 고른 색을 쓰지 않습니다. 배터리가 부족하거나 뜨거우면 경고 색의 기본 링으로 바뀝니다. 굵기 5 이상이 잘 보입니다.");
        button(v, "내 사진으로 링 만들기", () -> a.open("photo"));
        pick(v, "움직이는 링", Store.MOTION, RingPainter.MOTIONS, 0);
        note(v, "움직이는 링은 화면이 켜져 있는 동안 배터리를 더 씁니다. 절전 모드와 밤에는 멈춥니다.");
        v.addView(ui.text("링 굵기", 15, d.sub, false), ui.line(-1, 12));
        seek(v, "링 굵기", Store.THICK, 1, 6, 3);
        toggle(v, "링 아래 신호 점", Store.DOTS);
        note(v, "점 네 개가 Wi-Fi 세기를, Wi-Fi가 꺼져 있으면 모바일 신호를 나타냅니다.");
        toggle(v, "링 위쪽 틈에 배터리 숫자 (기본 모양)", Store.GAP);
        toggle(v, "그라데이션과 빛 (기본 모양)", Store.GLOW);
        toggle(v, "부드러운 움직임", Store.SMOOTH);
        toggle(v, "링에 테두리", Store.OUTLINE);
        section(v, "링 색");
        colors(v, "배터리", Store.COLOR_B, current().battery);
        colors(v, "타이머", Store.COLOR_T, current().timer);
        toggle(v, "밝은 배경에서 색을 진하게", Store.AUTO_COLOR);
        toggle(v, "링 둘레의 실제 배경에 맞추기", Store.MATCH_BG);
        note(v, "켜면 앱이 열리거나 스크롤이 멈출 때 화면을 잠깐 캡처해 링 둘레의 밝기만 재고 바로 버립니다. 저장하거나 보내지 않습니다. 끄면 홈에서는 배경 화면의 색, 앱에서는 다크 모드로 짐작합니다.");
        button(v, "앱별 색 추가", this::addAppColor);
        JSONObject own = Store.appColors(a);
        for (java.util.Iterator<String> i = own.keys(); i.hasNext(); ) {
            String pkg = i.next();
            v.addView(ui.button(appName(pkg) + " (눌러서 삭제)", 16, own.optInt(pkg), Ui.on(own.optInt(pkg)), x -> { own.remove(pkg); p.edit().putString(Store.APP_COLORS, own.toString()).apply(); a.render(); }), ui.line(52, 8));
        }
        section(v, "전체 디자인");
        note(v, "앱 화면의 색과 타이머 모습까지 함께 바뀝니다.");
        for (Design x : Design.values()) v.addView(card(x), ui.line(84, 10));
    }
    /** 그림을 보고 고르는 링 모양 */
    private void shapes(LinearLayout v) {
        int now = p.getInt(rk(Store.SHAPE), 0), cols = 4;
        for (int i = 0; i < RingPainter.SHAPES.length; i += cols) {
            LinearLayout r = ui.row();
            for (int k = 0; k < cols; k++) {
                int n = i + k;
                if (n >= RingPainter.SHAPES.length) { r.addView(new View(a), ui.cell(1, 1, 8)); continue; }
                r.addView(tile(n, now), ui.cell(86, 1, k == 0 ? 0 : 8));
            }
            v.addView(r, ui.line(-1, 8));
        }
    }
    private View tile(int n, int now) {
                LinearLayout one = ui.column();
                one.setGravity(Gravity.CENTER);
                GradientDrawable g = ui.round(d.card, 16);
                if (n == now) g.setStroke(ui.dp(3), d == Design.TICKS ? d.text : d.accent);
                one.setBackground(g);
                RingPainter painter = new RingPainter();
                one.addView(new View(a) {
                    @Override protected void onDraw(Canvas c) {
                        float s = getResources().getDisplayMetrics().density, x = getWidth() / 2f, y = getHeight() / 2f + 2 * s;
                        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
                        q.setColor(0xFF000000); c.drawCircle(x, y, 10 * s, q);
                        int color = p.getInt(rk(Store.COLOR_B), 0);
                        if (color <= 2 && color >= 0) color = current().battery;
                        if (n == 0) painter.glow(c, x, y, 13.5f * s, 5 * s, 0.7f, color); else painter.shape(c, n, x, y, 13.5f * s, 5 * s, 0.7f, color);
                    }
                }, new LinearLayout.LayoutParams(ui.dp(60), ui.dp(54)));
                TextView t = ui.text(RingPainter.SHAPES[n], 12, d.text, n == now);
                t.setGravity(Gravity.CENTER); t.setMaxLines(1);
                one.addView(t, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
                one.setClickable(true); one.setFocusable(true);
                one.setContentDescription("링 모양 " + RingPainter.SHAPES[n] + (n == now ? ", 선택됨" : ""));
                one.setOnClickListener(x -> { if (n == Shapes.PHOTO && Shapes.photo == null) { a.open("photo"); return; } p.edit().putInt(wk(Store.SHAPE), n).apply(); a.render(); });
                return one;
    }
    private void states(LinearLayout v) {
        note(v, "배터리 링의 색을 상황에 따라 바꿉니다. 여러 가지가 겹치면 위에 있는 것이 이깁니다.");
        for (int i = 0; i < Store.STATES.length; i++) {
            int k = i;
            toggle(v, Store.STATE_NAMES[i], Store.STATES[i]);
            int c = Store.stateColor(a, i);
            if (Store.on(a, Store.STATES[i])) v.addView(ui.button("색 바꾸기", 14, c, Ui.on(c), x -> chooseColor(Store.STATE_NAMES[k], c, n -> p.edit().putInt(Store.STATES[k] + "Color", n).apply())), ui.line(44, 2));
        }
        section(v, "배터리 부족");
        pick(v, "부족으로 보는 기준", Store.LOW_AT, new String[]{"5% 이하", "10% 이하", "15% 이하", "20% 이하", "25% 이하", "30% 이하"}, 2);
        toggle(v, "부족하면 링 깜박이기", Store.LOW_BLINK);
        toggle(v, "30%부터 주황으로 미리 알리기", Store.LEVEL);
        section(v, "충전");
        toggle(v, "충전 중 움직임", Store.CHARGE);
        pick(v, "링 옆 숫자", Store.NUMBER, new String[]{"끄기", "충전 중에만", "항상"}, 1);
    }
    private void contents(LinearLayout v) {
        note(v, "겹치면 타이머, 수업, 음악, 배터리 순으로 하나만 보여 줍니다. 알림은 그 위에 잠깐 반짝입니다.");
        toggle(v, "수업 시간", Store.CLASS, () -> { if (p.getString(Store.SCHEDULE, "").isEmpty()) editSchedule(true); });
        button(v, "수업 시간표 입력", () -> { if (p.getString(Store.SCHEDULE, "").isEmpty()) editSchedule(true); else a.open("lessons"); });
        toggle(v, "새 알림 반짝임", Store.NOTIFY, this::askListener);
        toggle(v, "음악 진행", Store.MUSIC, this::askListener);
        needListener(v, Store.NOTIFY, Store.MUSIC);
        toggle(v, "두 겹 링: 수업·음악에도 배터리 함께", Store.WITH_BATTERY);
        pick(v, "소리·밝기를 바꿀 때", Store.LEVEL_STYLE, new String[]{"링에 표시", "옆으로 펼쳐 표시"}, 0);
        toggle(v, "소리·밝기 표시", Store.EV_LEVEL);
    }
    private void side(LinearLayout v) {
        note(v, "고른 순서대로 링에서 가까운 자리부터 놓입니다. 자리가 모자라면 뒤쪽 항목이 빠지고, 위쪽에 자리가 없으면 아래에 나옵니다. 상태 아이콘은 10초마다 번갈아 나옵니다.");
        which(v);
        for (int i = 0; i < Status.KEYS.length; i++) {
            String key = Status.KEYS[i];
            pick(v, Status.NAMES[i], "side_" + key, new String[]{"안 보임", "왼쪽", "오른쪽", "위", "아래"}, 0, () -> {
                java.util.List<String> order = new java.util.ArrayList<>(java.util.Arrays.asList(p.getString(Store.SIDE_ORDER, "").split(",")));
                order.remove(key); order.remove("");
                if (p.getInt(rk("side_" + key), 0) != 0) order.add(key);
                p.edit().putString(Store.SIDE_ORDER, String.join(",", order)).apply();
                if (p.getInt(rk("side_" + key), 0) == 0) return;
                if (key.equals("event") && !Status.calendarAllowed(a)) a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, MainActivity.CALENDAR);
                if (key.equals("noti") || key.equals("rec") || key.equals("music")) askListener();
                if (key.equals("sim2")) askPhone();
                if (key.equals("buds") || key.equals("watch")) askDevices();
                if (key.equals("text") && p.getString(Store.MY_TEXT, "").isEmpty()) ask("내가 쓴 글", Store.MY_TEXT, "예: 3학년 2반", false);
                if (key.equals("dday") && p.getString(Store.DDAY, "").isEmpty()) dday();
                if (key.equals("lesson") && p.getString(Store.SCHEDULE, "").isEmpty()) editSchedule(true);
            });
        }
        section(v, "내용");
        button(v, "내가 쓴 글 바꾸기", () -> ask("내가 쓴 글", Store.MY_TEXT, "예: 3학년 2반", false));
        button(v, "D-day 바꾸기", this::dday);
        pick(v, "시각 표시", Store.CLOCK_FORMAT, new String[]{"휴대폰 설정대로", "24시간", "12시간", "오전·오후 12시간", "초까지"}, 0);
        pick(v, "온도 단위", Store.TEMP_UNIT, new String[]{"°C", "°F"}, 0);
        toggle(v, "재생 중 앨범 표지", Store.ALBUM, this::askListener);
        if (!Net.allowed(a)) button(v, "5G·LTE와 둘째 SIM 표시 (전화 권한)", this::askPhone);
        section(v, "켜진 상태에 넣을 아이콘");
        note(v, "켜져 있을 때만 나옵니다. 늘 켜 두는 것은 끄면 덜 복잡합니다.");
        String[][] ic = {{"mute", "무음"}, {"vibrate", "진동"}, {"plane", "비행기 모드"}, {"quiet", "방해금지"}, {"save", "절전"}, {"vpn", "VPN"}, {"alarm", "알람"}, {"bt", "블루투스"}, {"lock", "회전 잠금"}, {"place", "위치"}, {"dark", "다크 모드"}};
        for (String[] x : ic) toggle(v, x[1], "ic_" + x[0]);
        section(v, "글자와 아이콘");
        v.addView(ui.text("크기", 15, d.sub, false), ui.line(-1, 8));
        seek(v, "글자 크기", "sideSize", 6, 30, 13);
        pick(v, "굵기", Store.TEXT_WEIGHT, new String[]{"보통", "굵게"}, 1);
        pick(v, "글꼴", Store.TEXT_FONT, Extras.FONTS, 0);
        v.addView(ui.text("왼쪽 끝 비워 두기", 15, d.sub, false), ui.line(-1, 12));
        seek(v, "왼쪽 끝 비워 두기", Store.SIDE_EDGE, 8, 160, 82);
        v.addView(ui.text("오른쪽 끝 비워 두기", 15, d.sub, false), ui.line(-1, 6));
        seek(v, "오른쪽 끝 비워 두기", Store.SIDE_EDGE_R, 8, 160, 42);
        note(v, "휴대폰의 알림 아이콘이나 배터리와 겹치면 늘리세요. 다 들어가지 않는 항목은 링에서 먼 것부터 빠집니다.");
        pick(v, "글자색", Store.TEXT_COLOR, new String[]{"흰색", "자동 (배경 밝기)", "검은색", "링 색", "직접 정하기"}, 0, () -> { if (p.getInt(rk(Store.TEXT_COLOR), 0) == 4) chooseColor("글자색", p.getInt(rk("sideInk"), 0xFFFFFFFF), c -> p.edit().putInt(wk("sideInk"), c).apply()); });
        if (p.getInt(rk(Store.TEXT_COLOR), 0) == 1) { toggle(v, "앱마다 배경 밝기를 재서 맞추기", Store.MATCH_BG); note(v, "끄면 다크 모드인지만 보고 글자색을 정하므로, 다크 모드에서 흰 화면을 쓰는 앱과 어긋날 수 있습니다. 켜면 화면을 잠깐 캡처해 링 둘레의 밝기만 재고 바로 버립니다."); }
        pick(v, "아이콘 모양", Store.ICON_STYLE, Icons.STYLES, 0);
        v.addView(ui.text("링과의 간격", 15, d.sub, false), ui.line(-1, 12));
        seek(v, "링과의 간격", Store.SIDE_GAP, 0, 30, 6);
        toggle(v, "글자 뒤에 검은 배경", Store.SIDE_BG);
        toggle(v, "화면 눌어붙음 방지 (1분마다 조금씩 이동)", Store.BURN);
    }
    private void askPhone() { if (!Net.allowed(a)) a.requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, MainActivity.CALENDAR); }
    private void addAppColor() {
        chooseApp(a, pkg -> chooseColor(appName(pkg), Store.batteryColor(a), c -> {
            try { p.edit().putString(Store.APP_COLORS, Store.appColors(a).put(pkg, c).toString()).apply(); } catch (JSONException e) { say("저장하지 못했습니다."); }
        }));
    }
    private void touch(LinearLayout v) {
        note(v, "이 화면을 보는 동안 손길을 받는 자리가 주황색으로 보입니다. 그 자리의 손길은 뒤에 있는 앱에 전달되지 않습니다. 모두 '없음'이면 링이 손길을 받지 않습니다.");
        for (int i = 0; i < Actions.GESTURES.length; i++) {
            String g = Actions.GESTURES[i];
            int now = Actions.get(a, g);
            String name = Actions.GESTURE_NAMES[i], label = now == Actions.APP ? appName(p.getString("app_" + g, "")) : Actions.NAMES[now];
            row(v, name, label, () -> new AlertDialog.Builder(a).setTitle(name).setSingleChoiceItems(Actions.NAMES, now, (x, w) -> {
                x.dismiss();
                p.edit().putInt("act_" + g, w).apply();
                if (w == Actions.APP) pickApp(g); else a.render();
            }).setNegativeButton("취소", null).show());
        }
        note(v, "음악이나 타이머 바를 옆으로 밀어 치웠을 때는, 링을 옆으로 밀면 바가 돌아옵니다.");
    }
    private void dynamic(LinearLayout v) {
        note(v, "소식이 있을 때 링이 옆으로 펼쳐집니다. 누르면 창이 열리고, 옆으로 밀면 접힙니다.");
        which(v);
        toggle(v, "다이나믹 링 사용", Store.DYN);
        if (OverlayService.instance != null)
            v.addView(ui.button("미리보기", 16, d.accent, d.onAccent, x -> OverlayService.instance.extras.event("재생 중", "이렇게 보여요", 0xFFFF4F9A, 0.6f, null, 5000)), ui.line(56, 8));
        section(v, "음악");
        toggle(v, "음악이 바뀔 때 알리기", Store.EV_MUSIC, this::askListener);
        toggle(v, "재생하는 동안 계속 펼치기", Store.MUSIC_KEEP);
        pick(v, "이전·다음을 길게 눌러 이동", Store.SEEK_SEC, new String[]{"5초", "10초", "15초", "30초"}, 1);
        button(v, "표시하지 않을 음악 앱", () -> pickApps("표시하지 않을 음악 앱", Store.MUSIC_SKIP));
        section(v, "알림");
        toggle(v, "새 알림의 제목과 내용", Store.EV_NOTI, this::askListener);
        note(v, "켜면 알림의 제목과 내용을 읽어 화면에 잠깐 띄웁니다. 저장하거나 보내지 않습니다. 수업 중 화면을 보여 줄 때는 꺼 두세요.");
        pick(v, "알림이 오면", Store.NOTI_OPEN, new String[]{"바에 내용 보이기", "앱 이름만, 눌러서 보기", "창을 바로 열기"}, 0);
        pick(v, "바가 머무는 시간", Store.NOTI_TIME, new String[]{"3초", "5초", "8초", "15초", "30초"}, 1);
        pick(v, "저절로 열린 창의 시간", Store.WIN_TIME, new String[]{"3초", "5초", "8초", "15초", "30초"}, 1);
        pick(v, "창의 내용 줄 수", Store.NOTI_LINES, new String[]{"1줄", "2줄", "3줄", "4줄", "5줄", "6줄"}, 2);
        toggle(v, "잠금 화면에서도 내용 보이기", Store.LOCK_TEXT);
        button(v, "표시하지 않을 알림 앱", () -> pickApps("표시하지 않을 알림 앱", Store.NOTI_SKIP));
        needListener(v, Store.EV_MUSIC, Store.EV_NOTI);
        section(v, "그 밖의 소식");
        toggle(v, "타이머가 도는 동안 펼치기", Store.TIMER_BAR);
        toggle(v, "충전 시작·완료, 배터리 부족", Store.EV_POWER);
        toggle(v, "카메라·마이크 사용", Store.EV_USE);
        toggle(v, "화면 녹화 시작 (알림 접근 필요)", Store.EV_REC);
        toggle(v, "진동·방해금지·절전·비행기·다크 모드", Store.EV_MODE);
        pick(v, "모드가 바뀌면", Store.MODE_STYLE, new String[]{"아이콘이 떨어짐", "옆으로 펼침"}, 0);
        section(v, "바의 모양");
        pick(v, "길이", Store.BAR_LEN, new String[]{"아주 좁게", "좁게", "보통", "넓게", "아주 넓게"}, 2);
        pick(v, "끝 모양", Store.BAR_SHAPE, Extras.BAR_SHAPES, 0);
        pick(v, "색", Store.BAR_COLOR, new String[]{"검은색", "흰색", "다크 모드 따라가기", "직접 정하기"}, 0, () -> { if (p.getInt(rk(Store.BAR_COLOR), 0) == 3) chooseColor("바 색", p.getInt(rk("barInk"), 0xFF1B2A4A), c -> p.edit().putInt(wk("barInk"), c).apply()); });
        pick(v, "링 움직임", Store.BAR_ANIM, Extras.BAR_ANIMS, 0);
        pick(v, "음악 움직임", Store.MUSIC_ANIM, Extras.MUSIC_ANIMS, 0);
        v.addView(ui.text("글자 크기", 15, d.sub, false), ui.line(-1, 12));
        seek(v, "바 글자 크기", Store.BAR_TEXT, 10, 20, 14);
    }
    private void position(LinearLayout v) {
        DisplayMetrics m = new DisplayMetrics();
        a.getWindowManager().getDefaultDisplay().getRealMetrics(m);
        boolean main = OverlayService.isMain(m), tall = main && m.heightPixels > m.widthPixels;
        String where = main ? "place_m" : "place_c";
        boolean camera = p.getInt(where, 0) == 0;
        String k = !camera ? main ? "sm_" : "sc_" : tall ? "p_" : main ? "m_" : "c_";
        section(v, tall ? "펼친 세로 화면" : main ? "펼친 화면" : "접은 화면");
        note(v, OverlayService.instance == null ? "먼저 카메라 링을 켜 주세요."
                : OverlayService.instance.holeFound ? "카메라 위치를 자동으로 찾았습니다. 어긋날 때만 맞추세요. 길게 누르면 10칸씩 움직입니다."
                : "카메라 구멍을 자동으로 찾지 못했습니다. 링이 안 보이면 아래 '카메라를 못 찾아도 표시'를 켜고 위치를 맞추세요.");
        pick(v, "링 자리", where, new String[]{"카메라 둘레", "상태 표시줄 왼쪽", "상태 표시줄 가운데", "상태 표시줄 오른쪽"}, 0);
        if (!camera) pick(v, "링 안에 표시", Store.INSIDE, new String[]{"배터리 숫자", "Wi-Fi·5G·LTE", "시각", "온도", "비우기"}, 0);
        if (OverlayService.instance != null)
            v.addView(ui.button("손가락으로 끌어 맞추기", 16, d.accent, d.onAccent, x -> OverlayService.instance.extras.startAdjust()), ui.line(56, 8));
        stepper(v, "좌우", k + "x", "왼쪽", "오른쪽");
        stepper(v, "위아래", k + "y", "위", "아래");
        stepper(v, "크기", k + "r", "작게", "크게");
        button(v, "위치 되돌리기", () -> {
            SharedPreferences.Editor e = p.edit().remove(k + "x").remove(k + "y").remove(k + "r");
            // 세로 화면에서 기준 방향까지 지우면 카메라 위치를 계산할 수 없으므로 가로 화면에서만 지운다.
            if (main && !tall && camera) e.remove(Store.UPRIGHT);
            e.apply();
            a.render();
        });
        toggle(v, "카메라를 못 찾아도 표시", Store.FORCE);
        pick(v, "휴대폰을 거꾸로 들었을 때", Store.TURN180, new String[]{"카메라를 따라 아래에", "위쪽 가운데에", "숨기기"}, 0);
        if (OverlayService.instance != null) v.addView(ui.text("진단: " + OverlayService.instance.info, 12, d.sub, false), ui.line(-1, 14));
    }
    private void hide(LinearLayout v) {
        section(v, "화면별");
        toggle(v, "접은 화면에서 링 표시", Store.ON_COVER);
        toggle(v, "펼친 화면에서 링 표시", Store.ON_MAIN);
        toggle(v, "접은 가로 화면에서 숨기기", Store.HIDE_LAND);
        toggle(v, "홈 화면에서 숨기기", Store.HIDE_HOME);
        toggle(v, "잠금 화면에서 숨기기", Store.HIDE_LOCK);
        section(v, "앱별");
        toggle(v, "은행·카드·증권·결제·인증 앱에서 숨기기", Store.HIDE_BANK);
        note(v, "앱 이름으로 짐작하므로 빠지는 앱이 있을 수 있습니다. 그런 앱은 '숨길 앱 고르기'에 더해 주세요.");
        toggle(v, "게임에서 숨기기", Store.HIDE_GAME);
        toggle(v, "영상 앱에서 숨기기", Store.HIDE_VIDEO);
        Set<String> now = p.getStringSet(Store.HIDE_APPS, Collections.emptySet());
        button(v, "숨길 앱 고르기" + (now.isEmpty() ? "" : " (" + now.size() + "개)"), () -> pickApps("링을 숨길 앱", Store.HIDE_APPS));
        section(v, "전체 화면");
        toggle(v, "가로 전체 화면에서 숨기기", Store.HIDE_FULL);
        toggle(v, "세로 전체 화면에서도 숨기기", Store.HIDE_TALL);
        if (Store.on(a, Store.HIDE_FULL) && !Settings.canDrawOverlays(a)) {
            note(v, "전체 화면인지 알아내려면 '다른 앱 위에 표시' 권한이 필요합니다. 허용하기 전에는 이 기능이 작동하지 않습니다.");
            v.addView(ui.button("권한 허용하기", 16, d.accent, d.onAccent, x -> overlayPermission()), ui.line(56, 8));
        }
        section(v, "밤에 흐리게");
        toggle(v, "밤에 링을 흐리게", Store.NIGHT);
        hour(v, "시작", Store.NIGHT_FROM, 22);
        hour(v, "끝", Store.NIGHT_TO, 7);
    }
    private void overlayPermission() { Actions.open(a, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName()))); }
    private void timer(LinearLayout v) {
        section(v, "큰 타이머");
        toggle(v, "펼친 화면에서 큰 타이머", Store.BIG);
        toggle(v, "펼치면 큰 타이머 자동으로 열기", Store.AUTO_OPEN);
        section(v, "끝날 때");
        toggle(v, "소리", Store.SOUND);
        button(v, "알람 소리 고르기", () -> {
            String s = p.getString(Store.RINGTONE, "");
            try {
                a.startActivityForResult(new Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, s.isEmpty() ? null : Uri.parse(s)), MainActivity.PICK_SOUND);
            } catch (RuntimeException e) { say("소리를 고르는 화면을 열 수 없습니다."); }
        });
        toggle(v, "진동", Store.VIBRATE);
        toggle(v, "손전등 깜박임", Store.BLINK);
        note(v, "타이머 버튼을 길게 누르면 삭제할 수 있습니다. 앱 아이콘을 길게 누르거나 빠른 설정에 '폴드 링 타이머'를 추가해도 시작할 수 있습니다.");
    }
    /** 교시 시간과 요일별 수업 */
    private void lessons(LinearLayout v) {
        Schedule s = Widgets.times(a);
        if (s == null || s.isEmpty()) {
            note(v, "교시 시간을 먼저 적으면 요일별 수업을 넣을 수 있습니다. 위젯, 링, 자동 꾸밈이 함께 씁니다.");
            v.addView(ui.button("교시 시간 입력", 17, d.accent, d.onAccent, x -> editSchedule(false)), ui.line(58, 16));
            return;
        }
        note(v, "요일을 누르고 교시마다 반이나 과목을 적어 주세요. 비워 두면 빈 시간입니다. 이 휴대폰에만 저장됩니다.");
        Lessons l = Widgets.lessons(a);
        List<Lessons.Row> rows = new java.util.ArrayList<>();
        for (Lessons.Row r : Lessons.rows(s, l, 0)) if (r.index >= 0) rows.add(r);
        int today = java.time.LocalDate.now().getDayOfWeek().getValue() - 1;
        LinearLayout head = ui.row();
        head.addView(new View(a), ui.cell(1, 0.7f, 0));
        for (int i = 0; i < 5; i++) { int day = i; head.addView(ui.button("월화수목금".substring(i, i + 1), 17, i == today ? d.accent : d.card, i == today ? d.onAccent : d.text, x -> editDay(s, l, day, 0)), ui.cell(48, 1, 5)); }
        v.addView(head, ui.line(-1, 18));
        for (Lessons.Row r : rows) {
            LinearLayout line = ui.row();
            TextView n = ui.text(r.name, 14, d.sub, true);
            n.setMaxLines(1);
            line.addView(n, ui.cell(-1, 0.7f, 0));
            for (int i = 0; i < 5; i++) {
                int day = i;
                String text = l.get(i, r.index);
                Button b = ui.button(text, text.length() > 4 ? 12 : 15, text.isEmpty() ? d.card & 0xFFFFFF | 0x59000000 : d.card, d.text, x -> editDay(s, l, day, r.index));
                b.setPadding(ui.dp(2), 0, ui.dp(2), 0); b.setMaxLines(2);
                b.setContentDescription("월화수목금".charAt(i) + "요일 " + r.name + " " + (text.isEmpty() ? Lessons.FREE : text));
                line.addView(b, ui.cell(48, 1, 5));
            }
            v.addView(line, ui.line(-1, 5));
        }
        button(v, "교시 시간 고치기", () -> editSchedule(false));
        if (!l.empty()) button(v, "요일별 수업 모두 지우기", () -> new AlertDialog.Builder(a).setMessage("월요일부터 금요일까지 적은 수업을 모두 지울까요? 교시 시간은 그대로 둡니다.")
                .setPositiveButton("지우기", (x, y) -> { p.edit().remove(Store.LESSONS).apply(); Widgets.update(a); a.render(); }).setNegativeButton("취소", null).show());
    }
    /** 하루치 수업을 한 번에 적는다. 키보드의 '다음'으로 넘어간다. */
    private void editDay(Schedule s, Lessons l, int day, int focus) {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(22), ui.dp(8), ui.dp(22), 0);
        List<EditText> all = new java.util.ArrayList<>();
        for (Lessons.Row r : Lessons.rows(s, l, day)) {
            if (r.index < 0) continue;
            LinearLayout line = ui.row();
            line.addView(ui.text(r.name + "\n" + AutoRule.clock(r.start / 60), 14, 0xFF7A8490, false), ui.cell(-1, 0.5f, 0));
            EditText e = new EditText(a);
            e.setText(l.get(day, r.index)); e.setHint(Lessons.FREE); e.setSingleLine(true); e.setTextSize(18); e.setMinHeight(ui.dp(48));
            e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(20)});
            e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
            e.setContentDescription(r.name);
            line.addView(e, ui.cell(-1, 1.5f, 8));
            box.addView(line);
            all.add(e);
        }
        if (all.isEmpty()) return;
        all.get(all.size() - 1).setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.addView(box);
        AlertDialog q = new AlertDialog.Builder(a).setTitle("월화수목금".charAt(day) + "요일 수업").setView(scroll)
                .setPositiveButton("저장", (x, y) -> {
                    for (int i = 0; i < all.size(); i++) l.set(day, i, all.get(i).getText().toString());
                    p.edit().putString(Store.LESSONS, l.toString()).apply();
                    Widgets.update(a); a.render();
                }).setNegativeButton("취소", null).create();
        // 키보드가 올라와도 저장 단추가 보이게 창을 줄인다.
        q.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        q.show();
        EditText at = all.get(Math.min(focus, all.size() - 1));
        at.requestFocus(); at.setSelection(at.length());
    }
    private void widget(LinearLayout v) {
        int now = Math.max(0, Math.min(WidgetArt.LOOKS.length - 1, p.getInt(Store.WIDGET_LOOK, 1)));
        android.widget.HorizontalScrollView h = new android.widget.HorizontalScrollView(a);
        h.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = ui.row();
        for (int i = 1; i < WidgetArt.LOOKS.length; i++) {
            int k = i;
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
            at.leftMargin = i == 1 ? 0 : ui.dp(10);
            strip.addView(WidgetConfig.card(ui, Widgets.preview(a, 0, WidgetArt.CLOCK, i, 330, 160, ui.dp(168)), WidgetArt.LOOKS[i], i == now, () -> { p.edit().putInt(Store.WIDGET_LOOK, k).apply(); Widgets.update(a); a.render(); }), at);
        }
        h.addView(strip);
        h.post(() -> { android.view.View on = strip.getChildAt(Math.max(1, now) - 1); if (on != null) h.scrollTo(Math.max(0, on.getLeft() - ui.dp(60)), 0); });
        v.addView(h, ui.line(-1, 14));
        note(v, "디자인을 고른 뒤, 추가할 위젯을 누르세요. 놓은 뒤에도 위젯마다 따로 바꿀 수 있습니다.");
        int width = v.getLayoutParams() != null && v.getLayoutParams().width > 0 ? v.getLayoutParams().width : Math.min(ui.dp(640), a.getResources().getDisplayMetrics().widthPixels);
        int each = (width - v.getPaddingLeft() - v.getPaddingRight() - ui.dp(12)) / 2;
        LinearLayout pair = null;
        int[] order = {WidgetArt.CLOCK, WidgetArt.WIDE, WidgetArt.RING, WidgetArt.LESSON, WidgetArt.TODAY, WidgetArt.MONTH, WidgetArt.TABLE, WidgetArt.WEEK};
        for (int i = 0; i < order.length; i++) {
            int k = order[i];
            if (i % 2 == 0) { pair = ui.row(); pair.setGravity(Gravity.TOP); v.addView(pair, ui.line(-1, 12)); }
            boolean small = Widgets.SIZE[k][0] < 200;
            LinearLayout one = WidgetConfig.card(ui, Widgets.preview(a, 0, k, Math.max(1, now), Widgets.SIZE[k][0], Widgets.SIZE[k][1], small ? Math.round((each - ui.dp(20)) * 0.7f) : each - ui.dp(20)), Widgets.NAMES[k], false, () -> { if (!Api.pinWidget(a, Widgets.ALL[k])) say("홈 화면의 '위젯'에서 폴드 링을 골라 추가해 주세요."); });
            one.setContentDescription(Widgets.NAMES[k] + " 추가");
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(each, Ui.WRAP);
            at.leftMargin = i % 2 == 0 ? 0 : ui.dp(12);
            pair.addView(one, at);
        }
        button(v, p.getString(Store.SCHEDULE, "").isEmpty() ? "수업 시간표 입력" : "수업 시간표 고치기", () -> a.open("lessons"));
        section(v, "홈 화면에 놓인 위젯");
        android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(a);
        int count = 0;
        for (int i = 0; i < Widgets.ALL.length; i++) for (int id : m.getAppWidgetIds(new android.content.ComponentName(a, Widgets.ALL[i]))) {
            count++;
            LinearLayout r = ui.row();
            r.addView(ui.text(Widgets.NAMES[i], 16, d.text, false), ui.cell(-1, 1.4f, 0));
            r.addView(ui.button("찾기", 15, d.card, d.text, x -> { Widgets.flash = id; Widgets.update(a); new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { Widgets.flash = 0; Widgets.update(a.getApplicationContext()); }, 6000);
                Actions.open(a, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); }), ui.cell(46, 0.8f, 6));
            r.addView(ui.button("설정", 15, d.card, d.text, x -> a.startActivity(new Intent(a, WidgetConfig.class).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id))), ui.cell(46, 0.8f, 6));
            v.addView(r, ui.line(-1, 8));
        }
        if (count == 0) note(v, "아직 놓인 위젯이 없습니다.");
        else button(v, "놓인 위젯을 모두 '" + WidgetArt.LOOKS[Math.max(1, now)] + "' 디자인으로", () -> new AlertDialog.Builder(a).setMessage("홈 화면에 놓인 위젯이 모두 '" + WidgetArt.LOOKS[Math.max(1, now)] + "' 디자인으로 바뀝니다. 위젯마다 다시 바꿀 수 있습니다.")
                .setPositiveButton("바꾸기", (x, y) -> {
                    SharedPreferences.Editor e = p.edit();
                    for (Class<?> k : Widgets.ALL) for (int id : m.getAppWidgetIds(new android.content.ComponentName(a, k))) e.putInt("w" + id + "_" + Store.WIDGET_LOOK, Math.max(1, now));
                    e.apply(); Widgets.update(a); say("바꿨습니다."); a.render();
                }).setNegativeButton("취소", null).show());
        section(v, "예전 모습 위젯의 배경 진하기");
        seek(v, "배경 진하기", Store.WIDGET_BG, 0, 100, 70);
        button(v, "위젯에 적용", () -> { Widgets.update(a); say("적용했습니다."); });
        note(v, "시계는 홈 화면이 스스로 움직입니다. 배터리는 링이 켜져 있으면 바뀔 때마다, 꺼져 있으면 30분마다 새로 그립니다. 수업 남은 시간은 화면이 켜져 있을 때 1분마다 바뀝니다.");
    }
    private void start(LinearLayout v) {
        boolean on = OverlayService.instance != null;
        check(v, "1. 접근성", on, "링을 상태 표시줄 위에 그립니다. 꼭 필요합니다.", a::askEnable);
        check(v, "2. 링 맞추기", p.contains("c_x") || p.contains("m_x") || on && OverlayService.instance.holeFound, "카메라 구멍에 맞춥니다. 접은 화면과 펼친 화면에서 한 번씩 맞추세요.", () -> a.open("pos"));
        check(v, "3. 알림 접근 (선택)", RingListener.allowed(a), "음악과 새 알림을 링에 보여 줄 때 필요합니다.", this::askListener);
        check(v, "4. 다른 앱 위에 표시 (선택)", Settings.canDrawOverlays(a), "영상 등 전체 화면에서 링을 숨길 때 필요합니다.", this::overlayPermission);
        check(v, "5. 전화 (선택)", Net.allowed(a), "5G·LTE와 둘째 SIM 신호를 구분할 때 필요합니다.", this::askPhone);
        android.os.PowerManager power = (android.os.PowerManager) a.getSystemService(android.content.Context.POWER_SERVICE);
        check(v, "6. 배터리 제한 풀기 (권장)", power.isIgnoringBatteryOptimizations(a.getPackageName()), "휴대폰이 앱을 재워 링이 멈추는 일을 막습니다. 앱 정보 > 배터리에서 '제한 없음'을 고르세요.",
                () -> Actions.open(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))));
        check(v, "7. 휴대폰 아이콘 숨기기 (선택)", ShizukuLink.granted(a), "상태 표시줄의 기본 아이콘을 숨길 때 필요합니다. PC 없이 Shizuku로 허용할 수 있습니다.", () -> a.open("icons"));
        button(v, "링 다시 그리기", () -> { if (OverlayService.instance != null) OverlayService.instance.refresh(); else say("접근성에서 '폴드 링 표시'를 켜 주세요."); });
        section(v, "링이 사라졌다 나타나면");
        note(v, "사라진 이유와 시각입니다. 휴대폰 안에만 마지막 60줄을 남깁니다. '링 서비스 시작'이 자주 보이면 휴대폰이 앱을 끄는 것이니 위 6번을 풀어 주세요.");
        String[] log = App.ringLines(a);
        StringBuilder recent = new StringBuilder();
        for (int i = log.length - 1; i >= Math.max(0, log.length - 12); i--) recent.append(log[i]).append('\n');
        TextView lines = ui.text(log.length == 0 ? "아직 기록이 없습니다." : recent.toString().trim(), 13, d.text, false);
        lines.setTextIsSelectable(true);
        v.addView(lines, ui.line(-1, 10));
        button(v, "기록 모두 복사", () -> {
            ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("FoldRing", String.join("\n", App.ringLines(a))));
            say("복사했습니다. 개발 대화에 붙여 넣어 주세요.");
        });
        button(v, "모든 설정을 처음으로", () -> new AlertDialog.Builder(a).setTitle("모든 설정을 처음으로 되돌릴까요?").setMessage("링 모양, 위치, 시간표, 타이머 목록이 모두 지워집니다. 필요하면 먼저 백업하세요.")
                .setPositiveButton("되돌리기", (x, y) -> { TimerControl.stop(a); p.edit().clear().apply(); scope = ""; a.render(); }).setNegativeButton("취소", null).show());
    }
    private void check(LinearLayout v, String name, boolean ok, String why, Runnable r) {
        row(v, name, ok ? "완료" : "설정하기", r);
        note(v, why);
    }
    private void help(LinearLayout v) {
        String[][] all = {{"링은 무엇을 보여 주나요?", "채워진 정도가 배터리입니다. 아래 점 네 개는 Wi-Fi 세기이고, Wi-Fi가 꺼져 있으면 모바일 신호입니다. 색은 '상태별 색'에서 정합니다."},
            {"링이 카메라와 어긋나요", "'링 맞추기'에서 손가락으로 끌어 맞추세요. 접은 화면과 펼친 화면은 따로 저장됩니다."}, {"링이 안 보여요", "'더보기 > 권한 점검과 처음 설정'에서 접근성이 '완료'인지 보세요. '숨기기와 밤'의 조건에 걸렸을 수도 있습니다. 업데이트 뒤에 사라졌다면 접근성에서 '폴드 링 표시'를 껐다 켜 주세요."},
            {"스위치가 켜지지 않아요", "앱 정보 > 오른쪽 위 점 3개 > '제한된 설정 허용'을 누른 뒤 다시 켜세요."}, {"휴대폰 아이콘과 겹쳐요", "'링 옆 정보'에서 검은 배경을 켜거나, '휴대폰 아이콘 숨기기' 또는 Good Lock의 QuickStar로 아이콘을 숨기세요."},
            {"음악 창은 어떻게 여나요?", "음악이 재생될 때 링이나 펼쳐진 바를 누르세요. 이전·다음을 길게 누르면 곡 안에서 이동합니다."}, {"알림을 모아 보고 싶어요", "'누르기 동작'에서 원하는 동작을 '최근 알림 보기'로 바꾸세요. 창을 옆으로 밀면 다음 알림이 나옵니다."},
            {"시간마다 꾸밈을 바꾸고 싶어요", "'꾸밈 > 시간대별 자동 꾸밈'에서 정하세요. 직접 고친 설정은 지워지지 않고, 시간이 끝나면 평소 모습으로 돌아옵니다."}, {"배터리를 많이 쓰나요?", "기본 링은 값이 바뀔 때만 다시 그립니다. 움직이는 링, 초까지 보이는 시각, 인터넷 속도, 배경 맞추기는 조금 더 씁니다."}, {"내 정보는 안전한가요?", "인터넷은 업데이트 확인에만 씁니다. 알림 내용과 화면 밝기는 해당 기능을 켰을 때만 읽고, 저장하거나 보내지 않습니다."}};
        for (String[] h : all) { section(v, h[0]); note(v, h[1]); }
    }
    private void news(LinearLayout v) {
        String[][] all = {{"2.2.0", "위젯 새 디자인 5종(장면, 알약, 시간표, 글자, 계기판)과 바탕 그림 8가지. 지금 수업, 하루 수업표, 한 주 수업표 위젯과 요일별 수업 입력. 전에 놓은 위젯은 모습을 그대로 둠"}, {"2.1.0", "시간대별 자동 꾸밈: 수업, 저녁, 주말처럼 요일과 시간에 따라 꾸밈이 저절로 바뀜. 수업 시간표에 맞출 수도 있음. 흰 화면에서 링 옆 숫자가 안 읽히던 문제를 고침"}, {"2.0.3", "잠금을 푼 뒤 링이 돌아오지 않을 수 있던 문제를 고치고, 옆 정보를 켰을 때 배터리를 덜 쓰게 함"}, {"2.0.2", "링이 잠깐씩 사라지던 문제를 막고, 사라진 이유를 기록함. 흰 배경에서도 옆 글자가 읽히게 테두리를 넣고, 알림 아이콘과 겹치지 않게 왼쪽을 더 비움. 배터리 숨기는 방법 안내"}, {"2.0.1", "중간 밝기 배경에서 글자가 검게 나오던 문제, 옆 정보가 휴대폰 아이콘을 덮던 문제, 홈 화면에서 링이 사라지던 문제를 고침. 상태 아이콘 고르기, 양 끝 비워 두기 추가"}, {"2.0.0", "새 첫 화면, 꾸밈 12가지와 내 꾸밈 저장, 재질 링 8종, 내 사진 링, 배터리 기록과 남은 시간, 이어폰·워치 잔량, 새 아이콘"}, {"1.7.1", "휴대폰 아이콘 숨기기를 PC 없이 Shizuku로 허용"}, {"1.7.0", "링 중심 첫 화면, 링 모양 36종, 신호 점, 상태별 색, 세로·가로 따로 설정, 은행 앱 자동 숨김, 알림 창, 위젯별 설정, 도움말"}, {"1.6.0", "끌어서 위치 맞추기, 앱 안 미리보기, 시계 위젯"}, {"1.5.0", "전체 화면 숨김 수정, 안전 모드"},
            {"1.4.0", "앱별 색, 5G·LTE, 맨 위로 가기"}, {"1.3.0", "링 옆 정보, 누르기 동작, 다이나믹 링, 위젯, 백업"}, {"1.2.0", "수업 시간, 알림, 음악, 충전 표시"}, {"1.1.0", "자동 업데이트"}, {"1.0.0", "첫 버전"}};
        for (String[] h : all) { section(v, h[0]); note(v, h[1]); }
    }

    private static final String[][] ICONS = {{"battery", "배터리"}, {"wifi", "Wi-Fi"}, {"mobile", "모바일 신호"}, {"volume", "소리·진동"}, {"bluetooth", "블루투스"},
            {"alarm_clock", "알람"}, {"zen", "방해금지"}, {"nfc", "NFC"}, {"rotate", "화면 회전"}, {"location", "위치"}, {"vpn", "VPN"}, {"airplane", "비행기 모드"}, {"hotspot", "핫스팟"}, {"clock", "시계"}};
    private void icons(LinearLayout v) {
        if (!ShizukuLink.granted(a)) {
            boolean has = ShizukuLink.installed(a), live = ShizukuLink.running();
            note(v, "휴대폰 설정을 바꾸는 권한이 필요합니다. 한 번만 허용하면 휴대폰을 껐다 켜거나 Shizuku를 지워도 유지됩니다.");
            section(v, "휴대폰에서 허용 (Shizuku)");
            row(v, "1. Shizuku 설치", has ? "완료" : "설치하기", this::shizukuApp);
            row(v, "2. Shizuku 시작", live ? "완료" : "열기", this::shizukuApp);
            if (!live) note(v, "Wi-Fi에 연결하고 Shizuku에서 '무선 디버깅을 통해 시작'을 고른 뒤 안내대로 페어링하세요. 코드를 알림에서 입력하므로 Shizuku의 알림을 허용해야 합니다.");
            row(v, "3. 폴드 링 허용", "허용하기", () -> {
                if (!ShizukuLink.running()) { say(has ? "먼저 Shizuku를 시작해 주세요." : "먼저 Shizuku를 설치해 주세요."); return; }
                ShizukuLink.start(a);
            });
            if (!ShizukuLink.message.isEmpty()) v.addView(ui.text(ShizukuLink.message, 15, d.text, false), ui.line(-1, 8));
            section(v, "PC에서 허용");
            String command = "adb shell pm grant " + a.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS";
            note(v, "Shizuku가 시작되지 않을 때 쓰세요. 개발자 옵션에서 'USB 디버깅'을 켜고 PC에 연결한 뒤, PowerShell에서 아래 명령을 실행하세요.");
            TextView t = ui.text(command, 14, d.text, false);
            t.setTextIsSelectable(true);
            t.setTypeface(Typeface.MONOSPACE);
            v.addView(t, ui.line(-1, 12));
            button(v, "명령 복사", () -> {
                ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("adb", command));
                say("복사했습니다.");
            });
            note(v, "삼성 Good Lock의 QuickStar에서도 아이콘을 숨길 수 있습니다.");
            return;
        }
        if (!ShizukuLink.message.isEmpty()) v.addView(ui.text(ShizukuLink.message, 15, d.text, false), ui.line(-1, 8));
        note(v, "켜면 휴대폰의 그 아이콘을 숨깁니다. 기종에 따라 숨겨지지 않는 아이콘도 있습니다. 앱을 지우기 전에 '모두 다시 보이기'를 눌러 주세요.");
        String raw = Settings.Secure.getString(a.getContentResolver(), "icon_blacklist");
        Set<String> now = new TreeSet<>();
        if (raw != null) for (String s : raw.split(",")) if (!s.trim().isEmpty()) now.add(s.trim());
        for (String[] i : ICONS) {
            Switch s = plain(i[1] + " 숨기기", now.contains(i[0]));
            s.setOnCheckedChangeListener((x, on) -> { if (on) now.add(i[0]); else now.remove(i[0]); saveIcons(now); });
            v.addView(s, ui.line(52, 2));
        }
        if (android.os.Build.MANUFACTURER.equalsIgnoreCase("samsung")) {
            section(v, "배터리가 안 숨겨지면");
            note(v, "삼성 휴대폰의 배터리 표시는 여기서 숨겨지지 않을 수 있습니다. Good Lock > QuickStar > Visibility of indicator icons(표시 아이콘 고르기)에서 배터리를 끄세요. 왼쪽의 알림 아이콘은 휴대폰 설정 > 알림 > 고급 설정에서 줄이거나 끌 수 있습니다.");
            button(v, "Good Lock 열기", () -> {
                Intent i = a.getPackageManager().getLaunchIntentForPackage("com.samsung.android.goodlock");
                Actions.open(a, i != null ? i : new Intent(Intent.ACTION_VIEW, Uri.parse("samsungapps://ProductDetail/com.samsung.android.goodlock")));
            });
        }
        button(v, "모두 다시 보이기", () -> { for (String[] i : ICONS) now.remove(i[0]); saveIcons(now); a.render(); });
    }
    /** 설치되어 있으면 열고, 없으면 Play 스토어로 간다. */
    private void shizukuApp() {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(ShizukuLink.APP);
        if (i != null) { Actions.open(a, i); return; }
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + ShizukuLink.APP)).setPackage("com.android.vending")); }
        catch (RuntimeException e) { Actions.open(a, new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + ShizukuLink.APP))); }
    }
    private void saveIcons(Set<String> s) {
        try { Settings.Secure.putString(a.getContentResolver(), "icon_blacklist", s.isEmpty() ? null : String.join(",", s)); }
        catch (SecurityException e) { say("바꾸지 못했습니다. 권한을 다시 허용해 주세요."); }
    }
    private void data(LinearLayout v) {
        section(v, "백업");
        note(v, "디자인, 위치, 시간표, 타이머 목록을 파일로 저장하고 불러옵니다.");
        button(v, "설정을 파일로 저장", () -> file(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "FoldRing-settings.json"), MainActivity.SAVE));
        button(v, "파일에서 불러오기", () -> file(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), MainActivity.LOAD));
        section(v, "업데이트");
        note(v, "지금 버전 " + Updater.self(a).versionName);
        toggle(v, "자동 업데이트", Updater.AUTO);
        button(v, "지금 확인", () -> Updater.manual(a));
        if (!Updater.message.isEmpty()) v.addView(ui.text(Updater.message, 15, d.text, false), ui.line(-1, 8));
        section(v, "링이 멈추거나 사라질 때");
        String log = App.p(a).getString(App.LOG, "");
        if (!log.isEmpty()) {
            note(v, "마지막 오류: " + log.split("\n")[0]);
            button(v, "오류 기록 복사", () -> {
                ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("FoldRing", log));
                say("복사했습니다. 개발 대화에 붙여 넣어 주세요.");
            });
        }
        button(v, "권한 점검 열기", () -> a.open("start"));
    }
    private void file(Intent i, int code) {
        try { a.startActivityForResult(i, code); } catch (RuntimeException e) { say("파일을 고르는 화면을 열 수 없습니다."); }
    }

    // ---------- 결과 ----------
    void result(int code, Intent data) {
        if (code == MainActivity.PICK_SOUND) {
            Uri u = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            if (u != null) p.edit().putString(Store.RINGTONE, u.toString()).apply();
            return;
        }
        if (data.getData() == null) return;
        if (code == MainActivity.PHOTO) {
            try { PhotoView.open(a, data.getData()); } catch (IOException | RuntimeException e) { say("이 사진은 열 수 없습니다. 다른 사진을 골라 주세요."); }
            return;
        }
        try {
            if (code == MainActivity.SAVE) {
                try (OutputStream out = a.getContentResolver().openOutputStream(data.getData(), "wt")) { out.write(export().getBytes("UTF-8")); }
                say("저장했습니다.");
            } else if (code == MainActivity.LOAD) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                try (InputStream in = a.getContentResolver().openInputStream(data.getData())) {
                    byte[] x = new byte[8192];
                    for (int n; (n = in.read(x)) > 0 && b.size() < 1000000; ) b.write(x, 0, n);
                }
                load(new JSONObject(b.toString("UTF-8")));
                say("불러왔습니다.");
            }
        } catch (IOException | JSONException | RuntimeException e) { say("폴드 링 설정 파일이 아니거나 읽을 수 없습니다. 바뀐 것은 없습니다."); }
    }
    /** 진행 중인 타이머와 업데이트 기록은 백업하지 않는다. */
    private static boolean skip(String key) { return key.matches("t[A-Z].*|update.*|w[0-9]+_.*|kitUndo|autoPause"); }
    private String export() throws JSONException {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            if (skip(e.getKey())) continue;
            Object x = e.getValue();
            o.put(e.getKey(), x instanceof Set ? new JSONArray((Set<?>) x) : x);
        }
        return new JSONObject().put("app", "FoldRing").put("version", 1).put("settings", o).toString(2);
    }
    /** 값의 종류가 지금 설정과 맞는 것만 받아들인다. */
    private void load(JSONObject file) throws JSONException {
        if (!"FoldRing".equals(file.optString("app"))) throw new JSONException("app");
        JSONObject o = file.getJSONObject("settings");
        Map<String, ?> now = p.getAll();
        SharedPreferences.Editor e = p.edit();
        for (java.util.Iterator<String> i = o.keys(); i.hasNext(); ) {
            String k = i.next();
            Object x = o.get(k), old = now.get(k);
            if (skip(k)) continue;
            if (x instanceof JSONArray) {
                Set<String> s = new HashSet<>();
                for (int n = 0; n < ((JSONArray) x).length(); n++) s.add(((JSONArray) x).getString(n));
                if (k.equals(Store.HIDE_APPS) || k.equals(Store.NOTI_SKIP) || k.equals(Store.MUSIC_SKIP)) e.putStringSet(k, s);
            } else if (old != null && old.getClass() != x.getClass()) continue;
            else if (x instanceof Boolean) e.putBoolean(k, (Boolean) x);
            else if (x instanceof Integer) e.putInt(k, (Integer) x);
            else if (x instanceof String) e.putString(k, (String) x);
        }
        e.apply();
    }

    // ---------- 대화 상자 ----------
    private void say(String s) { android.widget.Toast.makeText(a, s, android.widget.Toast.LENGTH_LONG).show(); }

    private void ask(String title, String key, String hint, boolean date) {
        EditText box = new EditText(a);
        box.setText(p.getString(key, ""));
        box.setHint(hint);
        box.setSingleLine();
        FrameLayout w = new FrameLayout(a);
        w.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), 0);
        w.addView(box);
        AlertDialog x = new AlertDialog.Builder(a).setTitle(title).setView(w).setPositiveButton("저장", null).setNegativeButton("취소", null).create();
        x.show();
        x.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String s = box.getText().toString().trim();
            if (date && !s.isEmpty()) {
                try { java.time.LocalDate.parse(s); } catch (RuntimeException e) { box.setError("2027-03-02처럼 적어 주세요"); return; }
            }
            p.edit().putString(key, s).apply();
            x.dismiss();
            if (date) ask("D-day 이름", Store.DDAY_NAME, "예: 개학 (비워도 됩니다)", false); else a.render();
        });
    }
    private void dday() { ask("D-day 날짜", Store.DDAY, "2027-03-02", true); }

    interface Picked { void app(String pkg); }
    private static Map<String, String> apps(android.app.Activity a) {
        PackageManager m = a.getPackageManager();
        Map<String, String> out = new LinkedHashMap<>();
        List<ResolveInfo> list = m.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(list, new ResolveInfo.DisplayNameComparator(m));
        for (ResolveInfo r : list) out.put(r.activityInfo.packageName, r.loadLabel(m).toString());
        out.remove(a.getPackageName());
        return out;
    }
    static void chooseApp(android.app.Activity a, Picked done) {
        Map<String, String> all = apps(a);
        String[] ids = all.keySet().toArray(new String[0]);
        new AlertDialog.Builder(a).setTitle("앱 고르기").setItems(all.values().toArray(new String[0]), (x, i) -> done.app(ids[i])).setNegativeButton("취소", null).show();
    }
    private String appName(String pkg) {
        try { return a.getPackageManager().getApplicationLabel(a.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (PackageManager.NameNotFoundException e) { return "앱을 골라 주세요"; }
    }
    private void pickApp(String gesture) { chooseApp(a, pkg -> { p.edit().putString("app_" + gesture, pkg).apply(); a.render(); }); }
    private void pickApps(String title, String key) {
        Map<String, String> all = apps(a);
        String[] ids = all.keySet().toArray(new String[0]);
        Set<String> now = new HashSet<>(p.getStringSet(key, Collections.emptySet()));
        boolean[] on = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) on[i] = now.contains(ids[i]);
        new AlertDialog.Builder(a).setTitle(title).setMultiChoiceItems(all.values().toArray(new String[0]), on, (x, i, c) -> { if (c) now.add(ids[i]); else now.remove(ids[i]); })
                .setPositiveButton("저장", (x, y) -> { p.edit().putStringSet(key, now).apply(); a.render(); }).setNegativeButton("취소", null).show();
    }
    /** ring: 저장하면 링에 수업 시간도 보여 준다 */
    private void editSchedule(boolean ring) {
        EditText box = new EditText(a);
        String saved = p.getString(Store.SCHEDULE, "");
        box.setText(saved.isEmpty() ? Store.EXAMPLE : saved);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setMinLines(8);
        box.setGravity(Gravity.TOP);
        FrameLayout wrap = new FrameLayout(a);
        wrap.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), 0);
        wrap.addView(box);
        AlertDialog x = new AlertDialog.Builder(a).setTitle("수업 시간표 (월~금)")
                .setMessage("예시입니다. 우리 학교 시간에 맞게 고쳐 주세요. 사이 시간은 '쉬는 시간'으로 표시됩니다.")
                .setView(wrap).setPositiveButton("저장", null).setNegativeButton("취소", (q, y) -> a.render()).create();
        x.show();
        x.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = box.getText().toString().trim();
            try {
                boolean empty = Schedule.parse(text).isEmpty();
                SharedPreferences.Editor e = p.edit().putString(Store.SCHEDULE, text);
                if (ring) e.putBoolean(Store.CLASS, !empty);
                e.apply();
                Widgets.update(a);
                x.dismiss();
                a.render();
            } catch (IllegalArgumentException z) { box.setError(z.getMessage()); }
        });
    }
    private void needListener(LinearLayout v, String... keys) {
        boolean need = false;
        for (String k : keys) need |= Store.on(a, k);
        if (need && !RingListener.allowed(a)) v.addView(ui.button("알림 접근 권한이 필요해요. 켜기", 16, d.accent, d.onAccent, x -> askListener()), ui.line(56, 6));
    }
    private void askListener() {
        if (RingListener.allowed(a)) return;
        new AlertDialog.Builder(a).setTitle("알림 접근 권한")
                .setMessage("새 알림과 음악을 표시하는 데 필요합니다. 목록에서 '폴드 링 알림·음악'을 켜 주세요.\n\n알림의 제목과 내용은 동적 링에서 '새 알림의 제목과 내용'을 켰을 때만 읽어 화면에 띄우고, 저장하거나 보내지 않습니다.")
                .setPositiveButton("설정 열기", (x, y) -> a.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")))
                .setNegativeButton("닫기", null).show();
    }

    // ---------- 부품 ----------
    private void section(LinearLayout v, String s) { v.addView(ui.text(s, 18, d.text, true), ui.line(-1, 28)); }
    private void note(LinearLayout v, String s) { v.addView(ui.text(s, 14, d.sub, false), ui.line(-1, 10)); }
    private void button(LinearLayout v, String s, Runnable r) { v.addView(ui.button(s, 16, d.card, d.text, x -> r.run()), ui.line(52, 8)); }
    private void row(LinearLayout v, String name, String value, Runnable r) { ui.row(v, name, value, r); }
    private void pick(LinearLayout v, String name, String key, String[] items, int def) { pick(v, name, key, items, def, null); }
    private void pick(LinearLayout v, String name, String key, String[] items, int def, Runnable after) {
        int now = Math.max(0, Math.min(items.length - 1, p.getInt(rk(key), def)));
        row(v, name, items[now], () -> new AlertDialog.Builder(a).setTitle(name).setSingleChoiceItems(items, now, (x, i) -> {
            x.dismiss();
            p.edit().putInt(wk(key), i).apply();
            a.render();
            if (after != null) after.run();
        }).setNegativeButton("취소", null).show());
    }
    private void hour(LinearLayout v, String name, String key, int def) {
        String[] h = new String[24];
        for (int i = 0; i < 24; i++) h[i] = i + "시";
        pick(v, name, key, h, def);
    }
    private void seek(LinearLayout v, String name, String key, int min, int max, int def) {
        SeekBar b = new SeekBar(a);
        b.setMax(max - min);
        b.setProgress(p.getInt(rk(key), def) - min);
        b.setContentDescription(name);
        b.setProgressTintList(ColorStateList.valueOf(d.accent));
        b.setThumbTintList(ColorStateList.valueOf(d.accent));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int n, boolean user) { if (user) p.edit().putInt(wk(key), n + min).apply(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        v.addView(b, ui.line(48, 4));
    }
    private View card(Design x) {
        boolean on = x == current();
        LinearLayout r = ui.row();
        r.setPadding(ui.dp(14), 0, ui.dp(16), 0);
        GradientDrawable g = ui.round(d.card, 20);
        if (on) g.setStroke(ui.dp(3), d == Design.TICKS ? d.text : d.accent);
        r.setBackground(g);
        RingPainter painter = new RingPainter();
        View icon = new View(a) {
            @Override protected void onDraw(Canvas c) {
                float s = getResources().getDisplayMetrics().density, cy = getHeight() / 2f, cx = getWidth() / 2f;
                Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
                q.setColor(0xFF000000);
                if (x == Design.CAPSULE) c.drawRoundRect(0, cy - 17 * s, getWidth(), cy + 17 * s, 17 * s, 17 * s, q);
                else if (x == Design.UNFOLD) {
                    q.setColor(x.accent);
                    c.drawRoundRect(2 * s, cy - 26 * s, getWidth() - 2 * s, cy + 26 * s, 8 * s, 8 * s, q);
                    q.setColor(x.onAccent); q.setTextSize(20 * s); q.setTextAlign(Paint.Align.CENTER); q.setTypeface(Typeface.DEFAULT_BOLD);
                    c.drawText("12:40", cx, cy + 7 * s, q);
                    return;
                }
                float hole = x == Design.CAPSULE ? 8 * s : 11 * s;
                q.setColor(x == Design.CAPSULE ? 0xFF2A302D : 0xFF000000);
                c.drawCircle(cx, cy, hole, q);
                painter.draw(c, x, cx, cy, hole, x == Design.CAPSULE ? 3 * s : 4 * s, 2 * s, 0.72f, x == Design.SINGLE ? -1 : 0.63f, x.battery, x.timer, 16);
            }
        };
        r.addView(icon, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(60)));
        LinearLayout words = ui.column();
        words.addView(ui.text(x.title, 17, d.text, true));
        words.addView(ui.text(x.note, 14, d.sub, false));
        r.addView(words, ui.cell(-1, 1, 14));
        if (on) r.addView(ui.text("사용 중", 14, d.text, true));
        r.setClickable(true); r.setFocusable(true);
        r.setContentDescription(x.title + ", " + x.note + (on ? ", 사용 중" : ""));
        r.setOnClickListener(v -> { if (scope.isEmpty()) Store.setDesign(a, x); else p.edit().putInt("design" + scope, x.ordinal()).apply(); a.render(); });
        return r;
    }
    private void colors(LinearLayout v, String name, String key, int standard) {
        int now = p.getInt(rk(key), 0);
        int[] all = {0, 1, 0xFF2F7BFF, 0xFF00C26E, 0xFFFFC400, 0xFFFF6A00, 0xFFF0186C, 0xFFFFFFFF};
        String[] names = {"디자인 기본색", "자동 흰색·검은색", "파랑", "초록", "노랑", "주황", "분홍", "흰색"};
        v.addView(ui.text(name, 15, d.sub, false), ui.line(-1, 10));
        LinearLayout r = ui.row();
        for (int i = 0; i < all.length; i++) {
            int value = all[i], shown = value == 0 ? standard : value == 1 ? 0xFF8A93A0 : value;
            Button b = ui.button(value == 0 ? "기본" : value == 1 ? "자동" : now == value ? "✓" : "", 12, shown, Ui.on(shown), x -> { p.edit().putInt(wk(key), value).apply(); a.render(); });
            GradientDrawable g = ui.round(shown, 22);
            g.setStroke(ui.dp(now == value ? 4 : 1), now == value ? d.text : 0x66808080);
            b.setBackground(g);
            b.setPadding(0, 0, 0, 0);
            b.setContentDescription(name + " " + names[i] + (now == value ? ", 선택됨" : ""));
            r.addView(b, ui.cell(44, 1, i == 0 ? 0 : 6));
        }
        v.addView(r, ui.line(-1, 6));
        boolean own = now != 0;
        for (int c : all) own &= c != now;
        button(v, "색 직접 정하기" + (own ? String.format(": #%06X", now & 0xFFFFFF) : ""), () -> chooseColor(name, now == 0 ? standard : now, c -> p.edit().putInt(wk(key), c).apply()));
    }
    private interface Chosen { void color(int c); }
    private void chooseColor(String name, int start, Chosen done) {
        int[] rgb = {start >> 16 & 255, start >> 8 & 255, start & 255};
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        View sample = new View(a);
        sample.setBackgroundColor(start);
        box.addView(sample, ui.line(56, 0));
        String[] n = {"빨강", "초록", "파랑"};
        for (int i = 0; i < 3; i++) {
            int k = i;
            TextView t = new TextView(a);
            t.setText(n[i]);
            box.addView(t, ui.line(-1, 10));
            SeekBar s = new SeekBar(a);
            s.setMax(255); s.setProgress(rgb[i]); s.setContentDescription(n[i]);
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar b, int x, boolean user) { rgb[k] = x; sample.setBackgroundColor(android.graphics.Color.rgb(rgb[0], rgb[1], rgb[2])); }
                @Override public void onStartTrackingTouch(SeekBar b) { }
                @Override public void onStopTrackingTouch(SeekBar b) { }
            });
            box.addView(s, ui.line(40, 0));
        }
        new AlertDialog.Builder(a).setTitle(name + " 색").setView(box).setPositiveButton("저장", (x, y) -> {
            done.color(android.graphics.Color.rgb(rgb[0], rgb[1], rgb[2]));
            a.render();
        }).setNegativeButton("취소", null).show();
    }
    private void stepper(LinearLayout v, String name, String key, String less, String more) {
        LinearLayout r = ui.row();
        TextView value = ui.text(name + " " + p.getInt(key, 0), 16, d.text, false);
        r.addView(value, ui.cell(-1, 1, 0));
        String[] s = {less, more};
        for (int i = 0; i < 2; i++) {
            int sign = i == 0 ? -1 : 1;
            Button b = ui.button(s[i], 16, d.card, d.text, x -> step(value, name, key, sign));
            b.setOnLongClickListener(x -> { step(value, name, key, sign * 10); return true; });
            r.addView(b, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(48)));
            if (i == 0) r.addView(new View(a), new LinearLayout.LayoutParams(ui.dp(8), 1));
        }
        v.addView(r, ui.line(-1, 8));
    }
    private void step(TextView value, String name, String key, int by) {
        int n = Math.max(-2000, Math.min(2000, p.getInt(key, 0) + by));
        p.edit().putInt(key, n).apply();
        value.setText(name + " " + n);
    }
    private Switch plain(String name, boolean on) {
        Switch s = new Switch(a);
        s.setText(name); s.setTextSize(16); s.setTextColor(d.text);
        s.setChecked(on);
        int[][] states = {{android.R.attr.state_checked}, {}};
        ColorStateList c = new ColorStateList(states, new int[]{d.accent, 0xFF9AA0A8});
        s.getThumbDrawable().mutate().setTintList(c);
        s.getTrackDrawable().mutate().setTintList(c);
        return s;
    }
    private void toggle(LinearLayout v, String name, String key) { toggle(v, name, key, null); }
    private void toggle(LinearLayout v, String name, String key, Runnable whenOn) { toggle(v, name, key, whenOn, null); }
    private void toggle(LinearLayout v, String name, String key, Runnable whenOn, Runnable always) {
        Switch s = plain(name, p.getBoolean(rk(key), Store.initial(key)));
        s.setOnCheckedChangeListener((x, on) -> {
            p.edit().putBoolean(wk(key), on).apply();
            if (key.startsWith("split") || key.startsWith("st")) a.render();
            if (on && whenOn != null) whenOn.run();
            if (always != null) always.run();
        });
        v.addView(s, ui.line(52, 2));
    }
}
