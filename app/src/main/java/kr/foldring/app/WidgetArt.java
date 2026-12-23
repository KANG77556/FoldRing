package kr.foldring.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.time.LocalDate;
import java.util.List;

/** 위젯 그림. 단위는 dp. 움직이는 시계와 날짜는 그리지 않고 놓을 칸만 정해 주면 홈 화면이 그 위에 직접 띄운다. */
final class WidgetArt {
    static final String[] LOOKS = {"기본", "장면", "알약", "시간표", "글자", "계기판"};
    static final int RING = 0, WIDE = 1, CLOCK = 2, MONTH = 3, WEEK = 4, LESSON = 5, TODAY = 6, TABLE = 7;
    /** 그림에 필요한 값 */
    static final class Data {
        int percent = 84, shape, vista = -1, color;
        float thick = 1;
        /** tools: 오른쪽 위에 월·주 바꾸기가 놓인다 */
        boolean plugged, low, number = true, date = true, tools;
        /** 남은 시간, 온도, 신호 */
        String until = "", heat = "", net = "";
        LocalDate day;
        int second;
        Schedule times;
        Lessons lessons;
        int weekday() { return day.getDayOfWeek().getValue() - 1; }
        boolean school() { return times != null && !times.isEmpty(); }
        Lessons.Now now() { return Lessons.now(times, lessons, weekday(), second); }
    }
    /** 바탕, 글자, 옅은 글자, 링의 빈 곳, 링, 강조 칸, 강조 글자, 칸, 일요일, 토요일 */
    private static final int[][] THEME = {null,
            {0, 0xFFFFFFFF, 0xFFFFFFFF, 0x59FFFFFF, 0xFF2BF08A, 0xFFFFD21A, 0xFF0E1420, 0x40000000, 0xFFFFFFFF, 0xFFFFFFFF},
            {0xFF05070C, 0xFFFFFFFF, 0xFFC9D1DC, 0xFF263040, 0xFF2BF08A, 0xFF2BF08A, 0xFF05070C, 0xFF171D26, 0xFFFF7B74, 0xFF7FB2FF},
            {0xFFFFFFFF, 0xFF10151C, 0xFF45505E, 0xFFD5DBE2, 0xFF0B9E5F, 0xFF0B4FD0, 0xFFFFFFFF, 0xFFEDF1F6, 0xFFD11A2A, 0xFF0B4FD0},
            {0xFFFFFFFF, 0xFF10151C, 0xFF10151C, 0xFFD5DBE2, 0xFF10151C, 0xFF10151C, 0xFFFFFFFF, 0xFFEDF1F6, 0xFFD11A2A, 0xFF0B4FD0},
            {0xFF171B22, 0xFFFFFFFF, 0xFFC3CCD8, 0xFF3A4452, 0xFF2BF08A, 0xFFFF7A1F, 0xFF0A0D12, 0xFF0A0D12, 0xFFFF7B74, 0xFF7FB2FF}};
    private static final Typeface BOLD = Typeface.DEFAULT_BOLD, BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL);
    private static final int BLUE = 0xFF2FA8FF, YELLOW = 0xFFFFD21A;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final RectF o = new RectF();
    private final RingPainter painter = new RingPainter();
    private final Vista vista = new Vista();
    private Canvas c;
    private Data d;
    private int look, bg, ink, sub, track, ring, hit, hitInk, cell, sun, sat;
    private float w, h;

    /** 시계와 날짜를 놓을 칸. 없으면 null */
    RectF time, date, dial;
    boolean black, center;
    /** 시와 분을 두 줄로 쌓는다 */
    boolean stack;
    /** 날짜를 짧게(23일 수요일) */
    boolean brief;
    int timeInk, dateInk;
    /** 월·주 바꾸기 글자색 */
    int switchInk;
    /** 월·주 바꾸기 글자의 세로 가운데 */
    float switchY;

    static int first(int kind) { return kind >= LESSON ? 1 : 0; }

    void draw(Canvas canvas, int kind, int which, float width, float height, Data data) {
        c = canvas; d = data; w = width; h = height; look = Math.max(1, Math.min(5, which));
        time = date = dial = null; black = center = stack = brief = false;
        int[] t = THEME[look];
        bg = t[0]; ink = t[1]; sub = t[2]; track = t[3]; ring = t[4]; hit = t[5]; hitInk = t[6]; cell = t[7]; sun = t[8]; sat = t[9];
        if (d.color != 0) ring = (look == 3 || look == 4) && Calc.brightness(d.color) > 0.7f ? Calc.darken(d.color) : d.color;
        boolean big = kind == MONTH || kind == TODAY || kind == TABLE || h > 230;
        float r = Math.min(Math.min(w, h) / 2, look != 2 ? 28 : big ? 44 : 94);
        Path clip = new Path();
        o.set(0, 0, w, h);
        clip.addRoundRect(o, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        if (look == 1) scene(kind); else fill(bg, 0, 0, w, h);
        if (kind <= WIDE) battery(); else if (kind == CLOCK) clock(); else if (kind <= WEEK) calendar(kind == WEEK); else if (kind == LESSON) lesson(); else if (kind == TODAY) today(0); else table();
        c.restore();
    }
    private void scene(int kind) {
        int m = d.day.getMonthValue();
        int auto = kind <= WIDE ? Vista.WATER : kind == CLOCK ? 0 : kind >= LESSON ? 6 : m < 3 || m == 12 ? 5 : m < 6 ? 1 : m < 9 ? 2 : 3;
        view = d.vista < 0 ? auto : d.vista;
        low = kind == MONTH || kind == WEEK || kind >= TODAY;
        vista.draw(c, view, w, h, low, low || kind <= WIDE);
    }
    private int view;
    private boolean low;
    private float sky() { return look == 1 ? h - Vista.ground(h, low) : h; }

    // ---------- 배터리 ----------
    private void battery() {
        boolean wide = w >= h * 1.45f;
        if (look == 4) { block(wide); return; }
        float v = d.percent / 100f, area = sky();
        String word = d.plugged && d.until.isEmpty() ? "충전 중" : d.until;
        if (!wide) {
            float size = Math.min(w, area) - (look == 1 ? 18 : look == 2 ? 14 : 28);
            boolean under = look == 3 && h >= 120 && !word.isEmpty();
            if (under) size = Math.min(w - 32, h - 50);
            float cy = under ? 16 + size / 2 : area / 2 + (look == 5 ? size * 0.05f : 0);
            String in = look == 5 ? d.plugged ? "충전 중" : "배터리" : look == 2 ? word : "";
            ring(w / 2, cy, size, v, ring, d.number ? String.valueOf(d.percent) : "", "", size > 96 ? in : "");
            if (under) text(word, 12, h - 32, w - 24, 20, sub, 1, BOLD);
            if (look == 1 && h >= 90) text(word, 14, area, w - 28, h - area, vista.groundInk, 1, BOLD);
            return;
        }
        float pad = look == 2 ? Math.min(w, h) * 0.09f : 16, size = Math.min(area - 2 * (look == 1 ? 10 : pad), w * 0.44f), x = pad + (look == 1 ? 4 : 0);
        ring(x + size / 2, area / 2 + (look == 5 ? size * 0.05f : 0), size, v, ring, d.number ? String.valueOf(d.percent) : "", "", look == 5 && size > 96 ? "배터리" : "");
        float left = x + size + 18, room = w - left - (look == 2 ? h * 0.22f : 18);
        String[] lines = {word, d.heat, d.net};
        int n = 0;
        for (String s : lines) if (!s.isEmpty()) n++;
        if (n > 1 && area < 62) n = 1; else if (n > 2 && area < 88) n = 2;
        float each = Math.min(30, (area - 12) / Math.max(1, n)), y = area / 2 - each * n / 2;
        int k = 0;
        for (String s : lines) { if (s.isEmpty() || k >= n) continue; text(s, left, y + each * k, room, each * (k == 0 ? 0.86f : 0.74f), k == 0 ? ink : sub, 0, BOLD); k++; }
    }
    /** 남은 만큼 색이 차오르는 큰 숫자 */
    private void block(boolean wide) {
        int full = d.low ? 0xFFFF4B2B : d.plugged ? BLUE : 0xFF2BD576, empty = d.low ? YELLOW : 0xFFFF4B2B;
        if (d.color != 0 && !d.low) full = d.color;
        fill(empty, 0, 0, w, h);
        if (wide) fill(full, 0, 0, w * d.percent / 100f, h); else fill(full, 0, h - h * d.percent / 100f, w, h);
        int on = 0xFF10151C;
        float label = Math.max(15, Math.min(24, h * 0.13f)), edge = h - h * d.percent / 100f, at = !wide && edge > 8 && edge < 10 + label ? edge + 1 : 10;
        if (d.number) giant(String.valueOf(d.percent), 12, at + label, (wide ? w * 0.62f : w) - 20, h - at - label, on);
        text(d.plugged ? "충전 중" : "배터리", 16, at, w * 0.6f, label, on, 0, BOLD);
        if (wide && w > 230) { float each = Math.min(28, h / 4); String[] s = {d.until, d.heat, d.net}; for (int i = 0; i < 3; i++) text(s[i], w * 0.6f, h - 12 - each * (3 - i), w * 0.4f - 18, each * 0.8f, on, 2, BOLD); }
    }
    /** 링 하나와 그 안의 글자. 디자인마다 바탕이 다르다. */
    private void ring(float cx, float cy, float size, float v, int color, String number, String above, String below) {
        float line = size * (look == 5 ? 0.085f : 0.105f) * d.thick, r = size / 2 - line / 2;
        boolean gauge = look == 5, shaped = d.shape > 0 && !gauge;
        if (shaped) { r = size / 2 * 0.74f; line = size * 0.09f * d.thick; }
        float hole = r - line / 2 - (look == 1 ? 3 : 0);
        if (look == 1) { p.setStyle(Paint.Style.FILL); p.setColor(0xFF05070C); c.drawCircle(cx, cy, hole, p); }
        if (gauge) {
            for (int i = 0; i <= 10; i++) { double a = Math.toRadians(135 + 27 * i); float q = r - line * 0.95f; stroke(i > 8 || i < 2 ? hit : 0xFF7C8796, Math.max(1.2f, size * 0.012f), cx + q * (float) Math.cos(a), cy + q * (float) Math.sin(a), cx + (q - size * 0.045f) * (float) Math.cos(a), cy + (q - size * 0.045f) * (float) Math.sin(a)); }
            arc(cx, cy, r, line, 135, 270, track); if (v > 0) arc(cx, cy, r, line, 135, 270 * Math.min(1, v), color);
            hole *= 0.86f;
        } else if (shaped) painter.shape(c, d.shape, cx, cy, r, line, v, color);
        else if (look == 1 && view == Vista.WATER) {
            int n = 26; float bead = (float) (Math.PI * r / n) * 1.04f * Math.min(1.1f, d.thick);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) { double a = 2 * Math.PI * i / n - Math.PI / 2; p.setColor(i < Math.ceil(v * n - 0.001) ? d.color != 0 ? color : 0xFF19E3C2 : 0xFF05455C); c.drawCircle(cx + r * (float) Math.cos(a), cy + r * (float) Math.sin(a), bead, p); }
        } else { arc(cx, cy, r, line, 0, 360, track); if (v > 0) arc(cx, cy, r, line, -90, 360 * Math.min(1, v), color); }
        if (number.isEmpty()) return;
        int on = look == 1 ? 0xFFFFFFFF : ink;
        boolean both = !above.isEmpty();
        float tall = hole * (below.isEmpty() && !both ? 0.98f : both ? 0.72f : 0.86f), y = cy - tall / 2 - (below.isEmpty() || both ? 0 : hole * 0.14f), wide = hole * (both || !below.isEmpty() ? 1.66f : 1.55f);
        text(number, cx - wide / 2, y, wide, tall, on, 1, BOLD);
        float small = Math.min(22, hole * 0.34f);
        if (both) text(above, cx - hole * 0.72f, y - small * 0.86f, hole * 1.44f, small, color, 1, BOLD);
        if (!below.isEmpty()) text(below, cx - hole * 0.76f, y + tall - small * 0.08f, hole * 1.52f, small, look == 1 ? 0xFFFFFFFF : sub, 1, BOLD);
    }

    // ---------- 시계 ----------
    private void clock() {
        timeInk = ink; dateInk = look == 2 ? ring : look == 3 ? sub : ink;
        if (look == 4) {
            fill(YELLOW, 0, 0, w, h);
            timeInk = dateInk = 0xFF10151C; black = true;
            float label = d.date || d.number ? Math.max(16, Math.min(26, h * 0.15f)) : 0, top = Math.min(14, h * 0.07f), room = Math.min((w - 24) * 0.44f, h - top - label);
            boolean both = d.date && d.number && w >= 230;
            if (d.date) date = new RectF(18, top, both ? w * 0.72f : w - 16, top + label);
            if (d.number && (both || !d.date)) text(d.percent + "%", w * 0.72f, top, w * 0.28f - 18, label, timeInk, 2, BOLD);
            if (h > w * 0.62f && w >= 100) { stack = true; time = new RectF(12, top + label, w - 10, h); return; }
            time = new RectF(12, h - room * 1.02f, w - 10, h + room * 0.1f);
            if (time.top > top + label + 40) time.offset(0, -(time.top - top - label) / 2);
            return;
        }
        if (look == 5) { dashboard(); return; }
        if (look == 3 && d.school() && h >= 250) {
            float head = Math.min(96, h * 0.24f), size = Math.min(78, head - 14);
            face(20, 14, w - 40 - size - 8, head - 6);
            if (w > 200) ring(w - 20 - size / 2, 14 + head / 2 - 3, size, d.percent / 100f, ring, d.number ? String.valueOf(d.percent) : "", "", "");
            today(head + 14);
            return;
        }
        float area = sky();
        if (w >= h * 1.35f) {
            float pad = look == 2 ? Math.min(h * 0.26f, w * 0.12f) : 22, size = Math.min(area - (look == 1 ? 18 : look == 2 ? h * 0.24f : 32), w * 0.33f), right = look == 2 ? h * 0.12f : 20;
            boolean has = w >= 170;
            face(pad, look == 1 ? 6 : 8, w - pad - (has ? size + right + 16 : 16), area - (look == 1 ? 8 : 16));
            if (has) ring(w - right - size / 2, area / 2, size, d.percent / 100f, ring, d.number ? String.valueOf(d.percent) : "", "", "");
            return;
        }
        float pad = look == 2 ? Math.min(26, w * 0.13f) : 18, part = Math.min(area * 0.46f, (w - 2 * pad) * 0.56f), size = Math.min(area - part - 26, w - 2 * pad);
        boolean has = size >= 44;
        float top = has ? 12 : Math.max(8, (area - part) / 2);
        face(pad, top, w - 2 * pad, part);
        if (has) ring(w / 2, top + part + (area - top - part) / 2, Math.min(size, (area - top - part) * 0.88f), d.percent / 100f, ring, d.number ? String.valueOf(d.percent) : "", "", "");
    }
    /** 시각과 날짜 칸을 세로 가운데에 붙여 놓는다. */
    private void face(float x, float y, float wide, float tall) {
        float label = d.date ? Math.max(15, Math.min(28, tall * 0.24f)) : 0, room = Math.min(tall - label, wide * 0.47f);
        float top = y + (tall - room - label) / 2;
        time = new RectF(x, top, x + wide, top + room);
        if (d.date) date = new RectF(x + 1, top + room - room * 0.05f, x + wide, top + room - room * 0.05f + label);
    }
    private void dashboard() {
        if (h < 130 && w >= h * 2.4f) {
            float size = h - 14;
            plate(7 + size / 2, h / 2, size);
            face(size + 24, 6, w - 2 * size - 46, h - 12);
            ring(w - 10 - size / 2, h / 2 + size * 0.05f, size, d.percent / 100f, ring, d.number ? String.valueOf(d.percent) : "", "", "");
            return;
        }
        boolean wide = w >= h * 1.05f, tall = h >= 250 && w >= 260;
        float foot = tall ? 78 : 0, area = h - foot, side = wide ? Math.min(area - 20, w * 0.62f) : Math.min(w - 20, area - 20), cx = wide ? 10 + side / 2 : w / 2, cy = 4 + area / 2 + (tall ? 2 : -4);
        plate(cx, cy, side);
        float r = side / 2 - 9;
        if (side >= 130) { time = new RectF(cx - r * 0.55f, cy + r * 0.24f, cx + r * 0.55f, cy + r * 0.56f); center = true; }
        if (wide) {
            float left = cx + side / 2 + 10, room = w - left - 12;
            boolean two = area >= 170 && d.school(), under = !two && !tall && d.date && room > 60 && area > 130;
            int n = two ? 2 : 1;
            float size = Math.min(room, (area - 14) / n - 4 - (under ? 24 : 0));
            if (under) cy -= 13;
            if (size >= 44) {
                ring(left + room / 2, cy - (two ? size / 2 + 3 : 0) + size * 0.04f, size, d.percent / 100f, ring, d.number ? String.valueOf(d.percent) : "", "", size > 80 ? "배터리" : "");
                if (two) lessonGauge(left + room / 2, cy + size / 2 + 7 + size * 0.04f, size);
            }
            if (under) { date = new RectF(left + 4, h - 34, w - 12, h - 12); brief = true; }
        }
        if (!tall) return;
        Lessons.Now n = d.now();
        String[] k = {d.date ? "" : "신호", d.until.isEmpty() ? "온도" : d.plugged ? "완충" : "배터리", "다음 수업"}, v = {d.net, d.until.isEmpty() ? d.heat : d.until, next()};
        float each = (w - 48 - 16) / 3;
        for (int i = 0; i < 3; i++) {
            float x = 24 + (each + 8) * i, y = h - foot + 2;
            box(cell, x, y, each, 58, 12);
            if (i == 0 && d.date) { brief = true; date = new RectF(x + 10, y + 27, x + each - 8, y + 51); text(d.day.getMonthValue() + "월", x + 10, y + 7, each - 18, 18, sub, 0, BOLD); }
            else { text(k[i], x + 10, y + 7, each - 18, 18, sub, 0, BOLD); text(v[i], x + 10, y + 27, each - 18, 24, ink, 0, BOLD); }
        }
        dateInk = 0xFFFF9A3D;
    }
    /** 문자판. 바늘은 홈 화면이 그린다. */
    private void plate(float cx, float cy, float side) {
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF0A0D12); c.drawCircle(cx, cy, side / 2, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(0xFF4A5463); p.setStrokeWidth(2.5f); c.drawCircle(cx, cy, side / 2 - 1.5f, p);
        float r = side / 2 - 9;
        for (int i = 0; i < 60; i++) {
            boolean five = i % 5 == 0;
            if (!five && side < 120) continue;
            double a = i * Math.PI / 30; float in = r - (five ? r * 0.16f : r * 0.06f), s = (float) Math.sin(a), k = (float) -Math.cos(a);
            stroke(i % 15 == 0 ? hit : five ? 0xFFFFFFFF : 0xFF7C8796, five ? Math.max(2, r * 0.042f) : 1.6f, cx + in * s, cy + in * k, cx + r * s, cy + r * k);
        }
        dial = new RectF(cx - r, cy - r, cx + r, cy + r);
    }
    private String next() {
        if (!d.school()) return "시간표 입력";
        if (Lessons.ahead(d.times, d.weekday(), d.second) == 0) for (Lessons.Row r : Lessons.rows(d.times, d.lessons, d.weekday())) if (r.index >= 0 && r.start > d.second && !r.free()) return AutoRule.clock(r.start / 60) + (r.subject.isEmpty() ? "" : " " + r.subject);
        return "없음";
    }

    // ---------- 수업 ----------
    private void lessonGauge(float cx, float cy, float size) {
        Lessons.Now n = d.now();
        ring(cx, cy, size, Math.max(0, n.left), YELLOW, n.left < 0 ? n.big : n.big.replace("분", ""), "", size > 70 ? n.left < 0 ? n.title : head(n.title) + " 끝" : "");
    }
    private static String head(String s) { return s.contains(" ") && !s.startsWith("쉬는") ? s.substring(0, s.indexOf(' ')) : s; }
    private void lesson() {
        Lessons.Now n = d.now();
        boolean wide = w >= h * 1.45f;
        if (look == 4) {
            fill(0xFF0B4FD0, 0, 0, w, h);
            float label = Math.max(15, Math.min(24, h * 0.14f));
            text(n.left < 0 ? n.title : n.title + (n.sub.equals("남음") ? " 끝까지" : ""), 16, 12, w - 28, label, 0xFFFFFFFF, 0, BOLD);
            giant(n.big.endsWith("분") ? n.big.substring(0, n.big.length() - 1) : n.big, 12, label + 13, (wide ? w * 0.62f : w) - 20, h - label - 13, 0xFFFFFFFF);
            if (wide && !n.sub.equals("남음")) text(n.sub, w * 0.45f, h - 14 - label, w * 0.55f - 16, label, 0xFFFFFFFF, 2, BOLD);
            return;
        }
        if (look == 1 || look == 3) {
            float area = look == 1 ? sky() : h - 30, x = 18, room = w - 30 - (look == 1 ? 58 * Vista.unit(w, h) - 6 : 6), top = 10, tall = area - 14;
            int accent = look == 3 ? hit : ink;
            text(n.title, x, top, w - 30, tall * 0.27f, accent, 0, BOLD);
            text(n.big, x, top + tall * 0.27f, room, tall * 0.48f, ink, 0, BOLD);
            text(n.sub, x, top + tall * 0.76f, room, tall * 0.23f, sub, 0, BOLD);
            float y = look == 1 ? area + (h - area) / 2 - 5 : h - 28;
            if (n.left >= 0) { box(look == 1 ? 0xFF0E1420 : track, x, y, w - 36, 11, 5.5f); box(look == 1 ? 0xFFFF2E4D : hit, x, y, Math.max(11, (w - 36) * n.left), 11, 5.5f); }
            return;
        }
        float size = Math.min(w, h) - (look == 2 ? 14 : 24);
        float cy = h / 2 + (look == 5 ? size * 0.05f : 0);
        if (!wide) { ring(w / 2, cy, size, Math.max(0, n.left), YELLOW, n.big, look == 5 ? "" : n.title, look == 5 ? n.left < 0 ? n.title : head(n.title) + " 끝" : n.sub); return; }
        float x = look == 2 ? 7 : 14, left = x + size + 16, room = w - left - (look == 2 ? h * 0.24f : 16);
        ring(x + size / 2, cy, size, Math.max(0, n.left), YELLOW, n.big, "", "");
        text(n.title, left, h / 2 - Math.min(34, h * 0.3f), room, Math.min(32, h * 0.28f), YELLOW, 0, BOLD);
        text(n.sub, left, h / 2 + 2, room, Math.min(28, h * 0.25f), ink, 0, BOLD);
    }
    /** 하루 표. top이 0이면 제목도 그린다. */
    private void today(float top) {
        if (top == 0 && look == 4) { fill(YELLOW, 0, 0, w, h); cell = 0x24000000; }
        if (!d.school()) { missing(); return; }
        int ahead = Lessons.ahead(d.times, d.weekday(), d.second), day = (d.weekday() + ahead) % 7;
        List<Lessons.Row> rows = Lessons.rows(d.times, d.lessons, day);
        float pad = look == 2 ? 22 : 18, bottom = look == 1 ? h - sky() + 4 : look == 2 ? 20 : 16;
        if (top == 0) {
            float head = Math.max(20, Math.min(30, h * 0.09f));
            LocalDate at = d.day.plusDays(ahead);
            text(Lessons.dayName(d.weekday(), ahead) + " 수업", pad, 14, (w < 230 ? w - pad : w * 0.5f) - pad, head, ink, 0, look == 4 ? BLACK : BOLD);
            if (w >= 230) text(at.getMonthValue() + "월 " + at.getDayOfMonth() + "일 " + "월화수목금토일".charAt(day) + "요일", w * 0.45f, 14 + head * 0.12f, w * 0.55f - pad, head * 0.76f, sub, 2, BOLD);
            top = 14 + head + 10;
        }
        Schedule.Part now = ahead == 0 ? d.times.at(d.second) : null;
        int on = -1;
        for (int i = 0; i < rows.size(); i++) if (now != null && rows.get(i).start == now.start) on = i;
        // 칸이 낮아지면 두 줄로 나누고, 그래도 좁으면 지금과 다음 수업만 보여 준다.
        float gap = 4, room = h - top - bottom;
        int n = rows.size(), cols = w >= 380 && (room - gap * (n - 1)) / (n + 0.6f) < 18 ? 2 : 1, most = Math.max(1, (int) ((room + gap - 10) / (17 + gap))) * cols, from = 0;
        if (n > most) {
            if (ahead == 0) for (int i = 0; i < n; i++) if (rows.get(i).end <= d.second) from = i + 1;
            from = Math.max(0, Math.min(from, n - most)); n = most;
        }
        int each = (n + cols - 1) / cols;
        float side = (w - 2 * pad - 8 * (cols - 1)) / cols;
        for (int k = 0; k < cols; k++) {
            int a = from + each * k, b = Math.min(from + n, a + each);
            boolean grow = on >= a && on < b && each > 1;
            float one = Math.min(40, (room - gap * (each - 1)) / (each + (on >= from && on < from + n && cols == 1 && grow ? 0.6f : 0))), y = top, left = pad + (side + 8) * k;
            for (int i = a; i < b; i++) {
                Lessons.Row r = rows.get(i);
                boolean hot = i == on, past = ahead == 0 && r.end <= d.second, quiet = r.free() || r.index < 0;
                float tall = hot && cols == 1 && grow ? one * 1.6f : one;
                if (hot) box(hit, left, y, side, tall, Math.min(10, tall / 2)); else if (!quiet) box(cell, left, y, side, tall, Math.min(10, tall / 2));
                int paint = hot ? hitInk : past || quiet ? soft() : ink;
                float s = Math.min(24, tall * (hot && grow && cols == 1 ? 0.52f : 0.78f)), ty = y + (tall - s) / 2, inside = side - 24, x0 = left + 12;
                boolean thin = side < 160;
                text(r.name, x0, ty, inside * (thin ? 0.36f : 0.2f), s, paint, 0, BOLD);
                boolean clock = side >= 270 && !(hot && cols == 2);
                if (clock) text(AutoRule.clock(r.start / 60) + "–" + AutoRule.clock(r.end / 60), x0 + inside * 0.22f, ty + s * 0.05f, inside * 0.29f, s * 0.9f, paint, 0, Typeface.DEFAULT);
                float x = x0 + inside * (clock ? 0.54f : thin ? 0.42f : 0.24f);
                text(r.subject, x, ty, x0 + inside * (hot && !thin ? 0.7f : 1) - x, s, paint, 0, BOLD);
                if (hot && !thin) text(now.minutes(d.second) + "분 남음", x0 + inside * 0.71f, ty, inside * 0.29f, s, paint, 2, BOLD);
                y += tall + gap;
            }
        }
    }
    private int soft() { return look == 1 ? 0xCCFFFFFF : look == 4 && time == null ? 0xFF4A3D00 : look == 2 || look == 5 ? 0xFF9AA5B4 : 0xFF5A6573; }
    private void missing() {
        float y = sky() / 2;
        text("수업 시간표를 입력해 주세요", 20, y - 30, w - 40, 28, ink, 1, BOLD);
        text("눌러서 시작", 20, y + 4, w - 40, 22, sub, 1, BOLD);
    }
    /** 한 주 표 */
    private void table() {
        if (look == 4) hit = 0xFF10151C;
        if (!d.school()) { missing(); return; }
        float pad = look == 2 ? 18 : 12, bottom = look == 1 ? h - sky() + 3 : pad, gap = 4, head = Math.max(16, Math.min(26, h * 0.13f)), wide = (w - 2 * pad - gap * 4) / 5;
        int today = d.weekday(), n = 0;
        for (Lessons.Row r : Lessons.rows(d.times, d.lessons, 0)) if (r.index >= 0) n++;
        Schedule.Part now = today < 5 ? d.times.at(d.second) : null;
        float top = pad + head + 4, tall = (h - top - bottom - 3 * Math.max(0, n - 1)) / Math.max(1, n);
        for (int i = 0; i < 5; i++) {
            float x = pad + (wide + gap) * i;
            boolean on = i == today;
            if (on) box(hit, x, pad - 2, wide, h - pad - bottom + 4, 9);
            text("" + "월화수목금".charAt(i), x, pad, wide, head, on ? hitInk : ink, 1, BOLD);
            for (Lessons.Row r : Lessons.rows(d.times, d.lessons, i)) {
                if (r.index < 0) continue;
                float y = top + (tall + 3) * r.index;
                boolean live = on && now != null && now.start == r.start;
                int back = live ? look == 3 || look == 4 ? YELLOW : 0xFF0E1420 : r.free() ? 0 : on ? hitInk == 0xFFFFFFFF ? 0x33FFFFFF : 0x24000000 : cell;
                if (back != 0) box(back, x + 3, y, wide - 6, tall, Math.min(6, tall / 2));
                int paint = live ? look == 3 || look == 4 ? 0xFF10151C : YELLOW : on ? hitInk : ink;
                if (tall >= 12 && (live || !r.free())) text(r.subject.isEmpty() ? String.valueOf(r.index + 1) : r.subject, x + 5, y + tall * 0.06f, wide - 10, Math.min(22, tall * 0.88f), paint, 1, BOLD);
            }
        }
    }

    // ---------- 달력 ----------
    private void calendar(boolean only) {
        LocalDate today = d.day, first = only ? today : today.withDayOfMonth(1), last = today.withDayOfMonth(today.lengthOfMonth());
        LocalDate day = first.minusDays(first.getDayOfWeek().getValue() % 7);
        int rows = only ? 1 : (int) ((last.toEpochDay() - day.toEpochDay()) / 7 + 1);
        switchInk = ink;
        float pad = look == 2 ? only ? Math.min(h * 0.24f, w * 0.08f) : 20 : look == 4 ? only ? 0 : 12 : 12, area = sky() - (look == 1 ? 0 : look == 4 ? 4 : look == 2 && only ? 0 : 8), each = (w - 2 * pad) / 7;
        boolean title = !only || d.tools || h >= 130 && look != 4 && look != 2;
        float top = look == 2 && !only ? 14 : 8;
        if (title) {
            float high = Math.max(20, Math.min(34, h * (only ? 0.2f : 0.12f)));
            text(only || w < 200 ? today.getMonthValue() + "월" : today.getYear() + "년 " + today.getMonthValue() + "월", Math.max(16, pad + 6), top, w * 0.55f, high, ink, 0, look == 4 ? BLACK : BOLD);
            if (only && !d.tools) text(today.getDayOfMonth() + "일 " + "월화수목금토일".charAt(d.weekday()) + "요일", w * 0.45f, top, w * 0.55f - Math.max(16, pad + 6), high * 0.9f, look == 5 ? 0xFFFF9A3D : sub, 2, BOLD);
            switchY = top + high / 2;
            top += high + 4;
        }
        float room = area - top, name = Math.max(13, Math.min(22, only ? room * 0.3f : room / (rows + 1) * 0.72f)), tall = Math.min((room - name) / rows, only ? 200 : 60);
        if (only) { float used = name + Math.min(tall, each * 1.05f); if (look != 4 && used < room) top += (room - used) / 2; if (look != 4) tall = Math.min(tall, each * 1.05f); }
        if (look == 5) box(cell, pad - 2, top - 4, w - 2 * pad + 4, name + tall * rows + 8, 12);
        int col = d.weekday() == 6 ? 0 : d.weekday() + 1;
        if (look == 4 && only) fill(hit, each * col, 0, each * (col + 1), h);
        for (int i = 0; i < 7; i++) text("" + "일월화수목금토".charAt(i), pad + each * i, top, each, name, look == 4 && only && i == col ? hitInk : tint(i), 1, BOLD);
        top += name;
        for (int i = 0; i < rows * 7; i++, day = day.plusDays(1)) {
            float x = pad + each * (i % 7) + each / 2, y = top + tall * (i / 7) + tall / 2, r = Math.min(each, tall) * 0.47f;
            boolean now = day.equals(today), other = day.getMonthValue() != today.getMonthValue();
            if (now && !(look == 4 && only)) {
                if (look == 5 || look == 4) box(hit, x - Math.min(each * 0.46f, r * 1.3f), y - r, Math.min(each * 0.92f, r * 2.6f), 2 * r, look == 4 ? 4 : 8);
                else { p.setStyle(Paint.Style.FILL); p.setColor(hit); c.drawCircle(x, y, r, p); }
            }
            int color = now ? hitInk : tint(i % 7);
            if (other && !now) color = color & 0xFFFFFF | 0x80000000;
            float s = Math.min(tall * (look == 4 ? 0.96f : 0.72f), each * (look == 4 && only ? 1.02f : 0.66f));
            text(String.valueOf(day.getDayOfMonth()), x - each * 0.44f, y - s / 2, each * 0.88f, s, color, 1, look == 4 ? BLACK : BOLD);
        }
    }
    private int tint(int i) { return i == 0 ? sun : i == 6 ? sat : ink; }

    // ---------- 도형과 글자 ----------
    private void fill(int color, float l, float t, float r, float b) { p.setStyle(Paint.Style.FILL); p.setColor(color); o.set(l, t, r, b); c.drawRect(o, p); }
    private void box(int color, float x, float y, float wide, float tall, float r) { p.setStyle(Paint.Style.FILL); p.setColor(color); o.set(x, y, x + wide, y + tall); c.drawRoundRect(o, r, r, p); }
    private void stroke(int color, float line, float x, float y, float x2, float y2) { p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.BUTT); p.setStrokeWidth(line); p.setColor(color); c.drawLine(x, y, x2, y2, p); }
    private void arc(float cx, float cy, float r, float line, float from, float sweep, int color) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(line); p.setColor(color); o.set(cx - r, cy - r, cx + r, cy + r); c.drawArc(o, from, sweep, false, p);
    }
    /** 칸 안에 한 줄로 맞춰 쓴다. align 0 왼쪽, 1 가운데, 2 오른쪽. 넘치면 글자를 줄이고, 그래도 넘치면 끝을 자른다. */
    private void text(String s, float x, float y, float wide, float tall, int color, int align, Typeface face) {
        if (s.isEmpty() || wide <= 0) return;
        p.setStyle(Paint.Style.FILL); p.setTypeface(face); p.setColor(color);
        p.setTextAlign(align == 0 ? Paint.Align.LEFT : align == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT);
        float size = tall * 0.84f;
        p.setTextSize(size);
        float need = p.measureText(s);
        if (need > wide) { size = Math.max(Math.min(size, 11), size * wide / need); p.setTextSize(size); }
        while (s.length() > 1 && p.measureText(s) > wide * 1.02f + 1) s = s.substring(0, s.length() - (s.endsWith("…") ? 2 : 1)) + "…";
        c.drawText(s, align == 0 ? x : align == 1 ? x + wide / 2 : x + wide, y + tall / 2 + size * 0.36f, p);
    }
    /** 칸을 꽉 채우는 아주 큰 글자. 아래에 붙인다. */
    private void giant(String s, float x, float y, float wide, float tall, int color) {
        p.setStyle(Paint.Style.FILL); p.setTypeface(BLACK); p.setColor(color); p.setTextAlign(Paint.Align.LEFT);
        float size = (tall - 10) / 0.74f;
        p.setTextSize(size);
        float need = p.measureText(s);
        if (need > wide) { size *= wide / need; p.setTextSize(size); }
        c.drawText(s, x, y + tall - 10 - Math.max(0, (tall - 10 - size * 0.74f) * 0.35f), p);
    }
}
