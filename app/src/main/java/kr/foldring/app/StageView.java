package kr.foldring.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/** 장면 위에 카메라 구멍과 지금 쓰는 링을 크게 그린다. 첫 화면의 무대와 꾸밈 고르기 그림에 쓴다. */
final class StageView extends View {
    private final PreviewView.Look look;
    private final PreviewView.Pen pen;
    private final Scenes scenes = new Scenes();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int scene;
    private final boolean moving;
    float value = 0.72f;
    String left = "", right = "";

    StageView(Context c, int scene, PreviewView.Look look, boolean moving) { super(c); this.scene = scene; this.look = look; this.moving = moving; pen = new PreviewView.Pen(look); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        scenes.draw(c, scene, w, h);
        float hole = Math.min(w * 0.12f, h * 0.155f), x = w / 2, y = h * (h > w ? 0.33f : 0.42f);
        paint.setColor(0xFF05070C); c.drawCircle(x, y, hole, paint);
        paint.setColor(0xFF101A33); c.drawCircle(x, y, hole * 0.42f, paint);
        paint.setColor(0xFF3A5BB8); c.drawCircle(x - hole * 0.13f, y - hole * 0.15f, hole * 0.12f, paint);
        pen.lens = false;
        pen.ring(c, x, y, hole / 12, Scenes.bright(scene), value, value);
        if (!left.isEmpty() || !right.isEmpty()) {
            float far = hole * 1.95f, room = w / 2 - far - 14 * d;
            paint.setTypeface(Typeface.DEFAULT_BOLD); paint.setColor(Scenes.bright(scene) ? 0xFF10151C : 0xFFFFFFFF);
            if (!Scenes.bright(scene)) paint.setShadowLayer(4 * d, 0, 0, 0x99000000);
            for (int i = 0; i < 2; i++) {
                String s = i == 0 ? left : right;
                paint.setTextSize(26 * d);
                float width = paint.measureText(s);
                if (width > room) { paint.setTextSize(Math.max(13 * d, 26 * d * room / width)); while (s.length() > 2 && paint.measureText(s) > room) s = s.substring(0, s.length() - 2) + "…"; }
                paint.setTextAlign(i == 0 ? Paint.Align.RIGHT : Paint.Align.LEFT);
                c.drawText(s, i == 0 ? x - far : x + far, y + paint.getTextSize() * 0.36f, paint);
            }
            paint.clearShadowLayer();
        }
        if (moving && look.number(Store.MOTION, 0) > 0) postInvalidateDelayed(42);
    }
}
