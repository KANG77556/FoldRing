package kr.foldring.app;

import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.view.KeyEvent;

/** 링을 누르거나 밀었을 때 하는 일 */
final class Actions {
    static final String[] NAMES = {"없음", "정보 창", "타이머 시작·정지", "손전등", "알림 창 열기", "빠른 설정 열기", "화면 잠금", "화면 캡처",
            "최근 앱", "홈", "뒤로", "음악 재생·멈춤", "다음 곡", "이전 곡", "카메라 열기", "고른 앱 열기", "맨 위로 가기", "최근 알림 보기", "5분 타이머", "15분 타이머", "25분 타이머"};
    static final int NONE = 0, PANEL = 1, SHADE = 4, APP = 15;
    static final String[] GESTURES = {"tap", "hold", "left", "right", "down"};
    static final String[] GESTURE_NAMES = {"누르기", "길게 누르기", "왼쪽으로 밀기", "오른쪽으로 밀기", "아래로 밀기"};
    private static boolean torch;
    private Actions() {}

    static int get(Context c, String gesture) {
        int def = gesture.equals("tap") ? PANEL : gesture.equals("down") ? SHADE : NONE;
        return Math.max(0, Math.min(NAMES.length - 1, Store.p(c).getInt("act_" + gesture, def)));
    }
    static boolean any(Context c) {
        // 아래로 밀기만 남으면 휴대폰 원래 동작과 같으므로 손길을 가로채지 않는다.
        for (String g : GESTURES) if (get(c, g) != NONE && !(g.equals("down") && get(c, g) == SHADE)) return true;
        return false;
    }
    static void run(OverlayService s, String gesture) {
        Log.i("FoldRing", "action " + gesture + " " + get(s, gesture));
        switch (get(s, gesture)) {
            case 1: s.extras.togglePanel(); break;
            case 2: timer(s); break;
            case 3: torch(s, !torch); break;
            case 4: Log.i("FoldRing", "shade " + s.performGlobalAction(4)); break;
            case 5: s.performGlobalAction(5); break;
            case 6: s.performGlobalAction(8); break;
            case 7: s.performGlobalAction(9); break;
            case 8: s.performGlobalAction(3); break;
            case 9: s.performGlobalAction(2); break;
            case 10: s.performGlobalAction(1); break;
            case 11: media(s, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); break;
            case 12: media(s, KeyEvent.KEYCODE_MEDIA_NEXT); break;
            case 13: media(s, KeyEvent.KEYCODE_MEDIA_PREVIOUS); break;
            case 14: open(s, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); break;
            case 15: open(s, s.getPackageManager().getLaunchIntentForPackage(Store.p(s).getString("app_" + gesture, ""))); break;
            case 16: Api.toTop(s, 0); break;
            case 17: s.extras.openNotes(0); break;
            case 18: case 19: case 20: int min = new int[]{5, 15, 25}[get(s, gesture) - 18]; TimerControl.start(s, min + "분 타이머", min); break;
            default: break;
        }
    }
    static void timer(Context c) {
        if (Store.timer(c).status == TimerState.IDLE) TimerControl.start(c, "타이머", Store.p(c).getInt(Store.LAST_MIN, 5));
        else TimerControl.stop(c);
    }
    static boolean torchOn() { return torch; }
    static void torch(Context c, boolean on) {
        CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
        try {
            for (String id : m.getCameraIdList()) {
                Boolean flash = m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) { m.setTorchMode(id, on); torch = on; return; }
            }
        } catch (CameraAccessException | RuntimeException e) { torch = false; Log.w("FoldRing", "torch", e); }
    }
    static void media(Context c, int key) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        long t = SystemClock.uptimeMillis();
        a.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0));
        a.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0));
    }
    static void open(Context c, Intent i) {
        if (i == null) return;
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { Log.w("FoldRing", "open", e); }
    }
}
