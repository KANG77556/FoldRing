package kr.foldring.app;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SweepGradient;

/** 카메라 둘레, 설정 미리보기, 앱 화면이 모두 같은 링을 그리도록 하는 공용 그리기. */
final class RingPainter {
    static final int TRACK = 0x66808080;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    /** timer가 0보다 작으면 타이머가 없는 상태. inner는 구멍 반지름, w는 선 굵기. */
    void draw(Canvas c, Design d, float cx, float cy, float inner, float w, float gap,
              float battery, float timer, int batteryColor, int timerColor, int ticks) {
        float r = inner + gap + w / 2;
        if (d == Design.DOUBLE) {
            arc(c, cx, cy, r, w, battery, batteryColor);
            if (timer >= 0) arc(c, cx, cy, r + w + gap, w, timer, timerColor);
            return;
        }
        float v = timer >= 0 ? timer : battery;
        int color = timer >= 0 ? timerColor : batteryColor;
        if (d == Design.TICKS) ticks(c, cx, cy, r, w * 1.4f, v, color, TRACK, ticks); else arc(c, cx, cy, r, w, v, color);
    }
    void arc(Canvas c, float cx, float cy, float r, float w, float v, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(w);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(TRACK);
        c.drawCircle(cx, cy, r, paint);
        if (v <= 0) return;
        paint.setColor(color);
        oval.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(oval, -90, 360 * Math.min(1, v), false, paint);
    }
    /** 시작은 밝고 끝으로 갈수록 진해지는 링과 은은한 빛 */
    void glow(Canvas c, float cx, float cy, float r, float w, float v, int color) {
        arc(c, cx, cy, r, w, 0, color);
        if (v <= 0) return;
        float sweep = 360 * Math.min(1, v), cap = (float) Math.toDegrees(w / 2 / r) + 1;
        oval.set(cx - r, cy - r, cx + r, cy + r);
        paint.setStrokeWidth(w * 1.9f);
        paint.setColor(alpha(color, 0.28f));
        c.drawArc(oval, -90, sweep, false, paint);
        SweepGradient g = new SweepGradient(cx, cy, new int[]{mix(color), color, color}, new float[]{0, Math.min(1, v * 0.9f + 0.05f), 1});
        Matrix m = new Matrix();
        m.setRotate(-90 - cap, cx, cy);
        g.setLocalMatrix(m);
        paint.setColor(0xFF000000);
        paint.setShader(g);
        paint.setStrokeWidth(w);
        c.drawArc(oval, -90, sweep, false, paint);
        paint.setShader(null);
    }
    static final String[] SHAPES = Shapes.NAMES, MOTIONS = Shapes.MOTIONS;
    final Shapes more = new Shapes();
    /** 움직이는 모양에 쓰는 시각. 멈춰 있으면 0 */
    long time;
    private final android.graphics.Path path = new android.graphics.Path();

    void shape(Canvas c, int shape, float cx, float cy, float r, float w, float v, int color) {
        if (shape > 10) { more.draw(c, shape, cx, cy, r, w, v, color, time); return; }
        v = Math.max(0, Math.min(1, v));
        oval.set(cx - r, cy - r, cx + r, cy + r);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(w);
        if (shape == 1) {
            float step = 360f / 8, length = step - 13;
            paint.setStrokeCap(Paint.Cap.BUTT);
            for (int i = 0; i < 8; i++) {
                float part = Math.max(0, Math.min(1, v * 8 - i)), from = -90 + i * step + 6.5f;
                paint.setColor(TRACK); c.drawArc(oval, from, length, false, paint);
                if (part > 0) { paint.setColor(color); c.drawArc(oval, from, Math.max(0.5f, length * part), false, paint); }
            }
        } else if (shape == 2 || shape == 3) {
            int n = shape == 2 ? 12 : 24;
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n - Math.PI / 2;
                paint.setColor(i < Math.ceil(v * n - 0.001) ? color : TRACK);
                c.drawCircle(cx + r * (float) Math.cos(a), cy + r * (float) Math.sin(a), w * (shape == 2 ? 0.62f : 0.32f), paint);
            }
        } else if (shape == 4) {
            paint.setColor(TRACK); c.drawArc(oval, 135, 270, false, paint);
            if (v > 0) { paint.setColor(color); c.drawArc(oval, 135, 270 * v, false, paint); }
        } else if (shape == 10) {
            for (int pass = 0; pass < 2; pass++) {
                float to = pass == 0 ? 1 : v;
                path.reset();
                for (int i = 0; i <= 120 * to; i++) {
                    double a = 2 * Math.PI * i / 120 - Math.PI / 2, q = r + w * 0.45 * Math.sin(i / 120.0 * 2 * Math.PI * 12);
                    float x = cx + (float) (q * Math.cos(a)), y = cy + (float) (q * Math.sin(a));
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                paint.setStrokeWidth(w * 0.8f);
                paint.setColor(pass == 0 ? TRACK : color);
                c.drawPath(path, paint);
            }
        } else {
            arc(c, cx, cy, r, w, v, color);
            paint.setStyle(Paint.Style.FILL);
            double a = 2 * Math.PI * v - Math.PI / 2;
            float ex = cx + r * (float) Math.cos(a), ey = cy + r * (float) Math.sin(a), s = w * 1.25f;
            paint.setColor(color);
            if (shape == 5) {
                path.reset();
                path.moveTo(ex, ey + s);
                path.cubicTo(ex - 2 * s, ey - s * 0.3f, ex - s * 0.7f, ey - s * 1.5f, ex, ey - s * 0.4f);
                path.cubicTo(ex + s * 0.7f, ey - s * 1.5f, ex + 2 * s, ey - s * 0.3f, ex, ey + s);
                paint.setColor(0xFFFFFFFF); c.drawCircle(ex, ey, s * 1.35f, paint);
                paint.setColor(0xFFFF3B5C); c.drawPath(path, paint);
            } else if (shape == 6 || shape == 7) {
                for (int side = -1; side <= 1; side += 2) {
                    c.save();
                    c.rotate(side * (shape == 6 ? 58 : 45), cx, cy);
                    float y = cy - r - w * 0.7f, half = shape == 6 ? w * 0.8f : w * 1.1f, tall = shape == 6 ? w * 2.2f : w * 1.1f;
                    paint.setColor(color); oval.set(cx - half, y - tall, cx + half, y + w * 0.5f); c.drawOval(oval, paint);
                    paint.setColor(0xFFFFB3C7); oval.set(cx - half * 0.45f, y - tall * 0.75f, cx + half * 0.45f, y); c.drawOval(oval, paint);
                    c.restore();
                }
            } else if (shape == 8) {
                paint.setColor(0xFF34C759);
                for (int side = -1; side <= 1; side += 2) {
                    c.save();
                    c.rotate(side * 38 + (float) Math.toDegrees(a) + 90, ex, ey);
                    oval.set(ex - w * 0.6f, ey - w * 2.4f, ex + w * 0.6f, ey);
                    c.drawOval(oval, paint);
                    c.restore();
                }
            } else if (shape == 9) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(Math.max(1, w * 0.22f)); paint.setColor(0xFFFFFFFF);
                for (int i = 0; i < 6; i++) {
                    double q = 2 * Math.PI * i / 6 - Math.PI / 2;
                    float x = cx + r * (float) Math.cos(q), y = cy + r * (float) Math.sin(q);
                    for (int k = 0; k < 3; k++) {
                        float dx = w * 0.75f * (float) Math.cos(Math.PI * k / 3), dy = w * 0.75f * (float) Math.sin(Math.PI * k / 3);
                        c.drawLine(x - dx, y - dy, x + dx, y + dy, paint);
                    }
                }
            }
        }
    }
    /** 어떤 배경에서도 보이도록 링 안팎에 긋는 얇은 테두리 */
    void outline(Canvas c, float cx, float cy, float r, float w, float line) {
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(line); paint.setColor(0x99000000);
        c.drawCircle(cx, cy, r + w / 2 + line / 2, paint);
        paint.setColor(0x99FFFFFF);
        c.drawCircle(cx, cy, r + w / 2 + line * 1.5f, paint);
    }
    void motion(Canvas c, int kind, float cx, float cy, float r, float w, float v, long t) {
        if (kind >= 5) { more.motion(c, kind, cx, cy, r, w, 0xFFFFFFFF, t); return; }
        if (kind == 1) shine(c, cx, cy, r, w, v, t % 2600 / 2600f);
        else if (kind == 2) flash(c, cx, cy, r, w, 0xFFFFFFFF, 0.35f * (float) Math.pow(Math.sin(t % 3600 / 3600f * Math.PI), 2));
        else if (kind == 3) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeWidth(w * 0.7f);
            oval.set(cx - r, cy - r, cx + r, cy + r);
            float head = t % 3000 / 3000f * 360 - 90;
            for (int i = 0; i < 6; i++) { paint.setColor(alpha(0xFFFFFFFF, 0.9f - i * 0.15f)); c.drawArc(oval, head - i * 9, 5, false, paint); }
        } else if (kind == 4) {
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 4; i++) {
                long k = t + i * 450; float p = k % 1800 / 1800f;
                double a = (k / 1800 * 97 + i * 83) % 360 * Math.PI / 180;
                paint.setColor(alpha(0xFFFFFFFF, (float) Math.sin(p * Math.PI)));
                c.drawCircle(cx + r * (float) Math.cos(a), cy + r * (float) Math.sin(a), w * 0.42f, paint);
            }
        }
    }
    /** 충전 중 링을 따라 한 번 지나가는 빛 */
    void shine(Canvas c, float cx, float cy, float r, float w, float v, float p) {
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeWidth(w * 0.8f);
        paint.setColor(alpha(0xFFFFFFFF, 0.85f * (float) Math.sin(Math.PI * p)));
        oval.set(cx - r, cy - r, cx + r, cy + r);
        float length = Math.min(28, 360 * v);
        c.drawArc(oval, -90 + (360 * Math.min(1, v) - length) * p, length, false, paint);
    }
    /** 알림이 왔을 때 링 전체를 덮는 색 */
    void flash(Canvas c, float cx, float cy, float r, float w, int color, float a) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(w * 1.9f); paint.setColor(alpha(color, a * 0.35f)); c.drawCircle(cx, cy, r, paint);
        paint.setStrokeWidth(w); paint.setColor(alpha(color, a)); c.drawCircle(cx, cy, r, paint);
    }
    private static int alpha(int color, float a) { return color & 0x00FFFFFF | Math.round(255 * Math.max(0, Math.min(1, a))) << 24; }
    private static int mix(int c) {
        return Color.rgb((Color.red(c) + 255) / 2, (Color.green(c) + 255) / 2, (Color.blue(c) + 255) / 2);
    }
    /** 위쪽 틈에 배터리 숫자를 넣은 링 */
    void gap(Canvas c, float cx, float cy, float r, float w, float v, int color, String number) {
        float text = Math.max(w * 2.2f, r * 0.42f);
        paint.setStyle(Paint.Style.FILL); paint.setTextSize(text); paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        float half = (float) Math.toDegrees((paint.measureText(number) / 2 + w) / r);
        oval.set(cx - r, cy - r, cx + r, cy + r);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeWidth(w);
        paint.setColor(TRACK); c.drawArc(oval, -90 + half, 360 - 2 * half, false, paint);
        if (v > 0) { paint.setColor(color); c.drawArc(oval, -90 + half, (360 - 2 * half) * Math.min(1, v), false, paint); }
        paint.setStyle(Paint.Style.FILL); paint.setTextAlign(Paint.Align.CENTER); paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(w * 0.6f, 0, 0, 0xCC000000);
        c.drawText(number, cx, cy - r + text * 0.36f, paint);
        paint.clearShadowLayer();
    }
    void ticks(Canvas c, float cx, float cy, float r, float w, float v, int color, int track, int n) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth((float) (2 * Math.PI * r / n * 0.45));
        int lit = (int) Math.ceil(v * n - 0.001);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n - Math.PI / 2;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            paint.setColor(i < lit ? color : track);
            c.drawLine(cx + cos * (r - w / 2), cy + sin * (r - w / 2), cx + cos * (r + w / 2), cy + sin * (r + w / 2), paint);
        }
    }
}
