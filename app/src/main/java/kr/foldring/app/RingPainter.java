package kr.foldring.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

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
