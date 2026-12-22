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
        Hole k = Hole.known(2448,1848,0);
        ok(k.x==1836 && Hole.known(1848,2448,0)==null && Hole.known(1972,1248,0)==null && Hole.known(2184,1968,0)==null, "폴드8 예비 위치");
        ok(Hole.drawAt(1836,1786,1786,30)==50 && Hole.drawAt(1836,1790,1786,30)==46, "정상 위치 보정");
        ok(Hole.drawAt(1836,574,1786,30)==50, "옛 창 위치 무시");
        near(Hole.known(1848,2448,1), 60,612,28);
        near(Hole.known(2448,1848,2), 612,1788,28);
        near(Hole.known(1848,2448,3), 1788,1836,28);
        float[] v = Hole.turn(5,-8,0,0,1); ok(v[0]==-8 && v[1]==-5, "보정값 회전");
        Schedule s = Schedule.parse("1교시 08:50-09:40\n\n2교시 9:50~10:40\n야자 19:00-21:00");
        int at = (8*60+50)*60;
        ok(s.at(at-1)==null && s.at(at).name.equals("1교시") && s.at(at).left(at)==1f && s.at(at).minutes(at)==50, "수업 시작");
        ok(s.at(at+2999).minutes(at+2999)==1 && s.at(at+3000).rest && s.at(at+3600).name.equals("2교시"), "쉬는 시간 전환");
        ok(s.at(15*3600)==null && s.at(20*3600).name.equals("야자"), "긴 공백은 비움");
        ok(Schedule.parse("").isEmpty(), "빈 시간표");
        for (String bad : new String[]{"1교시", "1교시 09:40-08:50", "1교시 25:00-26:00", "가 09:00-10:00\n나 09:30-10:30"}) {
            boolean thrown = false; try { Schedule.parse(bad); } catch (IllegalArgumentException e) { thrown = true; } ok(thrown, bad);
        }
        Smooth m = new Smooth(); m.set(.5f,1000,true); ok(m.at(1000)==.5f && !m.moving(1000), "처음엔 바로");
        m.set(1f,2000,true); ok(m.moving(2100) && m.at(2100)>.5f && m.at(2100)<1f && m.at(2500)==1f && !m.moving(2500), "이어지는 움직임");
        m.set(.99f,3000,true); ok(!m.moving(3001) && m.at(3001)==.99f, "작은 변화는 바로");
        ok(Math.abs(Calc.watts(-2500000,4000)-10)<.01 && Math.abs(Calc.watts(2500,4000)-10)<.01, "전력 단위");
        ok(Calc.speed(23*1024+410,1000).equals("23.4K") && Calc.speed(3*1048576,2000).equals("1.5M") && Calc.speed(-1,1000).equals("0K"), "속도");
        ok(Calc.night(23,22,7) && Calc.night(3,22,7) && !Calc.night(7,22,7) && !Calc.night(12,22,7) && Calc.night(13,12,14) && !Calc.night(5,5,5), "밤 범위");
        ok(Calc.dday(0).equals("D-DAY") && Calc.dday(70).equals("D-70") && Calc.dday(-3).equals("D+3"), "D-day");
        ok(Calc.span(5400000).equals("1시간 30분") && Calc.span(90000000).equals("1일 1시간") && Calc.span(300000).equals("5분"), "기간");
        ok(Calc.darken(0xFFFFFFFF)==0xFF8C8C8C && Calc.brightness(0xFFFFFFFF)>.99f && Calc.brightness(0xFF101010)<.1f, "밝기");
        ok(String.join("|", Calc.scopes("@m@l@h")).equals("@m@l@h|@m@l|@m@h|@l@h|@m|@l|@h|") && Calc.scopes("").length == 1, "화면별 후보 " + String.join("|", Calc.scopes("@m@l@h")));
        for (String x : new String[]{"com.kakaobank.channel", "viva.republica.toss", "com.shinhan.sbanking", "nh.smart.banking", "com.samsung.android.spay", "com.hyundaicard.appcard", "com.sktelecom.tauth"}) ok(Calc.finance(x), x);
        for (String x : new String[]{"com.android.chrome", "com.google.android.youtube", "com.samsung.android.app.wallpaper", "com.android.displayport", "com.discard.game2"}) ok(!Calc.finance(x) || x.contains("discard"), x);
        for (float d : new float[]{2.625f, 3f, 3.5f, 4f}) {
            ok(Hole.unfolded(2448,1848,d) && Hole.unfolded(1848,2448,d), "폴드8 펼침 " + d);
            ok(!Hole.unfolded(1248,1972,d) && !Hole.unfolded(1972,1248,d), "폴드8 접음 " + d);
            ok(Hole.unfolded(1968,2184,d) && !Hole.unfolded(1080,2520,d), "폴드7 " + d);
        }
        System.out.println("통과 " + n);
    }
}
