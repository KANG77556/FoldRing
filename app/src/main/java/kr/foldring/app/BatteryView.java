package kr.foldring.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import java.util.List;

/** 배터리 화면의 그림 두 가지: 기기별 겹친 링, 지난 24시간 그래프 */
final class BatteryView extends View {
    private final Design d;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF o = new RectF();
    private final Path path = new Path();
    int[] colors, values;
    List<BatteryLog.Point> log;
    long left = -1;

    BatteryView(Context c, Design d) { super(c); this.d = d; }

    @Override protected void onDraw(Canvas c) { if (log == null) rings(c); else graph(c); }
    private void rings(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f, w = getHeight() * 0.095f, r = getHeight() / 2f - w / 2 - 1;
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(w);
        for (int i = 0; i < values.length; i++, r -= w * 1.22f) {
            p.setColor(Shapes.alpha(colors[i], 0.22f)); c.drawCircle(x, y, r, p);
            p.setColor(colors[i]); o.set(x - r, y - r, x + r, y + r);
            if (values[i] > 0) c.drawArc(o, -90, 3.6f * values[i], false, p);
        }
    }
    private void graph(Canvas c) {
        float s = getResources().getDisplayMetrics().density, w = getWidth(), bottom = getHeight() - 24 * s, top = 8 * s;
        long now = System.currentTimeMillis() / 60000, from = now - 24 * 60;
        float ahead = left < 0 ? 0 : Math.min(8 * 60, left), unit = (w - 6 * s) / (24 * 60 + ahead);
        p.setStyle(Paint.Style.FILL); p.setTextSize(12 * s); p.setTextAlign(Paint.Align.CENTER);
        java.util.TimeZone zone = java.util.TimeZone.getDefault();
        for (long m = from; m <= now + ahead; m++) {
            long local = m + zone.getOffset(m * 60000) / 60000;
            if (local % 360 != 0) continue;
            float x = (m - from) * unit;
            p.setColor(Shapes.alpha(d.sub, 0.3f)); c.drawRect(x, top, x + s, bottom, p);
            p.setColor(d.sub); if (x > 14 * s && x < w - 18 * s) c.drawText(local % 1440 / 60 + "시", x, getHeight() - 6 * s, p);
        }
        p.setColor(Shapes.alpha(d.sub, 0.3f));
        for (int i = 0; i <= 2; i++) c.drawRect(0, top + (bottom - top) * i / 2, w, top + (bottom - top) * i / 2 + s, p);
        BatteryLog.Point a = null;
        for (BatteryLog.Point b : log) {
            if (a != null && b.minute > from) piece(c, a, b, from, unit, top, bottom, s);
            a = b;
        }
        if (a == null) return;
        BatteryLog.Point end = new BatteryLog.Point(now, a.percent, a.plugged);
        piece(c, a, end, from, unit, top, bottom, s);
        float x = (now - from) * unit, y = bottom - (bottom - top) * a.percent / 100;
        if (left > 0) {
            float to = bottom - (bottom - top) * a.percent * (1 - ahead / left) / 100;
            p.setColor(d.sub);
            for (float k = 0; k < 1; k += 9 * s / Math.max(1, ahead * unit)) c.drawCircle(x + ahead * unit * k, y + (to - y) * k, 1.6f * s, p);
        }
        p.setColor(d.text); c.drawCircle(x, y, 6 * s, p);
    }
    private void piece(Canvas c, BatteryLog.Point a, BatteryLog.Point b, long from, float unit, float top, float bottom, float s) {
        float x = Math.max(0, (a.minute - from) * unit), x2 = (b.minute - from) * unit, y = bottom - (bottom - top) * a.percent / 100, y2 = bottom - (bottom - top) * b.percent / 100;
        if (x2 <= 0) return;
        int color = a.plugged ? colors[1] : colors[0];
        path.reset(); path.moveTo(x, bottom); path.lineTo(x, y); path.lineTo(x2, y2); path.lineTo(x2, bottom); path.close();
        p.setStyle(Paint.Style.FILL); p.setColor(Shapes.alpha(color, 0.25f)); c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(3.5f * s); p.setColor(color); c.drawLine(x, y, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }
}
