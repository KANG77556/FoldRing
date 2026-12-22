package kr.foldring.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** 펼친 화면 전체를 쓰는 타이머. 테두리가 남은 시간만큼 줄어든다. */
final class BigTimerView extends View {
    private final Design d;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path border = new Path(), part = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final int bottom;

    BigTimerView(Context c, Design d, int bottom) { super(c); this.d = d; this.bottom = bottom; }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float m = dp(18), r = dp(26), x = w - m, y = h - m;
        border.reset();
        border.moveTo(w / 2f, m);
        border.lineTo(x - r, m); border.arcTo(new RectF(x - 2 * r, m, x, m + 2 * r), -90, 90);
        border.lineTo(x, y - r); border.arcTo(new RectF(x - 2 * r, y - 2 * r, x, y), 0, 90);
        border.lineTo(m + r, y); border.arcTo(new RectF(m, y - 2 * r, m + 2 * r, y), 90, 90);
        border.lineTo(m, m + r); border.arcTo(new RectF(m, m, m + 2 * r, m + 2 * r), 180, 90);
        border.lineTo(w / 2f, m);
        measure.setPath(border, false);
    }
    @Override protected void onDraw(Canvas c) {
        TimerState t = Store.timer(getContext());
        long now = TimerControl.now();
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(14)); paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(d.onAccent & 0x00FFFFFF | 0x2A000000);
        c.drawPath(border, paint);
        float f = t.fraction(now);
        if (f > 0) {
            part.reset();
            measure.getSegment(0, measure.getLength() * f, part, true);
            paint.setColor(d.onAccent);
            c.drawPath(part, paint);
        }
        String s = t.status == TimerState.ENDED ? "끝!" : TimerState.format(t.left(now));
        paint.setStyle(Paint.Style.FILL); paint.setColor(d.onAccent); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD); paint.setFontFeatureSettings("tnum");
        paint.setTextSize(100);
        float room = getHeight() - bottom - dp(90);
        // 숫자 폭이 바뀔 때 크기가 흔들리지 않게 자릿수만 같은 문자열로 크기를 정한다.
        float width = paint.measureText(s.replaceAll("[0-9]", "0"));
        paint.setTextSize(Math.min(100 * (getWidth() - dp(110)) / width, room * 0.95f));
        c.drawText(s, getWidth() / 2f, dp(90) + room / 2 + paint.getTextSize() * 0.36f, paint);
    }
}
