package kr.foldring.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** 첫 화면과 꾸밈 그림의 배경 장면. 사진 없이 도형만으로 직접 그린다. 기준 크기는 475x372이고 어떤 칸이든 가득 채운다. */
final class Scenes {
    static final String[] NAMES = {"노을 산", "벚꽃 교정", "밤바다", "단풍길", "네온 도시", "우주", "눈 마을", "미술실", "물속", "모닥불"};
    private static final int[] TOP = {0xFF0D2A8A, 0xFF1E9BF0, 0xFF10157A, 0xFFFFB81A, 0xFF1B0638, 0xFF0A0626, 0xFF2D6BE8, 0xFF0B7A5B, 0xFF0077C8, 0xFF0B1238};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF o = new RectF();
    private final Path path = new Path();
    private Canvas c;

    static int clamp(int i) { return Math.max(0, Math.min(NAMES.length - 1, i)); }
    /** 상태 표시줄까지 이어지는 맨 위 색 */
    static int top(int i) { return TOP[clamp(i)]; }
    /** 위쪽이 밝아 검은 글자를 써야 하는 장면 */
    static boolean bright(int i) { return clamp(i) == 3; }

    private void rect(int color, float x, float y, float w, float h) { p.setStyle(Paint.Style.FILL); p.setColor(color); o.set(x, y, x + w, y + h); c.drawRect(o, p); }
    private void dot(int color, float x, float y, float r) { p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawCircle(x, y, r, p); }
    private void poly(int color, float... q) {
        path.reset(); path.moveTo(q[0], q[1]);
        for (int i = 2; i < q.length; i += 2) path.lineTo(q[i], q[i + 1]);
        path.close(); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(path, p);
    }
    private void line(int color, float width, float x, float y, float x2, float y2) { p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(width); p.setColor(color); c.drawLine(x, y, x2, y2, p); }
    private void wave(int color, float y, float high, float shift) {
        path.reset(); path.moveTo(-200, 900);
        path.lineTo(-200, y);
        for (float x = -200; x < 700; x += 90) path.cubicTo(x + 30, y - high * (((int) ((x + 200) / 90) % 2 == 0) ? 1 : -1) + shift, x + 60, y - high * (((int) ((x + 200) / 90) % 2 == 0) ? 1 : -1) - shift, x + 90, y);
        path.lineTo(700, 900); path.close(); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(path, p);
    }
    private void stars(int n, float bottom, int seed) {
        long s = seed;
        for (int i = 0; i < n; i++) { s = s * 16807 % 2147483647; float x = -120 + s % 700; s = s * 16807 % 2147483647; dot(0xFFFFFFFF, x, s % (long) bottom, i % 4 == 0 ? 2.2f : 1.3f); }
    }
    private void house(int wall, int roof, int window, float x, float y, float w, float h) {
        rect(wall, x, y, w, h);
        poly(roof, x - 10, y + 2, x + w / 2, y - h * 0.6f, x + w + 10, y + 2);
        rect(window, x + w * 0.18f, y + h * 0.3f, w * 0.22f, h * 0.3f); rect(window, x + w * 0.6f, y + h * 0.3f, w * 0.22f, h * 0.3f);
    }

    void draw(Canvas canvas, int scene, float w, float h) {
        c = canvas; scene = clamp(scene);
        c.save();
        float s = Math.max(w / 475, h / 372);
        c.translate((w - 475 * s) / 2, (h - 372 * s) / 2);
        c.scale(s, s);
        rect(TOP[scene], -500, -500, 1500, 1500);
        switch (scene) {
            case 0:
                stars(26, 120, 11);
                rect(0xFF1B3FBF, -500, 120, 1500, 60); rect(0xFF3F5FE6, -500, 165, 1500, 60); rect(0xFFFF7A3D, -500, 210, 1500, 700);
                dot(0xFFFFD21A, 346, 236, 42);
                poly(0xFF6A2BC9, -200, 300, -60, 220, 0, 262, 70, 206, 128, 250, 196, 200, 276, 262, 338, 232, 475, 290, 560, 230, 700, 290, 700, 900, -200, 900);
                poly(0xFF35127F, -200, 280, 0, 312, 92, 262, 170, 304, 262, 254, 360, 308, 420, 284, 560, 320, 700, 280, 700, 900, -200, 900);
                poly(0xFF160844, -200, 330, 0, 346, 120, 312, 240, 344, 360, 318, 475, 344, 700, 310, 700, 900, -200, 900);
                break;
            case 1:
                dot(0xFFFFFFFF, 98, 196, 13); dot(0xFFFFFFFF, 116, 190, 18); dot(0xFFFFFFFF, 136, 197, 12); dot(0xFFFFFFFF, 336, 184, 11); dot(0xFFFFFFFF, 352, 178, 16); dot(0xFFFFFFFF, 370, 185, 11);
                rect(0xFF17A34A, -500, 298, 1500, 700); rect(0xFFE8C27A, 214, 298, 48, 700);
                rect(0xFFFFFFFF, 140, 244, 196, 62); rect(0xFF0B4FD0, 132, 236, 212, 12); rect(0xFFFFFFFF, 206, 212, 64, 40); poly(0xFF0B4FD0, 198, 214, 238, 192, 278, 214); dot(0xFFFFD21A, 238, 226, 7);
                for (int i = 0; i < 6; i++) if (i != 2 && i != 3) rect(0xFF0B4FD0, 150 + i * 30, 260, 20, 18);
                rect(0xFF0B4FD0, 224, 268, 28, 38);
                for (int k = 0; k < 4; k++) { float x = new float[]{96, 382, 30, 446}[k]; rect(0xFF6B3A1E, x - 5, 262, 10, 50); dot(0xFFFF5C93, x - 20, 256, 24); dot(0xFFFF7DAA, x + 16, 252, 26); dot(0xFFFF9CC0, x - 2, 236, 24); }
                for (int i = 0; i < 16; i++) dot(0xFFFFC2D6, 20 + i * 97 % 440, 150 + i * 53 % 180, 3);
                break;
            case 2:
                stars(30, 190, 5);
                rect(0xFF0A6CFF, -500, 218, 1500, 700); dot(0xFFFFD21A, 356, 150, 26); dot(TOP[2], 366, 142, 22);
                for (int i = 0; i < 4; i++) rect(0xFFFFD21A, 326 + i * 7, 226 + i * 12, 60 - i * 14, 5);
                wave(0xFF0551C9, 282, 14, 0); wave(0xFF03348A, 328, 14, 0);
                poly(0xFFFFFFFF, 120, 262, 200, 262, 188, 282, 132, 282); poly(0xFFFF3B3B, 158, 256, 158, 214, 188, 256); poly(0xFFFFFFFF, 152, 256, 152, 222, 130, 256);
                break;
            case 3:
                dot(0xFFFFE9A8, 380, 90, 34);
                poly(0xFFD96A0B, -200, 268, 40, 214, 238, 262, 420, 210, 700, 268, 700, 900, -200, 900);
                rect(0xFF8F2A08, -500, 296, 1500, 700); poly(0xFFF2C98A, 226, 296, 250, 296, 330, 900, 146, 900);
                for (int k = 0; k < 6; k++) { float x = new float[]{52, 128, 344, 424, -30, 508}[k], q = new float[]{1.2f, 0.85f, 0.85f, 1.2f, 1, 1}[k]; rect(0xFF5A2408, x - 5 * q, 270, 10 * q, 46); poly(k % 2 == 0 ? 0xFFE8400C : 0xFFFF6A00, x, 190 - 20 * q, x + 40 * q, 286, x - 40 * q, 286); poly(k % 2 == 0 ? 0xFFFF6A00 : 0xFFE8400C, x, 178 - 20 * q, x + 28 * q, 240, x - 28 * q, 240); }
                break;
            case 4:
                stars(16, 120, 3);
                float[] b = {-60, 70, 20, 96, 78, 60, 142, 120, 196, 48, 250, 80, 306, 130, 366, 72, 424, 106, 480, 80};
                for (int i = 0; i < b.length; i += 2) rect(i / 2 % 2 == 0 ? 0xFF3A0D80 : 0xFF5316B0, b[i], 330 - b[i + 1], 50, 700);
                for (int i = 0; i < b.length; i += 2) for (int k = 0; k < 8; k++) if ((i * 7 + k * 5) % 3 != 0) rect(k % 3 == 0 ? 0xFFFF2BD6 : 0xFF00F0D0, b[i] + 9 + k % 2 * 20, 342 - b[i + 1] + k / 2 * 20, 9, 9);
                rect(0xFF14042B, -500, 344, 1500, 700); for (int i = 0; i < 9; i++) rect(0xFFFFD21A, -40 + i * 66, 356, 30, 4);
                break;
            case 5:
                stars(110, 420, 21);
                dot(0xFFFF7A3D, 92, 292, 40); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7); p.setColor(0xFFFFD21A); o.set(22, 278, 162, 306); c.drawOval(o, p); dot(0xFFFFA36B, 80, 278, 9);
                dot(0xFF2FB4FF, 398, 250, 20); dot(0xFF0B7FD6, 404, 256, 9); dot(0xFFB9A6FF, 330, 320, 11);
                poly(0xFFFFFFFF, 236, 262, 250, 292, 250, 322, 222, 322, 222, 292); poly(0xFFFF2E4D, 236, 262, 246, 284, 226, 284); poly(0xFFFF2E4D, 222, 304, 212, 326, 222, 322); poly(0xFFFF2E4D, 250, 304, 260, 326, 250, 322); dot(0xFF2FB4FF, 236, 298, 6); poly(0xFFFFB01A, 228, 324, 244, 324, 236, 346);
                break;
            case 6:
                poly(0xFFBFD8FF, -200, 280, 60, 226, 180, 268, 330, 214, 520, 272, 700, 240, 700, 900, -200, 900);
                rect(0xFFFFFFFF, -500, 306, 1500, 700);
                house(0xFFE8400C, 0xFFFFFFFF, 0xFFFFD21A, 116, 272, 66, 46); house(0xFF0B7A5B, 0xFFFFFFFF, 0xFFFFD21A, 204, 266, 74, 54); house(0xFFFF9A1F, 0xFFFFFFFF, 0xFFFFE9A8, 304, 274, 62, 44);
                for (int k = 0; k < 4; k++) { float x = new float[]{44, 84, 398, 440}[k]; poly(0xFF0B7A5B, x, 236, x + 22, 316, x - 22, 316); poly(0xFFFFFFFF, x, 236, x + 9, 268, x - 9, 268); }
                for (int i = 0; i < 40; i++) dot(0xFFFFFFFF, -100 + i * 137 % 680, 10 + i * 71 % 290, 2 + i % 3);
                break;
            case 7:
                rect(0xFFFFC21A, -500, 268, 1500, 700); rect(0xFFE09A00, -500, 268, 1500, 8);
                rect(0xFFFFFFFF, 120, 288, 130, 70); rect(0xFF2FB4FF, 128, 296, 114, 30); poly(0xFF17A34A, 128, 326, 170, 304, 210, 326); dot(0xFFFFD21A, 226, 306, 7); rect(0xFF8BD5FF, 128, 326, 114, 24);
                int[] pen = {0xFFFF2E4D, 0xFFFF7A00, 0xFF00A857, 0xFF0A7BFF, 0xFF7A3FE0};
                rect(0xFFFFFFFF, 316, 232, 58, 48); for (int i = 0; i < 5; i++) { rect(pen[i], 319 + i * 11, 198 + i % 2 * 8, 8, 40); poly(0xFFFFDFAE, 319 + i * 11, 198 + i % 2 * 8, 323 + i * 11, 186 + i % 2 * 8, 327 + i * 11, 198 + i % 2 * 8); } rect(0xFF0B4FD0, 316, 232, 58, 48);
                dot(0xFF8A4B1E, 372, 326, 30); for (int i = 0; i < 5; i++) dot(pen[i], 372 + 19 * (float) Math.cos(i * 1.2), 326 + 17 * (float) Math.sin(i * 1.2), 6);
                break;
            case 8:
                rect(0xFF0092DD, -500, 110, 1500, 700); rect(0xFF006BB3, -500, 220, 1500, 700);
                wave(0xFFFFD98A, 330, 8, 0);
                for (int k = 0; k < 5; k++) { float x = new float[]{52, 74, 404, 428, 150}[k]; for (int i = 0; i < 6; i++) dot(k % 2 == 0 ? 0xFF00B37A : 0xFF19E3A2, x + 6 * (float) Math.sin(i * 1.3 + k), 332 - i * 13, 8); }
                fish(0xFFFF7A1F, 128, 250, 1); fish(0xFFFFD21A, 350, 286, -1); fish(0xFFFF5C93, 300, 236, 1);
                for (int i = 0; i < 18; i++) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.6f); p.setColor(0xFFBDEBFF); c.drawCircle(20 + i * 89 % 440, 60 + i * 61 % 240, 3 + i % 4 * 2, p); }
                break;
            default:
                stars(50, 200, 8);
                poly(0xFF16235E, -200, 262, 20, 190, 120, 244, 250, 180, 400, 250, 520, 200, 700, 260, 700, 900, -200, 900);
                for (int i = 0; i < 12; i++) { float x = -30 + i * 48; if (x < 170 || x > 300) poly(0xFF0A4A3A, x, 210 + i % 3 * 10, x + 26, 312, x - 26, 312); }
                rect(0xFF08281F, -500, 306, 1500, 700);
                poly(0xFFFF9A1F, 330, 318, 366, 262, 402, 318); poly(0xFF7A2405, 354, 318, 366, 284, 378, 318);
                dot(0x33FF7A00, 210, 316, 62); line(0xFF7A4A22, 9, 184, 336, 236, 326); line(0xFF9A6230, 9, 184, 326, 236, 336);
                poly(0xFFFF3B0A, 190, 326, 194, 296, 202, 306, 210, 274, 220, 304, 228, 292, 232, 326); poly(0xFFFFD21A, 200, 326, 211, 298, 222, 326);
        }
        c.restore();
    }
    private void fish(int color, float x, float y, int way) {
        p.setStyle(Paint.Style.FILL); p.setColor(color); o.set(x - 18, y - 10, x + 18, y + 10); c.drawOval(o, p);
        poly(color, x - 14 * way, y, x - 30 * way, y - 10, x - 30 * way, y + 10); dot(0xFFFFFFFF, x + 10 * way, y - 2, 3.2f); dot(0xFF0E1420, x + 11 * way, y - 2, 1.6f);
    }
}
