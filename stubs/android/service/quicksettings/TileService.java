package android.service.quicksettings;
/** 빌드용 껍데기. APK에는 들어가지 않는다. */
public class TileService extends android.app.Service {
    public final Tile getQsTile() { return null; }
    public void onStartListening() { }
    public void onClick() { }
    public android.os.IBinder onBind(android.content.Intent i) { return null; }
}
