package kr.foldring.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** 링 모양 모음. 모두 원과 선, 곡선만으로 직접 그린다. 12번 위쪽이 0%이고 시계 방향으로 찬다. */
final class Shapes {
    static final String[] NAMES = {"기본", "나눈 링", "구슬", "점선", "아래가 열린 링", "하트 끝", "토끼 귀", "곰 귀", "새싹", "눈송이", "물결",
            "네온", "비눗방울", "후광", "도넛", "긴 조각", "별", "하트", "발자국", "미소", "심장 박동", "꽃잎", "꽃과 잎", "겨울 화환", "월식",
            "불꽃 고리", "성운 고리", "흰빛 고리", "조리개", "눈동자", "만나는 두 줄", "무지개", "쌓인 눈", "가득 찬 원", "두 줄 네온", "톱니"};
    static final String[] MOTIONS = {"없음", "흐르는 빛", "숨쉬기", "혜성", "반짝임", "도는 점", "번지는 원", "두근두근", "눈 내림", "도는 조각"};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF o = new RectF();
    private final Path path = new Path();
    private Canvas c;
    private float cx, cy, r, w;

    private void stroke(float width, int color) { p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(width); p.setColor(color); }
    private void fill(int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); }
    private void arc(float radius, float from, float sweep) { o.set(cx - radius, cy - radius, cx + radius, cy + radius); c.drawArc(o, from, sweep, false, p); }
    private float x(double a, float radius) { return cx + radius * (float) Math.cos(a); }
    private float y(double a, float radius) { return cy + radius * (float) Math.sin(a); }
    static int alpha(int color, float a) { return color & 0x00FFFFFF | Math.round(255 * Math.max(0, Math.min(1, a))) << 24; }
    static int mix(int a, int b, float t) {
        return 0xFF000000 | Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t) << 16
                | Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t) << 8 | Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
    }
    private static final int[] RAINBOW = {0xFFFF5A5F, 0xFFFFB020, 0xFFFFE14D, 0xFF3DDC84, 0xFF35B8FF, 0xFFB07BFF};
    private static int rainbow(float t) {
        float k = (t - (float) Math.floor(t)) * RAINBOW.length;
        int i = (int) k % RAINBOW.length;
        return mix(RAINBOW[i], RAINBOW[(i + 1) % RAINBOW.length], k - (int) k);
    }
    private void base(float v, int color) { stroke(w, RingPainter.TRACK); c.drawCircle(cx, cy, r, p); if (v > 0) { stroke(w, color); arc(r, -90, 360 * v); } }

    /** 링을 따라 같은 그림을 늘어놓는다. 찬 만큼만 색이 들어간다. */
    private void stamps(int n, float v, int color, int kind, float size) {
        int lit = (int) Math.ceil(v * n - 0.001);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n - Math.PI / 2;
            stamp(x(a, r), y(a, r), (float) Math.toDegrees(a) + 90, i < lit ? color : RingPainter.TRACK, kind, size);
        }
    }
    private void stamp(float x, float y, float turn, int color, int kind, float s) {
        c.save();
        c.rotate(turn, x, y);
        fill(color);
        path.reset();
        if (kind == 0) heart(x, y, s);
        else if (kind == 1) {
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * i / 5 - Math.PI / 2; float q = i % 2 == 0 ? s * 1.25f : s * 0.55f;
                if (i == 0) path.moveTo(x + q * (float) Math.cos(a), y + q * (float) Math.sin(a)); else path.lineTo(x + q * (float) Math.cos(a), y + q * (float) Math.sin(a));
            }
            c.drawPath(path, p);
        } else if (kind == 2) {
            c.drawCircle(x, y + s * 0.35f, s * 0.6f, p);
            for (int i = -1; i <= 1; i++) c.drawCircle(x + i * s * 0.62f, y - s * (i == 0 ? 0.62f : 0.35f), s * 0.28f, p);
        } else if (kind == 3) {
            for (int i = 0; i < 5; i++) { double a = 2 * Math.PI * i / 5; c.drawCircle(x + s * 0.6f * (float) Math.cos(a), y + s * 0.6f * (float) Math.sin(a), s * 0.42f, p); }
            fill(0xFFFFE14D); c.drawCircle(x, y, s * 0.32f, p);
        } else if (kind == 4) { o.set(x - s * 1.15f, y - s * 0.45f, x + s * 1.15f, y + s * 0.45f); c.drawOval(o, p); }
        else { path.moveTo(x, y - s); path.lineTo(x + s * 0.8f, y + s * 0.7f); path.lineTo(x - s * 0.8f, y + s * 0.7f); c.drawPath(path, p); }
        c.restore();
    }
    private void heart(float x, float y, float s) {
        path.reset();
        path.moveTo(x, y + s);
        path.cubicTo(x - 2 * s, y - s * 0.3f, x - s * 0.7f, y - s * 1.5f, x, y - s * 0.4f);
        path.cubicTo(x + s * 0.7f, y - s * 1.5f, x + 2 * s, y - s * 0.3f, x, y + s);
        c.drawPath(path, p);
    }

    /** t는 움직이는 모양에 쓰는 시각(ms). 멈춰 있을 때는 0 */
    void draw(Canvas canvas, int shape, float cx, float cy, float r, float w, float value, int color, long t) {
        c = canvas; this.cx = cx; this.cy = cy; this.r = r; this.w = w;
        float v = Math.max(0, Math.min(1, value)), turn = t % 8000 / 8000f;
        double end = 2 * Math.PI * v - Math.PI / 2;
        float ex = x(end, r), ey = y(end, r);
        switch (shape) {
            case 11: case 34:
                stroke(w * 0.35f, RingPainter.TRACK); c.drawCircle(cx, cy, r, p);
                for (int i = 4; i >= 0; i--) {
                    stroke(w * (0.3f + i * 0.42f), i == 0 ? 0xFFFFFFFF : alpha(color, 0.75f - i * 0.15f));
                    if (v > 0) arc(shape == 34 ? r - w * 0.45f : r, -90, 360 * v);
                    if (shape == 34 && v > 0) arc(r + w * 0.55f, 90, 360 * v);
                }
                break;
            case 12:
                for (int i = 0; i < 48; i++) { stroke(w * 0.55f, alpha(rainbow(i / 48f + turn), i < v * 48 ? 0.85f : 0.22f)); arc(r, -90 + i * 7.5f, 5); }
                stroke(w * 0.22f, 0xCCFFFFFF); arc(r + w * 0.3f, -150, 34); arc(r + w * 0.3f, 20, 14);
                break;
            case 13:
                for (int i = 5; i >= 1; i--) { stroke(w * i * 0.5f, alpha(color, 0.13f)); c.drawCircle(cx, cy, r, p); }
                stroke(w * 0.45f, color); if (v > 0) arc(r, -90, 360 * v);
                break;
            case 14: base(v, color); stroke(w * 0.28f, alpha(0xFFFFFFFF, 0.55f)); if (v > 0) arc(r - w * 0.12f, -80, Math.max(1, 360 * v - 20)); break;
            case 15:
                for (int i = 0; i < 5; i++) {
                    float part = Math.max(0, Math.min(1, v * 5 - i)), from = -90 + i * 72 + 13;
                    stroke(w, RingPainter.TRACK); arc(r, from, 46);
                    if (part > 0) { stroke(w, color); arc(r, from, Math.max(0.5f, 46 * part)); }
                }
                break;
            case 16: stamps(10, v, color, 1, w * 0.95f); break;
            case 17: stamps(9, v, color, 0, w * 0.75f); break;
            case 18: stamps(8, v, color, 2, w * 1.15f); break;
            case 19:
                base(v, color);
                stroke(w * 0.5f, color); arc(r + w * 1.35f, 55, 70);
                fill(color); c.drawCircle(x(Math.toRadians(-150), r + w * 1.2f), y(Math.toRadians(-150), r + w * 1.2f), w * 0.42f, p); c.drawCircle(x(Math.toRadians(-30), r + w * 1.2f), y(Math.toRadians(-30), r + w * 1.2f), w * 0.42f, p);
                break;
            case 20:
                for (int pass = 0; pass < 2; pass++) {
                    path.reset();
                    int n = pass == 0 ? 180 : Math.round(180 * v);
                    for (int i = 0; i <= n; i++) {
                        int k = i % 45; float b = k == 18 ? 1.3f : k == 21 ? -1.1f : k == 24 ? 0.6f : 0;
                        double a = 2 * Math.PI * i / 180 - Math.PI / 2; float q = r + b * w;
                        if (i == 0) path.moveTo(x(a, q), y(a, q)); else path.lineTo(x(a, q), y(a, q));
                    }
                    stroke(w * 0.55f, pass == 0 ? RingPainter.TRACK : color); c.drawPath(path, p);
                }
                break;
            case 21: stamps(8, v, color, 3, w * 1.05f); break;
            case 22:
                stamps(16, v, 0xFF3DBB6B, 4, w * 0.62f);
                for (int i = 0; i < 4; i++) { double a = Math.PI / 2 * i - Math.PI / 2; stamp(x(a, r), y(a, r), 0, i < v * 4 ? color : RingPainter.TRACK, 3, w * 0.95f); }
                break;
            case 23:
                stamps(20, v, 0xFF1E9E54, 4, w * 0.75f);
                for (int i = 0; i < 6; i++) {
                    double a = 2 * Math.PI * (i + 0.5) / 6 - Math.PI / 2; boolean on = t == 0 || t / 500 % 6 != i;
                    fill(alpha(i % 2 == 0 ? 0xFFFF3B3B : 0xFFFFD21A, on ? 1 : 0.35f)); c.drawCircle(x(a, r), y(a, r), w * 0.42f, p);
                }
                break;
            case 24:
                fill(alpha(color, 0.35f)); c.drawCircle(cx, cy, r + w * 1.1f, p); fill(0xFF000000); c.drawCircle(cx + w * 0.35f * (1 - v), cy, r + w * 0.45f, p);
                stroke(w * 0.6f, color); if (v > 0) arc(r + w * 0.55f, -90, 360 * v);
                break;
            case 25: case 26: case 27:
                int[] pal = shape == 25 ? new int[]{0xFFFFF1B0, 0xFFFF8A1F, 0xFFE0301E} : shape == 26 ? new int[]{0xFFB8F1FF, 0xFF6A6BFF, 0xFFD04BFF} : new int[]{0xFFFFFFFF, 0xFFDDE6F2, 0xFF8FA3BD};
                for (int ring = 0; ring < 3; ring++) for (int i = 0; i < 40; i++) {
                    double wave = Math.sin(i * 0.9 + ring * 2 + turn * 2 * Math.PI * (ring + 1));
                    stroke(w * (0.5f - ring * 0.1f), alpha(pal[ring], (i < v * 40 ? 0.9f : 0.18f) * (0.65f + 0.35f * (float) wave)));
                    arc(r + w * (ring * 0.42f - 0.3f) + (float) wave * w * 0.12f, -90 + i * 9, 7);
                }
                break;
            case 28:
                base(1, RingPainter.TRACK);
                for (int i = 0; i < 8; i++) { double a = 2 * Math.PI * i / 8 - Math.PI / 2; stroke(w * 0.55f, i < Math.ceil(v * 8 - 0.001) ? color : RingPainter.TRACK); c.drawLine(x(a, r - w * 0.45f), y(a, r - w * 0.45f), x(a + 0.62, r + w * 0.6f), y(a + 0.62, r + w * 0.6f), p); }
                break;
            case 29:
                base(v, color); stroke(w * 0.42f, color);
                for (int s = -1; s <= 1; s += 2) { path.reset(); path.moveTo(cx - r * 1.75f, cy); path.cubicTo(cx - r * 0.8f, cy + s * r * 1.55f, cx + r * 0.8f, cy + s * r * 1.55f, cx + r * 1.75f, cy); c.drawPath(path, p); }
                break;
            case 30: stroke(w, RingPainter.TRACK); c.drawCircle(cx, cy, r, p); stroke(w, color); if (v > 0) { arc(r, 90, 180 * v); arc(r, 90, -180 * v); } break;
            case 31:
                stroke(w, RingPainter.TRACK); c.drawCircle(cx, cy, r, p);
                for (int i = 0; i < 72 * v; i++) { stroke(w, rainbow(i / 72f + turn)); arc(r, -90 + i * 5, Math.min(5.5f, 360 * v - i * 5)); }
                break;
            case 32:
                base(v, color); fill(0xFFFFFFFF);
                for (int i = -3; i <= 3; i++) { double a = -Math.PI / 2 + i * 0.27; c.drawCircle(x(a, r + w * 0.5f), y(a, r + w * 0.5f), w * (0.75f - Math.abs(i) * 0.13f), p); }
                break;
            case 33: stroke(w, color); c.drawCircle(cx, cy, r, p); fill(0xFFFFFFFF); c.drawCircle(ex, ey, w * 0.62f, p); break;
            case 35: stamps(16, v, color, 5, w * 0.72f); break;
            default: base(v, color);
        }
    }
    /** 5번부터의 움직임. 앞의 네 가지는 RingPainter가 그린다. */
    void motion(Canvas canvas, int kind, float cx, float cy, float r, float w, int color, long t) {
        c = canvas; this.cx = cx; this.cy = cy; this.r = r; this.w = w;
        if (kind == 5) for (int i = 0; i < 3; i++) { double a = t % 4000 / 4000.0 * 2 * Math.PI + i * 2 * Math.PI / 3; fill(0xFFFFFFFF); c.drawCircle(x(a, r), y(a, r), w * 0.42f, p); }
        else if (kind == 6) for (int i = 0; i < 2; i++) { float k = (t + i * 1200) % 2400 / 2400f; stroke(w * 0.4f, alpha(color, 0.6f * (1 - k))); c.drawCircle(cx, cy, r + w * (0.4f + 1.5f * k), p); }
        else if (kind == 7) { float k = t % 1400 / 1400f, b = k < 0.12f ? k / 0.12f : k < 0.24f ? 1 - (k - 0.12f) / 0.12f : k < 0.36f ? (k - 0.24f) / 0.12f * 0.7f : k < 0.5f ? 0.7f - (k - 0.36f) / 0.14f * 0.7f : 0; stroke(w * (1 + b * 0.8f), alpha(color, 0.45f * b)); c.drawCircle(cx, cy, r, p); }
        else if (kind == 8) for (int i = 0; i < 7; i++) { float k = (t + i * 613) % 3200 / 3200f; fill(alpha(0xFFFFFFFF, k < 0.85f ? 0.9f : (1 - k) * 6)); c.drawCircle(cx + (float) Math.sin(i * 2.4 + k * 4) * r * 1.05f, cy - r - w + k * (2 * r + 2 * w), w * 0.26f, p); }
        else if (kind == 9) for (int i = 0; i < 4; i++) { stroke(w * 0.5f, alpha(0xFFFFFFFF, 0.65f)); arc(r, t % 5000 / 5000f * 360 + i * 90, 22); }
    }
    /** 링 아래의 신호 점 네 개. row는 둘째 SIM 줄 */
    void dots(Canvas canvas, float cx, float cy, float outer, float size, int bars, int color, int row) {
        c = canvas; this.cx = cx; this.cy = cy;
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(90 + (1.5 - i) * Math.toDegrees(size * 2.9 / outer));
            float q = outer + size * (1.6f + row * 2.6f);
            if (i < bars && (color & 0xFF) > 0x80) { fill(0x66000000); c.drawCircle(x(a, q), y(a, q), size * 1.35f, p); }
            fill(i < bars ? color : 0x77808080); c.drawCircle(x(a, q), y(a, q), size, p);
        }
    }
}
