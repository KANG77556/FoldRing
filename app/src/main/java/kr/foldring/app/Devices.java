package kr.foldring.app;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;

/** 연결된 블루투스 기기의 배터리. 기기가 휴대폰에 알려 준 값만 읽으며, 주변 기기를 찾지 않는다. */
final class Devices {
    static final String PERMISSION = "android.permission.BLUETOOTH_CONNECT";
    static final class Device {
        final String name; final int percent; final boolean watch, audio;
        Device(String name, int percent, boolean watch, boolean audio) { this.name = name; this.percent = percent; this.watch = watch; this.audio = audio; }
    }
    private static List<Device> last = new ArrayList<>();
    private static long readAt;
    private Devices() {}

    static boolean allowed(Context c) { return Build.VERSION.SDK_INT < 31 || c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED; }
    static void forget() { readAt = 0; }
    /** 1분에 한 번만 새로 읽는다. 잔량을 알려 주지 않는 기기는 percent가 -1 */
    static List<Device> list(Context c) {
        long now = SystemClock.elapsedRealtime();
        if (readAt != 0 && now - readAt < 60000) return last;
        List<Device> out = new ArrayList<>();
        if (allowed(c)) try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a != null && a.isEnabled()) for (BluetoothDevice d : a.getBondedDevices()) {
                // 공개 목록에는 없지만 오래전부터 열려 있는 호출. 막힌 휴대폰에서는 빈 목록이 된다.
                if (!(Boolean) BluetoothDevice.class.getMethod("isConnected").invoke(d)) continue;
                int percent = (Integer) BluetoothDevice.class.getMethod("getBatteryLevel").invoke(d), kind = d.getBluetoothClass() == null ? 0 : d.getBluetoothClass().getMajorDeviceClass();
                String name = d.getName() == null ? "기기" : d.getName();
                boolean watch = kind == BluetoothClass.Device.Major.WEARABLE || name.toLowerCase(java.util.Locale.ROOT).contains("watch");
                out.add(new Device(name, percent < 0 || percent > 100 ? -1 : percent, watch, !watch && kind == BluetoothClass.Device.Major.AUDIO_VIDEO));
            }
        } catch (ReflectiveOperationException | RuntimeException e) { android.util.Log.w("FoldRing", "devices", e); }
        last = out; readAt = now;
        return out;
    }
    static int percent(Context c, boolean watch) {
        for (Device d : list(c)) if (d.percent >= 0 && (watch ? d.watch : d.audio)) return d.percent;
        return -1;
    }
}
