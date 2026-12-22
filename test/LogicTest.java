import kr.foldring.app.*;
public class LogicTest {
    static int n;
    static void ok(boolean b, String s) { if (!b) throw new AssertionError(s); n++; }
    static void near(Hole h, float x, float y, float r) { ok(Math.abs(h.x-x)<.6 && Math.abs(h.y-y)<.6 && Math.abs(h.r-r)<.6, h.x+","+h.y+","+h.r); }
    public static void main(String[] a) {
        TimerState t = new TimerState();
        t.start("수업", 60000, 1000);
        ok(t.left(1000)==60000 && t.fraction(31000)==.5f, "진행");
        t.pause(31000); ok(t.left(99999)==30000, "멈춤 중 고정");
        ok(!t.finishIfDue(999999), "멈춤 중 종료 안 됨");
        t.resume(100000); ok(t.endAt==130000, "계속");
        t.add(60000,100000); ok(t.left(100000)==90000 && t.total==90000 && t.fraction(100000)==1f, "1분 추가");
        ok(!t.finishIfDue(189999) && t.finishIfDue(190000) && !t.finishIfDue(190001), "종료는 한 번");
        t.add(60000,200000); ok(t.status==TimerState.RUNNING && t.left(200000)==60000 && t.label.equals("수업"), "끝난 뒤 1분 더");
        t.stop(); ok(!t.active() && t.left(1)==0, "종료");
        ok(TimerState.format(760000).equals("12:40") && TimerState.format(1).equals("0:01") && TimerState.format(3600000).equals("1:00:00") && TimerState.format(0).equals("0:00"), "표시");
        near(Hole.fromBounds(500,20,560,80,1080,2520), 530,50,30);
        near(Hole.fromBounds(500,0,560,90,1080,2520), 530,60,30);
        near(Hole.fromBounds(0,500,90,560,2520,1080), 60,530,30);
        near(Hole.fromBounds(2430,500,2520,560,2520,1080), 2460,530,30);
        near(Hole.fromBounds(500,2430,560,2520,1080,2520), 530,2460,30);
        ok(Hole.fromBounds(0,0,0,0,10,10)==null, "빈 영역");
        Hole k = Hole.known(2448,1848);
        ok(k.x==1836 && Hole.known(1848,2448)==null && Hole.known(1972,1248)==null && Hole.known(2184,1968)==null, "폴드8 예비 위치");
        ok(Hole.drawAt(1836,1786,1786,30)==50 && Hole.drawAt(1836,1790,1786,30)==46, "정상 위치 보정");
        ok(Hole.drawAt(1836,574,1786,30)==50, "옛 창 위치 무시");
        for (float d : new float[]{2.625f, 3f, 3.5f, 4f}) {
            ok(Hole.unfolded(2448,1848,d) && Hole.unfolded(1848,2448,d), "폴드8 펼침 " + d);
            ok(!Hole.unfolded(1248,1972,d) && !Hole.unfolded(1972,1248,d), "폴드8 접음 " + d);
            ok(Hole.unfolded(1968,2184,d) && !Hole.unfolded(1080,2520,d), "폴드7 " + d);
        }
        System.out.println("통과 " + n);
    }
}
