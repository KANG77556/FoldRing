package kr.foldring.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 링 모양, 색, 굵기, 옆 정보를 한 번에 바꾸는 꾸밈. 추천 꾸밈과 내가 저장한 꾸밈이 있다. */
final class Kits {
    static final String SCENE = "scene", MINE = "kits", UNDO = "kitUndo";
    static final class Kit {
        final String name; final int scene; final JSONObject values;
        Kit(String name, int scene, JSONObject values) { this.name = name; this.scene = scene; this.values = values; }
    }
    private Kits() {}

    private static Kit make(String name, int scene, int shape, int color, int thick, String... side) {
        JSONObject o = new JSONObject();
        try {
            o.put(Store.SHAPE, shape).put(Store.COLOR_B, color).put(Store.THICK, thick).put(Store.MOTION, 0).put(Store.GAP, false).put(Store.OUTLINE, false).put(Store.GLOW, true);
            for (String s : side) o.put("side_" + s.split(":")[0], Integer.parseInt(s.split(":")[1]));
        } catch (JSONException e) { return new Kit(name, scene, new JSONObject()); }
        return new Kit(name, scene, o);
    }
    static List<Kit> ready() {
        List<Kit> l = new ArrayList<>();
        l.add(make("노을 산", 0, 0, 0xFF2BF08A, 4, "date:1", "battery:2"));
        l.add(make("벚꽃 교정", 1, 39, 0xFFFF2E63, 5, "weekday:1", "battery:2"));
        l.add(make("밤바다", 2, 0, 0xFFFFD21A, 4, "battery:2"));
        l.add(make("단풍길", 3, 1, 0xFFFF5A1F, 5, "date:1", "battery:2"));
        l.add(make("네온 도시", 4, 34, 0xFFFF2BD6, 4, "battery:1", "speed:2"));
        l.add(make("우주", 5, 40, 0xFF9B7BFF, 6, "battery:2"));
        l.add(make("눈 마을", 6, 9, 0xFF35B8FF, 4, "date:1", "battery:2"));
        l.add(make("미술실", 7, 42, 0xFFFF7A00, 5, "lesson:1", "battery:2"));
        l.add(make("물속", 8, 38, 0xFF19E3C2, 5, "battery:2"));
        l.add(make("모닥불", 9, 43, 0xFFFF7A1F, 6, "left:1", "battery:2"));
        l.add(make("털실 마을", 6, 41, 0xFFFF2E4D, 6, "battery:2"));
        l.add(make("크롬 도시", 4, 36, 0xFFDDE6F2, 5, "clock:1", "battery:2"));
        return l;
    }
    static List<Kit> mine(Context c) {
        List<Kit> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Store.p(c).getString(MINE, "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); l.add(new Kit(o.getString("n"), o.getInt("s"), o.getJSONObject("v"))); }
        } catch (JSONException e) { l.clear(); }
        return l;
    }
    static void saveMine(Context c, List<Kit> l) {
        JSONArray a = new JSONArray();
        try { for (Kit k : l) a.put(new JSONObject().put("n", k.name).put("s", k.scene).put("v", k.values)); } catch (JSONException e) { return; }
        Store.p(c).edit().putString(MINE, a.toString()).apply();
    }
    /** 이 화면(scope)에 지금 적용되는 겉모습 */
    static JSONObject now(SharedPreferences p, String scope) {
        JSONObject o = new JSONObject();
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (String k : p.getAll().keySet()) { String n = k.contains("@") ? k.substring(0, k.indexOf('@')) : k; if (SettingsUi.look(n)) names.add(n); }
        try { for (String n : names) { Object x = p.getAll().get(Store.find(p, n, scope)); if (x instanceof Integer || x instanceof Boolean) o.put(n, x); } }
        catch (JSONException e) { return new JSONObject(); }
        return o;
    }
    /** 꾸밈이 바꿔도 되는 설정인지. 링을 켜고 끄는 것은 꾸밈이 정하지 않는다. */
    static boolean usable(String key) { return SettingsUi.look(key) && !key.equals(Store.RING_ON); }
    static boolean side(String key) { return key.startsWith("side_"); }
    static void apply(Context c, Kit k, String scope, boolean withSide) {
        SharedPreferences p = Store.p(c);
        SharedPreferences.Editor e = p.edit();
        // 되돌리기는 적용하기 직전의 값을 있는 그대로 남겨 둔다.
        JSONObject old = new JSONObject();
        try {
            for (Map.Entry<String, ?> x : p.getAll().entrySet()) if (mineKey(x.getKey(), scope)) old.put(x.getKey(), x.getValue());
            e.putString(UNDO, new JSONObject().put("scope", scope).put("scene", p.getInt(SCENE, 0)).put("name", k.name).put("v", old).toString());
        } catch (JSONException x) { e.remove(UNDO); }
        if (withSide) for (String s : Status.KEYS) e.putInt("side_" + s + scope, 0);
        for (Iterator<String> i = k.values.keys(); i.hasNext(); ) {
            String n = i.next();
            if (!usable(n) || side(n) && !withSide) continue;
            put(e, n + scope, k.values.opt(n));
        }
        e.putInt(SCENE, k.scene).apply();
        Auto.pause(c);
    }
    private static boolean mineKey(String key, String scope) { return key.endsWith(scope) && (!scope.isEmpty() || !key.contains("@")) && SettingsUi.look(key.substring(0, key.length() - scope.length())); }
    static String undoName(Context c) {
        try { return new JSONObject(Store.p(c).getString(UNDO, "")).getString("name"); } catch (JSONException e) { return null; }
    }
    static void undo(Context c) {
        SharedPreferences p = Store.p(c);
        try {
            JSONObject u = new JSONObject(p.getString(UNDO, "")), v = u.getJSONObject("v");
            String scope = u.getString("scope");
            SharedPreferences.Editor e = p.edit();
            for (String k : p.getAll().keySet()) if (mineKey(k, scope)) e.remove(k);
            for (Iterator<String> i = v.keys(); i.hasNext(); ) { String n = i.next(); put(e, n, v.opt(n)); }
            e.putInt(SCENE, u.getInt("scene")).remove(UNDO).apply();
        } catch (JSONException e) { p.edit().remove(UNDO).apply(); }
    }
    private static void put(SharedPreferences.Editor e, String key, Object x) { if (x instanceof Boolean) e.putBoolean(key, (Boolean) x); else if (x instanceof Integer) e.putInt(key, (Integer) x); }
}
