package kr.foldring.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** 앱 첫 화면의 큰 링. 눈금 디자인에서는 손으로 돌려 시간을 맞추는 다이얼이 된다. */
final class HeroView extends View {
    float battery = 1;
    boolean timerTab;
    int minutes = 20;
    private final Design d;
    private final RingPainter ring = new RingPainter();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    HeroView(Context c, Design d) { super(c); this.d = d; }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override protected void onDraw(Canvas c) {
        TimerState t = Store.timer(getContext());
        long now = TimerControl.now();
        float cx = getWidth() / 2f, cy = getHeight() / 2f, size = Math.min(cx, cy);
        float frac = t.active() ? t.fraction(now) : t.status == TimerState.ENDED ? 0 : -1;
        int bc = Store.batteryColor(getContext()), tc = Store.timerColor(getContext());
        String percent = Math.round(battery * 100) + "%";
        if (d == Design.DOUBLE) {
            float w = size * 0.19f;
            ring.arc(c, cx, cy, size - w / 2 - dp(2), w, Math.max(0, frac), tc);
            ring.arc(c, cx, cy, size - w * 1.5f - dp(8), w, battery, bc);
        } else if (d == Design.TICKS) {
            float w = size * 0.2f, r = size - w / 2 - dp(6);
            boolean idle = t.status == TimerState.IDLE;
            ring.ticks(c, cx, cy, r, w, idle ? minutes / 60f : frac, d.text, 0xFFC9C9C4, 60);
            if (idle) {
                double a = 2 * Math.PI * minutes / 60 - Math.PI / 2;
                float kx = cx + r * (float) Math.cos(a), ky = cy + r * (float) Math.sin(a);
                paint.setStyle(Paint.Style.FILL); paint.setColor(d.accent); c.drawCircle(kx, ky, w * 0.6f, paint);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(3)); paint.setColor(d.text); c.drawCircle(kx, ky, w * 0.6f, paint);
                write(c, String.valueOf(minutes), "분", cx, cy, size * 0.62f, size * 1.1f);
            } else write(c, clock(t, now), state(t), cx, cy, size * 0.5f, size * 1.25f);
        } else {
            float w = size * 0.16f;
            ring.arc(c, cx, cy, size - w / 2 - dp(2), w, timerTab ? Math.max(0, frac) : battery, timerTab ? tc : bc);
            if (timerTab) write(c, t.status == TimerState.IDLE ? "대기" : clock(t, now), state(t), cx, cy, size * 0.48f, size * 1.4f);
            else write(c, percent, "배터리", cx, cy, size * 0.52f, size * 1.4f);
        }
    }
    static String clock(TimerState t, long now) { return TimerState.format(t.left(now)); }
    static String state(TimerState t) {
        switch (t.status) {
            case TimerState.RUNNING: return t.label;
            case TimerState.PAUSED: return "일시정지";
            case TimerState.ENDED: return "시간 끝";
            default: return "시간을 골라 시작";
        }
    }
    private void write(Canvas c, String big, String small, float cx, float cy, float size, float max) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(d.text);
        paint.setTextSize(size);
        float w = paint.measureText(big);
        if (w > max) paint.setTextSize(size * max / w);
        c.drawText(big, cx, cy + paint.getTextSize() * 0.28f, paint);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setColor(d.sub);
        paint.setTextSize(dp(15));
        w = paint.measureText(small);
        if (w > max) paint.setTextSize(dp(15) * max / w);
        c.drawText(small, cx, cy + size * 0.28f + dp(24), paint);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (d != Design.TICKS || Store.timer(getContext()).status != TimerState.IDLE) return super.onTouchEvent(e);
        if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        double a = Math.atan2(e.getY() - getHeight() / 2f, e.getX() - getWidth() / 2f) + Math.PI / 2;
        if (a < 0) a += 2 * Math.PI;
        int m = (int) Math.round(a / (2 * Math.PI) * 60);
        minutes = m <= 0 ? 60 : Math.min(60, m);
        setContentDescription(minutes + "분");
        invalidate();
        return true;
    }
}
