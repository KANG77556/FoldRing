package kr.foldring.app;

import android.content.pm.PackageInstaller;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.Display;
import android.view.WindowManager;
import java.util.List;

/** 낮은 버전 SDK로도 빌드되도록 새 공개 API(Android 10~12)를 이름으로 호출한다. */
final class Api {
    private Api() {}

    static Hole findHole(Display display, int w, int h) {
        try {
            Object cutout = Display.class.getMethod("getCutout").invoke(display);
            if (cutout == null) return null;
            try {
                Path path = (Path) cutout.getClass().getMethod("getCutoutPath").invoke(cutout);
                if (path != null && !path.isEmpty()) {
                    RectF f = new RectF();
                    path.computeBounds(f, true);
                    Hole hole = Hole.fromBounds(f.left, f.top, f.right, f.bottom, w, h);
                    if (hole != null) return hole;
                }
            } catch (ReflectiveOperationException olderThan12) { /* 아래 영역 정보로 대신한다 */ }
            List<?> rects = (List<?>) cutout.getClass().getMethod("getBoundingRects").invoke(cutout);
            for (Object o : rects) {
                Rect r = (Rect) o;
                Hole hole = Hole.fromBounds(r.left, r.top, r.right, r.bottom, w, h);
                if (hole != null) return hole;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            android.util.Log.w("FoldRing", "cutout", e);
        }
        return null;
    }

    /** 진단용: 시스템이 알려 준 구멍 정보 그대로 */
    static String describe(Display display) {
        try {
            Object cutout = Display.class.getMethod("getCutout").invoke(display);
            return cutout == null ? "없음" : String.valueOf(cutout.getClass().getMethod("getBoundingRects").invoke(cutout));
        } catch (ReflectiveOperationException | RuntimeException e) { return "오류 " + e.getClass().getSimpleName(); }
    }

    /** 상태 표시줄이 보이는지. 알 수 없으면 true */
    static boolean statusBarVisible(android.view.WindowInsets i) {
        if (i == null) return true;
        try {
            int type = (Integer) Class.forName("android.view.WindowInsets$Type").getMethod("statusBars").invoke(null);
            return (Boolean) android.view.WindowInsets.class.getMethod("isVisible", int.class).invoke(i, type);
        } catch (ReflectiveOperationException | RuntimeException e) { return true; }
    }
    /** 창을 상태 표시줄 바로 아래에 맞춘다. */
    static void belowStatusBar(WindowManager.LayoutParams lp) {
        try {
            int type = (Integer) Class.forName("android.view.WindowInsets$Type").getMethod("statusBars").invoke(null);
            WindowManager.LayoutParams.class.getMethod("setFitInsetsTypes", int.class).invoke(lp, type);
            WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(lp, 3);
        } catch (ReflectiveOperationException e) { android.util.Log.w("FoldRing", "probe", e); }
    }
    /** 앱 창이 카메라 구멍 자리까지 쓰게 할지 */
    static void useCutout(android.view.Window w, boolean on) {
        try {
            WindowManager.LayoutParams lp = w.getAttributes();
            WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(lp, on ? 3 : 0);
            w.setAttributes(lp);
        } catch (ReflectiveOperationException e) { android.util.Log.w("FoldRing", "cutout", e); }
    }

    /** 시스템 소식을 받는다. Android 13부터는 공개 여부를 함께 적어야 한다. */
    static void register(android.content.Context c, android.content.BroadcastReceiver r, android.content.IntentFilter f) {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                android.content.Context.class.getMethod("registerReceiver", android.content.BroadcastReceiver.class, android.content.IntentFilter.class, int.class).invoke(c, r, f, 2);
                return;
            } catch (ReflectiveOperationException e) { android.util.Log.w("FoldRing", "register", e); }
        }
        c.registerReceiver(r, f);
    }
    interface Seen { void bitmap(android.graphics.Bitmap b); }
    /** 화면을 한 번 캡처해 링 둘레만 잘라 넘긴다. 나머지는 바로 버리며 저장하지 않는다. */
    static void peek(android.accessibilityservice.AccessibilityService s, Rect area, Seen seen) {
        try {
            Class<?> type = Class.forName("android.accessibilityservice.AccessibilityService$TakeScreenshotCallback");
            Object callback = java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
                if (method.getName().equals("onSuccess")) {
                    Object buffer = args[0].getClass().getMethod("getHardwareBuffer").invoke(args[0]);
                    Class<?> hb = Class.forName("android.hardware.HardwareBuffer"), cs = Class.forName("android.graphics.ColorSpace");
                    android.graphics.Bitmap all = (android.graphics.Bitmap) android.graphics.Bitmap.class.getMethod("wrapHardwareBuffer", hb, cs)
                            .invoke(null, buffer, args[0].getClass().getMethod("getColorSpace").invoke(args[0]));
                    if (all != null && area.intersect(0, 0, all.getWidth(), all.getHeight())) {
                        android.graphics.Bitmap part = android.graphics.Bitmap.createBitmap(all, area.left, area.top, area.width(), area.height());
                        android.graphics.Bitmap small = part.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
                        if (part != all) part.recycle();
                        seen.bitmap(small);
                        small.recycle();
                    }
                    if (all != null) all.recycle();
                    hb.getMethod("close").invoke(buffer);
                } else if (method.getName().equals("onFailure")) android.util.Log.i("FoldRing", "peek failed " + args[0]);
                else if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                else if (method.getName().equals("equals")) return proxy == args[0];
                else if (method.getName().equals("toString")) return "peek";
                return null;
            });
            android.accessibilityservice.AccessibilityService.class.getMethod("takeScreenshot", int.class, java.util.concurrent.Executor.class, type)
                    .invoke(s, 0, (java.util.concurrent.Executor) Runnable::run, callback);
        } catch (ReflectiveOperationException | RuntimeException e) { android.util.Log.w("FoldRing", "peek", e); }
    }
    /** 어떤 앱이든 마이크로 녹음 중인지 */
    static boolean recording(android.content.Context c) {
        try {
            Object a = c.getSystemService(android.content.Context.AUDIO_SERVICE);
            return !((List<?>) a.getClass().getMethod("getActiveRecordingConfigurations").invoke(a)).isEmpty();
        } catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }
    /** 앱이 스스로 밝힌 종류. 0 게임, 2 영상 */
    static int category(android.content.Context c, String pkg) {
        try {
            android.content.pm.ApplicationInfo i = c.getPackageManager().getApplicationInfo(pkg, 0);
            return android.content.pm.ApplicationInfo.class.getField("category").getInt(i);
        } catch (ReflectiveOperationException | android.content.pm.PackageManager.NameNotFoundException e) { return -1; }
    }
    /** 손가락으로 세 번 빠르게 내리는 것과 같은 동작. 화면 내용은 읽지 않는다. */
    static void toTop(android.accessibilityservice.AccessibilityService s, int count) {
        android.util.DisplayMetrics m = new android.util.DisplayMetrics();
        ((WindowManager) s.getSystemService(android.content.Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        Path p = new Path();
        p.moveTo(m.widthPixels * 0.5f, m.heightPixels * 0.35f);
        p.lineTo(m.widthPixels * 0.5f, m.heightPixels * 0.8f);
        try {
            android.accessibilityservice.GestureDescription g = new android.accessibilityservice.GestureDescription.Builder()
                    .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(p, 0, 70)).build();
            Class<?> back = Class.forName("android.accessibilityservice.AccessibilityService$GestureResultCallback");
            android.accessibilityservice.AccessibilityService.class.getMethod("dispatchGesture", g.getClass(), back, android.os.Handler.class).invoke(s, g, null, null);
        } catch (ReflectiveOperationException | RuntimeException e) { android.util.Log.w("FoldRing", "top", e); return; }
        if (count < 2) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> toTop(s, count + 1), 260);
    }
    /** 홈 배경 화면의 대표 색. 알 수 없으면 0 */
    /** 휴대폰이 이 배경에서 검은 글자를 쓰는지. 알 수 없으면 null */
    static Boolean wallpaperDarkText(android.content.Context c) {
        try {
            Object w = android.app.WallpaperManager.class.getMethod("getWallpaperColors", int.class).invoke(android.app.WallpaperManager.getInstance(c), 1);
            return w == null ? null : ((Integer) w.getClass().getMethod("getColorHints").invoke(w) & 1) != 0;
        } catch (ReflectiveOperationException | RuntimeException e) { return null; }
    }
    static int wallpaperColor(android.content.Context c) {
        try {
            Object w = android.app.WallpaperManager.class.getMethod("getWallpaperColors", int.class).invoke(android.app.WallpaperManager.getInstance(c), 1);
            if (w == null) return 0;
            Object color = w.getClass().getMethod("getPrimaryColor").invoke(w);
            return (Integer) color.getClass().getMethod("toArgb").invoke(color);
        } catch (ReflectiveOperationException | RuntimeException e) { return 0; }
    }
    /** Android 12 이상: 크기마다 따로 그린 위젯을 함께 보내면 홈 화면이 맞는 것을 고른다. */
    static android.widget.RemoteViews sized(java.util.Map<android.util.SizeF, android.widget.RemoteViews> all) {
        android.widget.RemoteViews first = all.values().iterator().next();
        if (all.size() < 2) return first;
        try { return android.widget.RemoteViews.class.getConstructor(java.util.Map.class).newInstance(all); }
        catch (ReflectiveOperationException | RuntimeException e) { return first; }
    }
    static boolean pinWidget(android.content.Context c, Class<?> widget) {
        try {
            Object m = c.getSystemService(android.content.Context.APPWIDGET_SERVICE);
            return (Boolean) m.getClass().getMethod("requestPinAppWidget", android.content.ComponentName.class, android.os.Bundle.class, android.app.PendingIntent.class)
                    .invoke(m, new android.content.ComponentName(c, widget), null, null);
        } catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }

    /** Android 12 이상: 자기 자신을 업데이트할 때 확인 창을 생략하도록 요청한다. */
    static void withoutUserAction(PackageInstaller.SessionParams sp) {
        try {
            PackageInstaller.SessionParams.class.getMethod("setRequireUserAction", int.class).invoke(sp, 2);
        } catch (ReflectiveOperationException olderThan12) {
            android.util.Log.i("FoldRing", "update needs confirmation");
        }
    }

    static void drawOverCutout(WindowManager.LayoutParams lp) {
        try {
            WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(lp, 3);
            WindowManager.LayoutParams.class.getMethod("setFitInsetsTypes", int.class).invoke(lp, 0);
        } catch (ReflectiveOperationException e) {
            android.util.Log.w("FoldRing", "layout", e);
        }
    }
}
