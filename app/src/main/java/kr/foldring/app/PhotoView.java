package kr.foldring.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** 고른 사진을 끌고 벌려서 링으로 쓸 자리를 정한다. 잘라 낸 작은 그림만 앱 안에 저장한다. */
final class PhotoView extends View {
    /** 고르는 중인 사진. 저장하거나 나가면 비운다. */
    static Bitmap source;
    private static final int SIZE = 384;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix m = new Matrix();
    private final Path outside = new Path();
    private float zoom = 1, dx, dy, lastX, lastY, lastGap;
    private int fingers;

    PhotoView(Context c) { super(c); setContentDescription("사진 자리 맞추기. 끌어서 옮기고 두 손가락으로 크기를 바꿉니다."); }

    static File file(Context c) { return new File(c.getFilesDir(), "ring_photo.png"); }
    static void load(Context c) { if (file(c).exists()) Shapes.photo = BitmapFactory.decodeFile(file(c).getPath()); }
    static void open(Context c, Uri u) throws IOException {
        source = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), u), (d, i, s) -> {
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int w = i.getSize().getWidth(), h = i.getSize().getHeight();
            float k = Math.min(1, 1600f / Math.max(w, h));
            d.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
        });
    }
    private float radius() { return Math.min(getWidth(), getHeight()) * 0.46f; }
    private float base() { return 2 * radius() / Math.min(source.getWidth(), source.getHeight()); }
    /** 링 안에 빈 곳이 생기지 않는 범위로 옮김과 크기를 묶는다. */
    private void place() {
        zoom = Math.max(1, Math.min(6, zoom));
        float s = base() * zoom, x = source.getWidth() * s / 2 - radius(), y = source.getHeight() * s / 2 - radius();
        dx = Math.max(-x, Math.min(x, dx)); dy = Math.max(-y, Math.min(y, dy));
        m.setTranslate(-source.getWidth() / 2f, -source.getHeight() / 2f); m.postScale(s, s); m.postTranslate(getWidth() / 2f + dx, getHeight() / 2f + dy);
    }
    @Override protected void onDraw(Canvas c) {
        if (source == null) return;
        place();
        float x = getWidth() / 2f, y = getHeight() / 2f, r = radius();
        c.drawColor(0xFF000000);
        c.drawBitmap(source, m, p);
        outside.reset(); outside.setFillType(Path.FillType.EVEN_ODD);
        outside.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW); outside.addCircle(x, y, r, Path.Direction.CW);
        p.setStyle(Paint.Style.FILL); p.setColor(0xA6000000); c.drawPath(outside, p);
        p.setColor(0xFF05070C); c.drawCircle(x, y, r * 0.68f, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * getResources().getDisplayMetrics().density); p.setColor(0xFFFFFFFF); c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.FILL);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (source == null) return false;
        getParent().requestDisallowInterceptTouchEvent(true);
        int up = e.getActionMasked() == MotionEvent.ACTION_POINTER_UP ? e.getActionIndex() : -1, n = 0;
        float x = 0, y = 0;
        for (int i = 0; i < e.getPointerCount(); i++) if (i != up) { x += e.getX(i); y += e.getY(i); n++; }
        x /= n; y /= n;
        float gap = 0;
        for (int i = 0; i < e.getPointerCount(); i++) if (i != up) gap += Math.hypot(e.getX(i) - x, e.getY(i) - y) / n;
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE && n == fingers) {
            if (n > 1 && lastGap > 10 && gap > 10) { float before = zoom; zoom = Math.max(1, Math.min(6, zoom * gap / lastGap)); dx *= zoom / before; dy *= zoom / before; }
            dx += x - lastX; dy += y - lastY;
            invalidate();
        }
        fingers = n; lastX = x; lastY = y; lastGap = gap;
        return true;
    }
    boolean save() {
        if (source == null || getWidth() == 0) return false;
        place();
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        float r = radius(), k = SIZE / (2 * r);
        Matrix q = new Matrix(m); q.postTranslate(r - getWidth() / 2f, r - getHeight() / 2f); q.postScale(k, k);
        new Canvas(out).drawBitmap(source, q, p);
        try (FileOutputStream f = new FileOutputStream(file(getContext()))) { out.compress(Bitmap.CompressFormat.PNG, 100, f); }
        catch (IOException e) { return false; }
        Shapes.photo = out; source = null;
        return true;
    }
}
