package kr.foldring.app;

/** 설정에서 고르는 다섯 가지 디자인. */
enum Design {
    SINGLE("한 줄 링", "가장 단순한 링 하나", 0xFFFFFFFF, 0xFFE9EDF2, 0xFF10151C, 0xFF46505D, 0xFF0B4FD0, 0xFFFFFFFF, 0xFF2F7BFF, 0xFFFF6A00),
    DOUBLE("두 겹 링", "배터리와 타이머를 함께", 0xFF000000, 0xFF1D2026, 0xFFFFFFFF, 0xFFC3C8D1, 0xFFFF8A2A, 0xFF000000, 0xFF2FE07F, 0xFFFF8A2A),
    TICKS("눈금 링", "눈금이 하나씩 사라짐", 0xFFFFFFFF, 0xFFF1F1EC, 0xFF111111, 0xFF55554F, 0xFFFFD21A, 0xFF111111, 0xFFFFC400, 0xFFFFC400),
    CAPSULE("펼쳐지는 캡슐", "카메라 옆에서 바로 조작", 0xFFFFFFFF, 0xFFEEF4F1, 0xFF0C1A14, 0xFF3C4C45, 0xFF007A4D, 0xFFFFFFFF, 0xFF00B873, 0xFF3DDC97),
    UNFOLD("펼치면 큰 타이머", "펼치면 큰 타이머가 열림", 0xFF2A1160, 0xFF45258C, 0xFFFFFFFF, 0xFFD9CFF2, 0xFFFF7A1A, 0xFF14101A, 0xFFB79BFF, 0xFFFF7A1A);

    final String title, note;
    final int bg, card, text, sub, accent, onAccent, battery, timer;
    Design(String title, String note, int bg, int card, int text, int sub, int accent, int onAccent, int battery, int timer) {
        this.title = title; this.note = note; this.bg = bg; this.card = card; this.text = text; this.sub = sub;
        this.accent = accent; this.onAccent = onAccent; this.battery = battery; this.timer = timer;
    }
    boolean dark() { return this == DOUBLE || this == UNFOLD; }
}
