package kr.foldring.app;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** 빠른 설정 버튼: 마지막으로 쓴 시간으로 타이머를 시작하거나 끈다. */
public final class TimerTile extends TileService {
    @Override public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean idle = Store.timer(this).status == TimerState.IDLE;
        t.setState(idle ? 1 : 2);
        t.setLabel(idle ? Store.p(this).getInt(Store.LAST_MIN, 5) + "분 타이머" : "타이머 끄기");
        t.updateTile();
    }
    @Override public void onClick() { Actions.timer(this); onStartListening(); }
}
