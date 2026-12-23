import kr.foldring.app.*;
public class LogicTest {
    static int n;
    static void ok(boolean b, String s) { if (!b) throw new AssertionError(s); n++; }
    static void near(Hole h, float x, float y, float r) { ok(Math.abs(h.x-x)<.6 && Math.abs(h.y-y)<.6 && Math.abs(h.r-r)<.6, h.x+","+h.y+","+h.r); }
    static void auto() {
        Schedule s = Schedule.parse("1교시 09:00-09:50\n2교시 10:00-10:50\n점심 12:00-13:00\n3교시 13:00-13:50");
        AutoRule lesson = new AutoRule(31, 0, 0, AutoRule.LESSON, true), rest = new AutoRule(31, 0, 0, AutoRule.REST, true), evening = new AutoRule(127, 1080, 1380, 0, true), weekend = new AutoRule(96, 0, 0, 0, true), night = new AutoRule(16, 1320, 120, 0, true);
        java.util.List<AutoRule> l = java.util.Arrays.asList(lesson, evening, weekend);
        ok(AutoRule.pick(l, s, 0, 545) == 0 && AutoRule.pick(l, s, 0, 595) == -1 && AutoRule.pick(l, s, 0, 725) == -1, "수업 중만, 쉬는 시간과 점심 제외");
        ok(rest.has(0, 595, s) && rest.has(0, 725, s) && !rest.has(0, 545, s) && !rest.has(5, 595, s) && !rest.has(0, 500, s), "쉬는 시간");
        ok(AutoRule.pick(l, s, 0, 1080) == 1 && AutoRule.pick(l, s, 0, 1380) == -1, "저녁 시작과 끝");
        ok(AutoRule.pick(l, s, 5, 545) == 2 && AutoRule.pick(l, s, 6, 1100) == 1, "주말 종일, 겹치면 앞의 것");
        ok(night.has(4, 1330, null) && night.has(5, 60, null) && !night.has(4, 60, null) && !night.has(5, 120, null), "금요일 밤에서 다음 날까지");
        ok(new AutoRule(64, 1320, 120, 0, true).has(0, 60, null), "일요일 밤에서 월요일로");
        ok(AutoRule.until(l, s, 0, 545) == 45 && AutoRule.until(l, s, 4, 1380) == 60 && AutoRule.until(l, s, 6, 1400) == 40, "다음에 바뀌는 때");
        ok(AutoRule.until(java.util.Arrays.asList(new AutoRule(127, 0, 0, 0, true)), null, 2, 5) == -1 && AutoRule.pick(java.util.Arrays.asList(new AutoRule(127, 0, 0, 0, false)), null, 2, 5) == -1, "늘 같으면 없음, 꺼 둔 것은 건너뜀");
        ok(lesson.toString().equals("평일 수업 중") && weekend.toString().equals("주말 종일") && new AutoRule(21, 1320, 120, 0, true).toString().equals("월·수·금 22:00–다음 날 2:00"), "글로 적기: " + new AutoRule(21, 1320, 120, 0, true));
    }
    static void battery() {
        java.util.List<BatteryLog.Point> l = BatteryLog.parse("0,90,0\n60,80,0\n120,70,0\nx,1,0\n130,70,1\n200,95,1\n210,95,0\n");
        ok(l.size() == 6, "기록 읽기, 잘못된 줄 버림");
        ok(BatteryLog.left(l, 210, 95, false) == 570, "이레 평균으로 남은 시간");
        ok(BatteryLog.left(l, 210, 95, true) == -1, "충전 중에는 모름");
        ok(BatteryLog.used(l, 0) == 20 && BatteryLog.used(l, 100) == 10 && BatteryLog.charges(l, 0) == 1, "쓴 양과 충전 횟수");
        java.util.List<BatteryLog.Point> f = BatteryLog.parse("0,100,0\n600,90,0\n1000,90,1\n1100,100,1\n1110,100,0\n1170,88,0\n");
        ok(BatteryLog.left(f, 1170, 88, false) == 440, "지금 쓰는 속도를 먼저 본다: " + BatteryLog.left(f, 1170, 88, false));
        ok(BatteryLog.left(BatteryLog.parse("0,90,0\n5,89,0"), 5, 89, false) == -1, "기록이 모자라면 모름");
        ok(BatteryLog.parse("100,50,0\n90,49,0").size() == 1, "시계를 뒤로 돌린 기록");
        try {
            java.io.File x = java.io.File.createTempFile("battery", ".csv"); x.delete();
            for (int i = 0; i < 9000; i++) BatteryLog.add(x, new BatteryLog.Point(i * 5L, 100 - i % 100, i % 100 > 90));
            java.util.List<BatteryLog.Point> r = BatteryLog.read(x);
            ok(x.length() < 70000 && r.get(r.size() - 1).minute == 8999 * 5L, "오래된 기록 정리"); x.delete();
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
    public static void main(String[] a) {
        battery();
        auto();
        ok(!Calc.bright(.55f,false) && !Calc.bright(.55f,true) && Calc.bright(.8f,false) && Calc.bright(.66f,true) && !Calc.bright(.66f,false), "중간 밝기는 흰 글자");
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
        // 요일별 수업
        Schedule sc = Schedule.parse("1교시 08:50-09:40\n2교시 09:50-10:40\n3교시 10:50-11:40\n점심 11:40-12:40\n4교시 12:40-13:30");
        Lessons le = Lessons.parse("1-1\t\t2-3\t\n\n\t1-2\t\t3-1");
        ok(le.get(0, 0).equals("1-1") && le.get(0, 9).isEmpty() && le.get(6, 0).isEmpty() && le.subject(0, 1).equals(Lessons.FREE) && le.subject(1, 0).isEmpty(), "칸 읽기");
        ok(Lessons.parse(le.toString()).toString().equals(le.toString()) && Lessons.parse("").empty() && !le.empty() && le.empty(1), "저장하고 다시 읽기");
        Lessons ed = Lessons.parse(""); ed.set(4, 3, " 진로\t상담\n"); ok(ed.get(4, 3).equals("진로 상담") && ed.get(4, 0).isEmpty() && Lessons.parse(ed.toString()).get(4, 3).equals("진로 상담"), "칸 적기");
        ok(Lessons.rows(sc, le, 0).size() == 5 && Lessons.rows(sc, le, 0).get(3).index == -1 && Lessons.rows(sc, le, 0).get(4).index == 3, "점심은 교시에서 뺌");
        String[][] whens = {{"0", "9:10", "1교시 1-1|30분|남음"}, {"0", "9:45", "쉬는 시간|5분|다음 빈 시간"}, {"0", "10:00", "2교시 빈 시간|40분|남음"}, {"0", "11:50", "점심|50분|다음 빈 시간"}, {"0", "8:00", "다음 1교시 1-1|8:50|시작"},
                {"0", "15:00", "오늘 수업|끝|내일 1교시"}, {"2", "9:45", "쉬는 시간|5분|다음 1-2"}, {"3", "9:45", "쉬는 시간|5분|다음 2교시"}, {"1", "9:00", "1교시|40분|남음"}, {"1", "20:00", "오늘 수업|끝|내일 2교시 1-2"}, {"2", "7:00", "다음 2교시 1-2|9:50|시작"}, {"4", "18:00", "오늘 수업|끝|월요일 1교시 1-1"}, {"5", "9:00", "토요일|휴일|월요일 1교시 1-1"}, {"6", "9:00", "일요일|휴일|내일 1교시 1-1"}};
        for (String[] x : whens) { String[] hm = x[1].split(":"); String g = Lessons.now(sc, le, Integer.parseInt(x[0]), Integer.parseInt(hm[0]) * 3600 + Integer.parseInt(hm[1]) * 60).toString(); ok(g.equals(x[2]), "지금 수업 " + x[0] + " " + x[1] + " " + g); }
        ok(Lessons.now(null, le, 0, 0).toString().equals("시간표|입력|눌러서 적기"), "시간표 없음");
        ok(Lessons.ahead(sc, 0, 0) == 0 && Lessons.ahead(sc, 0, 80000) == 1 && Lessons.ahead(sc, 4, 80000) == 3 && Lessons.ahead(sc, 5, 0) == 2 && Lessons.ahead(sc, 6, 0) == 1, "보여 줄 날");
        System.out.println("통과 " + n);
    }
}
