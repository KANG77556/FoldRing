package kr.foldring.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** 위젯 바탕 그림. 가로세로가 어떻든 하늘은 비워 두고 땅을 아래에 깔아, 그 위의 글자가 늘 잘 읽히게 한다. */
final class Vista {
    static final String[] NAMES = {"노을 산", "벚꽃 교정", "밤바다", "단풍길", "네온 도시", "눈 마을", "교실", "물속"};
    static final int WATER = 7;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF o = new RectF();
    private final Path path = new Path();
    private Canvas c;
    /** 땅 위에 쓰는 글자색 */
    int groundInk;

    private void rect(int color, float x, float y, float w, float h) { p.setStyle(Paint.Style.FILL); p.setColor(color); o.set(x, y, x + w, y + h); c.drawRect(o, p); }
    private void dot(int color, float x, float y, float r) { p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawCircle(x, y, r, p); }
    private void poly(int color, float... q) {
        path.reset(); path.moveTo(q[0], q[1]);
        for (int i = 2; i < q.length; i += 2) path.lineTo(q[i], q[i + 1]);
        path.close(); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(path, p);
    }
    /** 산과 언덕. y는 밑변, 봉우리마다 높이가 다르다. */
    private void ridge(int color, float y, float high, float step, float shift, float w) {
        path.reset(); path.moveTo(-step, y);
        int i = 0;
        for (float x = -step + shift; x < w + step; x += step, i++) { path.lineTo(x, y - high * (0.35f + 0.2f * (i % 3))); path.lineTo(x + step / 2, y - high * (0.8f + 0.2f * (i * 2 % 3) / 2f)); }
        path.lineTo(w + step, y); path.close(); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(path, p);
    }
    private void waves(int color, float y, float high, float step, float w, float bottom) {
        path.reset(); path.moveTo(0, bottom); path.lineTo(0, y);
        int i = 0;
        for (float x = 0; x < w; x += step, i++) { float k = i % 2 == 0 ? -high : high; path.cubicTo(x + step / 3, y + k, x + step * 2 / 3, y + k, x + step, y); }
        path.lineTo(w + step, bottom); path.close(); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(path, p);
    }
    private boolean calm;
    private void specks(int color, int n, float w, float bottom, int seed, float r) {
        if (calm) return;
        long s = seed;
        for (int i = 0; i < n; i++) { s = s * 16807 % 2147483647; float x = s % 1000 / 1000f * w; s = s * 16807 % 2147483647; dot(color, x, s % 1000 / 1000f * bottom, i % 4 == 0 ? r * 1.5f : r); }
    }
    private void tree(int leaf, int light, int trunk, float x, float y, float u) {
        rect(trunk, x - 2.5f * u, y - 18 * u, 5 * u, 18 * u);
        dot(leaf, x - 9 * u, y - 22 * u, 11 * u); dot(leaf, x + 9 * u, y - 22 * u, 11 * u); dot(leaf, x, y - 32 * u, 12 * u); dot(light, x - 3 * u, y - 33 * u, 5 * u); dot(light, x + 9 * u, y - 22 * u, 4 * u);
    }
    private void pine(float x, float y, float u) { poly(0xFF0B7A5B, x, y - 36 * u, x + 13 * u, y, x - 13 * u, y); poly(0xFFFFFFFF, x, y - 36 * u, x + 5 * u, y - 22 * u, x - 5 * u, y - 22 * u); }

    /** low: 표와 달력처럼 칸이 많은 위젯. 그림을 바닥 띠 안에만 작게 그린다. */
    static float ground(float h, boolean low) { return low ? Math.max(12, Math.min(34, h * 0.13f)) : Math.max(12, Math.min(40, h * 0.2f)); }
    static float unit(float w, float h) { return Math.max(0.45f, Math.min(1.25f, Math.min(h / 188, w / 250))); }

    void draw(Canvas canvas, int scene, float w, float h, boolean low, boolean left) {
        c = canvas; calm = low;
        float g = ground(h, low), y = h - g, u = low ? g / 44 : unit(w, h);
        float b = low ? h - 3 : y, in = low ? 16 : 0;
        groundInk = scene >= 5 ? 0xFF0E1420 : 0xFFFFFFFF;
        switch (Math.max(0, Math.min(NAMES.length - 1, scene))) {
            case 0:
                rect(0xFF0D2A8A, 0, 0, w, h); rect(0xFF1530A6, 0, h * 0.3f, w, h); rect(0xFF1B3FBF, 0, h * 0.55f, w, h);
                specks(0xFFFFFFFF, Math.round(w / 40), w, h * 0.2f, 11, 1.1f);
                rect(0xFFFF7A3D, 0, y - 14 * u, w, h);
                ridge(0xFF6A2BC9, h, g + 20 * u, 120 * u, 0, w); ridge(0xFF35127F, h, g + 6 * u, 150 * u, 40 * u, w); rect(0xFF35127F, 0, y + 3, w, g);
                break;
            case 1:
                rect(0xFF0B6BBF, 0, 0, w, h); rect(0xFF0B7A3F, 0, y, w, g);
                if (left) tree(0xFFFF5C9E, 0xFFFFC2DB, 0xFF6B3418, in + 24 * u, b + 2, u); tree(0xFFFF7DB0, 0xFFFFD6E6, 0xFF6B3418, w - in - 26 * u, b + 3, u * 1.1f); tree(0xFFFF5C9E, 0xFFFFC2DB, 0xFF6B3418, w - in - 62 * u, b + 1, u * 0.75f);
                specks(0xFFFFB3D1, Math.round(w / 34), w, h * 0.22f, 5, 1.6f);
                break;
            case 2:
                rect(0xFF10157A, 0, 0, w, h); specks(0xFFFFFFFF, Math.round(w / 34), w, h * 0.22f, 23, 1.1f);
                dot(0xFFFFD21A, w - 30 * u, 26 * u, 13 * u); dot(0xFF10157A, w - 24 * u, 22 * u, 12 * u);
                waves(0xFF1B62D8, y - 4 * u, 5 * u, 44 * u, w, h); waves(0xFF0A3FA8, y + 5, 4 * u, 56 * u, w, h);
                poly(0xFFFFFFFF, w * 0.8f, b - 34 * u, w * 0.8f + 17 * u, b - 10 * u, w * 0.8f, b - 10 * u); poly(0xFFFF4B2B, w * 0.8f - 14 * u, b - 7 * u, w * 0.8f + 22 * u, b - 7 * u, w * 0.8f + 15 * u, b + 4 * u, w * 0.8f - 8 * u, b + 4 * u);
                break;
            case 3:
                rect(0xFF0B5568, 0, 0, w, h); ridge(0xFF0B6B7F, y + 1, 26 * u, 110 * u, 20, w); rect(0xFFB83A0A, 0, y, w, g);
                if (left) tree(0xFFFF7A00, 0xFFFFC21A, 0xFF4A2410, in + 24 * u, b + 2, u); tree(0xFFE8280C, 0xFFFF7A3D, 0xFF4A2410, w - in - 26 * u, b + 3, u * 1.1f); tree(0xFFFFB81A, 0xFFFFE07A, 0xFF4A2410, w - in - 62 * u, b + 1, u * 0.75f);
                specks(0xFFFFB81A, Math.round(w / 44), w, h * 0.22f, 9, 1.8f);
                break;
            case 4:
                rect(0xFF1B0638, 0, 0, w, h); specks(0xFFFFFFFF, Math.round(w / 44), w, h * 0.22f, 31, 1);
                for (int i = 0; i * 30 * u < w; i++) {
                    if (low) break;
                    float bw = 26 * u, bh = (8 + 4 * (i * 7 % 5)) * u, x = i * 30 * u;
                    rect(i % 2 == 0 ? 0xFF46189E : 0xFF35127F, x, y - bh, bw, bh + 2);
                    if (bh > 11 * u) rect(i % 3 == 0 ? 0xFFFFD21A : 0xFF19C8E8, x + (5 + 9 * (i % 2)) * u, y - 9 * u, 5 * u, 4 * u);
                }
                rect(0xFF05070C, 0, y, w, g); rect(0xFFFF2BD6, 0, y, w, Math.max(2, 3 * u));
                break;
            case 5:
                rect(0xFF2563DB, 0, 0, w, h); specks(0xFFFFFFFF, Math.round(w / 30), w, h * 0.22f, 17, 1.4f);
                ridge(0xFFBFD8FF, h, g + 14 * u, 130 * u, 30, w); rect(0xFFFFFFFF, 0, y, w, g);
                if (left) pine(in + 20 * u, b + 5 * u, u); pine(w - in - 22 * u, b + 5 * u, u * 1.05f); pine(w - in - 44 * u, b + 4 * u, u * 0.75f);
                if (left) { rect(0xFFE8400C, in + 46 * u, b - 14 * u, 28 * u, 18 * u); poly(low ? 0xFF8A1F00 : 0xFFFFFFFF, in + 40 * u, b - 13 * u, in + 60 * u, b - 27 * u, in + 80 * u, b - 13 * u); rect(0xFFFFD21A, in + 56 * u, b - 8 * u, 8 * u, 7 * u); }
                break;
            case 6:
                rect(0xFF0B7055, 0, 0, w, h); rect(0xFFFFC21A, 0, y, w, g); rect(0xFFE09A00, 0, y, w, Math.max(2, 4 * u));
                if (low) u *= 0.62f;
                float x = w - 56 * u - in * 0.6f; int[] pen = {0xFFFF2E4D, 0xFFFF7A00, 0xFF2FB4FF, 0xFFFFFFFF}; float[] high = {27, 21, 30, 19};
                for (int i = 0; i < 4; i++) { float px = x + (4 + 9 * i) * u, py = b - (30 + high[i]) * u; rect(pen[i], px, py, 6 * u, high[i] * u + 2); poly(0xFFFFDFAE, px, py, px + 3 * u, py - 9 * u, px + 6 * u, py); }
                rect(0xFF0B4FD0, x, b - 32 * u, 40 * u, 35 * u);
                break;
            default:
                rect(0xFF0079C4, 0, 0, w, h); rect(0xFF0063A6, 0, h * 0.36f, w, h);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.4f); p.setColor(0xFFBDEBFF);
                if (!low) c.drawCircle(w * 0.12f, h * 0.26f, 5 * u, p); if (!low) c.drawCircle(w * 0.9f, h * 0.2f, 7 * u, p); if (!low) c.drawCircle(w * 0.86f, h * 0.42f, 4 * u, p);
                if (low) waves(0xFFFFD98A, y + 3, 3, 60 * u + 20, w, h);
                if (left) for (int i = 0; i < 4; i++) dot(low ? 0xFF0B9E6F : 0xFF19E3A2, in + (i % 2 == 0 ? 16 : 20) * u, b - (2 + 11 * i) * u, 7 * u);
                if (left) for (int i = 0; i < 3; i++) dot(0xFFFF5C8A, in + (i % 2 == 0 ? 33 : 36) * u, b - (1 + 8 * i) * u, 5 * u);
                float fx = w - in - 24 * u, fy = b - 18 * u;
                o.set(fx - 13 * u, fy - 7.5f * u, fx + 13 * u, fy + 7.5f * u); p.setStyle(Paint.Style.FILL); p.setColor(0xFFFF7A1F); c.drawOval(o, p);
                poly(0xFFFF7A1F, fx - 9 * u, fy, fx - 20 * u, fy - 7 * u, fx - 20 * u, fy + 7 * u); dot(0xFF0E1420, fx + 6 * u, fy - 2 * u, 1.8f * u);
                if (!low) waves(0xFFFFD98A, y + 1, 4 * u, 60 * u, w, h);
        }
    }
}
