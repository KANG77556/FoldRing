package kr.foldring.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

/** 설정 화면 안에서 지금 고른 모양을 크게 보여 준다. 실제 링과 같은 그리기 코드를 쓴다. */
final class PreviewView extends android.view.View {
    interface Look { int number(String key, int def); boolean on(String key); Design design(); }
    private final Look look;
    private final Pen pen;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    PreviewView(Context c, Look look) { super(c); this.look = look; pen = new Pen(look); setContentDescription("링 미리보기"); }

    @Override protected void onDraw(Canvas c) {
        float s = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        // 왼쪽은 어두운 배경, 오른쪽은 밝은 배경에서 어떻게 보이는지 함께 보여 준다.
        for (int side = 0; side < 2; side++) {
            float l = side * (w + 8 * s) / 2, r = l + (w - 8 * s) / 2;
            paint.setShader(new LinearGradient(l, 0, r, h, side == 0 ? 0xFF1B2A4A : 0xFFFFE3B8, side == 0 ? 0xFF3B1D5E : 0xFFBFE3FF, Shader.TileMode.CLAMP));
            box.set(l, 0, r, h);
            c.drawRoundRect(box, 22 * s, 22 * s, paint);
            paint.setShader(null);
            pen.ring(c, (l + r) / 2, h / 2, s * 2.3f, side == 1, 0.72f, 0.62f);
        }
        postInvalidateDelayed(look.number(Store.MOTION, 0) > 0 ? 42 : 250);
    }
    /** 고른 모양을 어떤 크기로든 그린다. 첫 화면과 꾸밈 그림도 함께 쓴다. 구멍 반지름은 12*s */
    static final class Pen {
    private final Look look;
    private final RingPainter ring = new RingPainter();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean lens = true;
    Pen(Look look) { this.look = look; }
    void ring(Canvas c, float cx, float cy, float s, boolean bright, float first, float value) {
        Design d = look.design();
        float hole = 12 * s, w = look.number(Store.THICK, 3) * s, r = hole + s + w / 2;
        int color = look.number(Store.COLOR_B, 0), timer = look.number(Store.COLOR_T, 0), shape = look.number(Store.SHAPE, 0);
        if (color == 0) color = d.battery;
        if (timer == 0) timer = d.timer;
        if (color == 1) color = bright ? 0xFF000000 : 0xFFFFFFFF;
        if (timer == 1) timer = bright ? 0xFF000000 : 0xFFFFFFFF;
        if (bright && look.on(Store.AUTO_COLOR)) { color = Calc.darken(color); timer = Calc.darken(timer); }
        paint.setColor(0xFF000000);
        if (lens) c.drawCircle(cx, cy, hole, paint);
        if (d == Design.DOUBLE) {
            ring.arc(c, cx, cy, r, w, first, color);
            r += w + s;
            color = timer;
        }
        if (look.on(Store.OUTLINE)) ring.outline(c, cx, cy, r, w, 0.8f * s);
        boolean gap = look.on(Store.GAP) && shape == 0 && d != Design.TICKS && d != Design.DOUBLE;
        ring.time = look.number(Store.MOTION, 0) > 0 ? SystemClock.uptimeMillis() : 0;
        if (gap) ring.gap(c, cx, cy, r, w, value, color, String.valueOf(Math.round(value * 100)));
        else if (shape > 0) ring.shape(c, shape, cx, cy, r, w, value, color);
        else if (d == Design.TICKS) ring.ticks(c, cx, cy, hole + s + w * 0.7f, w * 1.4f, value, color, RingPainter.TRACK, 24);
        else if (look.on(Store.GLOW)) ring.glow(c, cx, cy, r, w, value, color);
        else ring.arc(c, cx, cy, r, w, value, color);
        if (look.on(Store.DOTS)) ring.more.dots(c, cx, cy, r + w / 2, 1.6f * s, 3, bright ? 0xFF10151C : 0xFFFFFFFF, 0);
        int motion = look.number(Store.MOTION, 0);
        if (motion > 0) ring.motion(c, motion, cx, cy, r, w, value, SystemClock.uptimeMillis());
    }
    }
}
