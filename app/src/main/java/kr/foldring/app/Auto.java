package kr.foldring.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 시간대별 자동 꾸밈. 사용자의 설정은 건드리지 않고, 링이 설정을 읽을 때만 꾸밈의 값을 겹쳐 준다.
 * 그래서 시간이 끝나거나 끄면 원래 모습이 그대로 나온다.
 */
final class Auto {
    static final String ON = "autoKitOn", RULES = "autoKits", PAUSE = "autoPause";
    static final class Rule {
        final String name; final AutoRule when; final Kits.Kit kit; final boolean side;
        Rule(String name, AutoRule when, Kits.Kit kit, boolean side) { this.name = name; this.when = when; this.kit = kit; this.side = side; }
        Rule with(AutoRule w) { return new Rule(name, w, kit, side); }
    }
    /** 지금 겹쳐 놓은 값. 없으면 null. 통째로 바꾸기만 하고 안의 값은 고치지 않는다. */
    private static volatile Map<String, Object> over;
    /** 지금 쓰는 시간. 쉬는 중에도 남아 있다. */
    static Rule now;
    static boolean paused;
    /** 다음에 바뀌는 때(1970년부터의 분). 모르면 0 */
    static long next;
    static String nextName = "";
    private static long from;
    private static String made = "";
    private Auto() {}

    static Object value(String key) { Map<String, Object> m = over; return m == null ? null : m.get(key); }
    static boolean active() { return over != null; }
    static int scene(Context c) { return active() ? now.kit.scene : Store.p(c).getInt(Kits.SCENE, 0); }

    static List<Rule> rules(Context c) {
        List<Rule> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Store.p(c).getString(RULES, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Rule(o.getString("n"), new AutoRule(o.getInt("d"), o.getInt("f"), o.getInt("t"), o.getInt("k"), o.getBoolean("on")), new Kits.Kit(o.getString("kn"), o.getInt("ks"), o.getJSONObject("kv")), o.getBoolean("side")));
            }
        } catch (JSONException e) { l.clear(); }
        return l;
    }
    static void save(Context c, List<Rule> l) {
        JSONArray a = new JSONArray();
        try {
            for (Rule r : l) a.put(new JSONObject().put("n", r.name).put("d", r.when.days).put("f", r.when.from).put("t", r.when.to).put("k", r.when.kind).put("on", r.when.on)
                    .put("kn", r.kit.name).put("ks", r.kit.scene).put("kv", r.kit.values).put("side", r.side));
        } catch (JSONException e) { return; }
        // 시간을 고치면 쉬던 것도 풀어, 고친 결과가 바로 보이게 한다.
        Store.p(c).edit().putString(RULES, a.toString()).remove(PAUSE).apply();
    }
    static Schedule lessons(Context c) {
        try { return Schedule.parse(Store.p(c).getString(Store.SCHEDULE, "")); } catch (IllegalArgumentException e) { return null; }
    }
    private static long minute() { return System.currentTimeMillis() / 60000; }

    /** 지금 시각에 맞춘다. 다음에 바뀔 때까지는 다시 계산하지 않는다. 모습이 바뀌었으면 true */
    static boolean update(Context c) {
        SharedPreferences p = Store.p(c);
        long t = minute();
        String key = !p.getBoolean(ON, false) ? "" : p.getString(RULES, "[]") + "\n" + p.getString(Store.SCHEDULE, "") + "\n" + p.getLong(PAUSE, 0) + java.util.TimeZone.getDefault().getID();
        if (key.equals(made) && t >= from && (next == 0 || t < next)) return false;
        made = key; from = t; next = 0; nextName = "";
        Map<String, Object> old = over;
        now = null; paused = false;
        if (key.isEmpty()) { over = null; return old != null; }
        List<Rule> all = rules(c);
        List<AutoRule> when = new ArrayList<>();
        for (Rule r : all) when.add(r.when);
        Calendar k = Calendar.getInstance();
        int day = (k.get(Calendar.DAY_OF_WEEK) + 5) % 7, m = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
        Schedule s = lessons(c);
        int i = AutoRule.pick(when, s, day, m), left = AutoRule.until(when, s, day, m);
        if (left > 0) {
            next = t + left;
            int at = (day * AutoRule.DAY + m + left) % AutoRule.WEEK, n = AutoRule.pick(when, s, at / AutoRule.DAY, at % AutoRule.DAY);
            nextName = n < 0 ? "평소 모습" : all.get(n).name;
        }
        if (i >= 0) now = all.get(i);
        long rest = p.getLong(PAUSE, 0);
        paused = now != null && t < rest;
        if (paused && (next == 0 || rest < next)) { next = rest; nextName = now.name; }
        Map<String, Object> fresh = now == null || paused ? null : values(now);
        over = fresh;
        boolean changed = !java.util.Objects.equals(old, fresh);
        if (changed) android.util.Log.i("FoldRing", "auto kit " + (fresh == null ? "none" : now.name + "/" + now.kit.name));
        return changed;
    }
    private static Map<String, Object> values(Rule r) {
        Map<String, Object> m = new HashMap<>();
        if (r.side) for (String s : Status.KEYS) m.put("side_" + s, 0);
        for (Iterator<String> i = r.kit.values.keys(); i.hasNext(); ) {
            String n = i.next();
            if (Kits.usable(n) && (r.side || !Kits.side(n))) m.put(n, r.kit.values.opt(n));
        }
        return m;
    }
    /** 사용자가 직접 모습을 고치면, 고친 것이 바로 보이도록 다음에 바뀔 때까지 쉰다. 쉬기 시작했으면 true */
    static boolean pause(Context c) {
        update(c);
        if (over == null) return false;
        long end = next;
        if (end == 0) {
            Calendar k = Calendar.getInstance();
            end = minute() + AutoRule.DAY - k.get(Calendar.HOUR_OF_DAY) * 60 - k.get(Calendar.MINUTE);
        }
        Store.p(c).edit().putLong(PAUSE, end).apply();
        update(c);
        return true;
    }
    static void resume(Context c) { Store.p(c).edit().remove(PAUSE).apply(); update(c); }
    /** "16:30", "내일 8:30", "월요일 0:00" */
    static String when(long minute) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        b.setTimeInMillis(minute * 60000);
        String t = AutoRule.clock(b.get(Calendar.HOUR_OF_DAY) * 60 + b.get(Calendar.MINUTE));
        if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)) return t;
        a.add(Calendar.DAY_OF_YEAR, 1);
        if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)) return "내일 " + t;
        return "월화수목금토일".charAt((b.get(Calendar.DAY_OF_WEEK) + 5) % 7) + "요일 " + t;
    }
    /** 지금 상태를 한 줄로 */
    static String summary(Context c) {
        if (!Store.p(c).getBoolean(ON, false)) return "꺼짐";
        if (paused) return "쉬는 중 (" + when(next) + "까지)";
        String after = next == 0 ? "" : now == null ? ", " + when(next) + "에 " + nextName : ", " + when(next) + "까지";
        return (now == null ? "평소 모습" : now.name + ": " + now.kit.name) + after;
    }
    static List<Rule> starter(Context c) {
        Map<String, Kits.Kit> k = new HashMap<>();
        for (Kits.Kit x : Kits.ready()) k.put(x.name, x);
        Schedule s = lessons(c);
        boolean table = s != null && !s.isEmpty();
        List<Rule> l = new ArrayList<>();
        l.add(new Rule("수업", new AutoRule(31, 8 * 60 + 30, 16 * 60 + 30, table ? AutoRule.LESSON : AutoRule.CLOCK, true), k.get("미술실"), false));
        l.add(new Rule("저녁", new AutoRule(127, 18 * 60, 23 * 60, AutoRule.CLOCK, true), k.get("노을 산"), false));
        l.add(new Rule("주말", new AutoRule(96, 0, 0, AutoRule.CLOCK, true), k.get("물속"), false));
        return l;
    }
}
