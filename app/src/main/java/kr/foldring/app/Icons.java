package kr.foldring.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** 상태 아이콘을 24칸 눈금 위에 직접 그린다. */
final class Icons {
    static final String[] STYLES = {"단색", "파스텔", "배지"};
    private static final String KEYS = "plane,quiet,mute,vibrate,save,vpn,lock,place,dark,bt,data,sound,alarm";
    private static final int[] TINTS = {0xFF6FA8FF, 0xFFB79BFF, 0xFFFF8A8A, 0xFFFFC46B, 0xFF7DDB9A, 0xFF6FD3E3, 0xFFC3C8D1, 0xFFFF9F6B, 0xFF9FA8FF, 0xFF6BB5FF, 0xFFFFD36B, 0xFF7DDB9A, 0xFFFFB06B};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF o = new RectF();
    private Canvas c;
    private void line(float... v) { path.reset(); path.moveTo(v[0], v[1]); for (int i = 2; i < v.length; i += 2) path.lineTo(v[i], v[i + 1]); c.drawPath(path, p); }
    private void solid(float... v) { p.setStyle(Paint.Style.FILL_AND_STROKE); path.reset(); path.moveTo(v[0], v[1]); for (int i = 2; i < v.length; i += 2) path.lineTo(v[i], v[i + 1]); path.close(); c.drawPath(path, p); p.setStyle(Paint.Style.STROKE); }

    void draw(Canvas canvas, String key, float x, float y, float size, int color, int style) {
        c = canvas;
        int k = java.util.Arrays.asList(KEYS.split(",")).indexOf(key), tint = TINTS[Math.max(0, k)];
        c.save();
        c.translate(x, y);
        c.scale(size / 24, size / 24);
        if (style == 2) { p.setStyle(Paint.Style.FILL); p.setColor(tint); c.drawCircle(12, 12, 12, p); c.scale(0.68f, 0.68f, 12, 12); }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.2f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(style == 2 ? 0xFF10151C : style == 1 ? tint : color);
        switch (key) {
            case "plane": solid(12, 2.5f, 13.6f, 9, 21, 13.5f, 21, 15.5f, 13.6f, 13.5f, 13.2f, 18.5f, 15.5f, 20.5f, 8.5f, 20.5f, 10.8f, 18.5f, 10.4f, 13.5f, 3, 15.5f, 3, 13.5f, 10.4f, 9); break;
            case "quiet": c.drawCircle(12, 12, 9, p); line(7.5f, 12, 16.5f, 12); break;
            case "mute": case "sound":
                solid(3.5f, 9.5f, 7, 9.5f, 12, 5, 12, 19, 7, 14.5f, 3.5f, 14.5f);
                if (key.equals("mute")) { line(15.5f, 9.5f, 20.5f, 14.5f); line(20.5f, 9.5f, 15.5f, 14.5f); } else { o.set(11, 7.5f, 18, 16.5f); c.drawArc(o, -55, 110, false, p); o.set(11, 4, 22, 20); c.drawArc(o, -50, 100, false, p); }
                break;
            case "vibrate": o.set(8, 4, 16, 20); c.drawRoundRect(o, 2, 2, p); line(4.5f, 9, 4.5f, 15); line(19.5f, 9, 19.5f, 15); break;
            case "save": path.reset(); path.moveTo(5, 19); path.cubicTo(3, 9, 10, 4, 20, 4); path.cubicTo(20, 14, 15, 20, 7, 17); c.drawPath(path, p); line(5, 19, 13, 11); break;
            case "vpn": c.drawCircle(8, 12, 4.5f, p); line(12.5f, 12, 21, 12, 21, 16); line(17, 12, 17, 15); break;
            case "lock": o.set(5, 11, 19, 20.5f); c.drawRoundRect(o, 2.5f, 2.5f, p); o.set(8, 3.5f, 16, 14); c.drawArc(o, 180, 180, false, p); break;
            case "place": path.reset(); path.moveTo(12, 21.5f); path.cubicTo(3, 12, 5, 3, 12, 3); path.cubicTo(19, 3, 21, 12, 12, 21.5f); c.drawPath(path, p); c.drawCircle(12, 9.8f, 2.2f, p); break;
            case "dark": path.reset(); path.moveTo(19.5f, 14.5f); path.cubicTo(11, 17.5f, 6.5f, 10, 10, 4); path.cubicTo(1, 7, 3, 20.5f, 12.5f, 20.5f); path.cubicTo(16, 20.5f, 18.5f, 18, 19.5f, 14.5f); c.drawPath(path, p); break;
            case "bt": line(7, 7.5f, 17, 16.5f, 12, 21, 12, 3, 17, 7.5f, 7, 16.5f); break;
            case "data": c.drawCircle(12, 12, 9, p); line(12, 8, 12, 16); line(8, 12, 16, 12); break;
            default: c.drawCircle(12, 13, 8, p); line(12, 8.5f, 12, 13, 15, 15); line(4, 5.5f, 6.5f, 3.5f); line(20, 5.5f, 17.5f, 3.5f);
        }
        c.restore();
    }
}
