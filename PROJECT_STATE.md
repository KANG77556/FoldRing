# 폴드 링 (kr.foldring.app)
목적: 갤럭시 Z 폴드의 카메라 구멍 둘레에 배터리·타이머 링 표시, 펼치면 큰 타이머. 개인용, 외부 라이브러리 없음.

## 상태 (2026-12-22, v1.1.1)
- 완료: 디자인 5종 선택, 배터리·타이머 링, 캡슐 조작, 큰 타이머, 종료음·진동, 타이머 추가·삭제, 위치·색·굵기 조절
- 완료: 계산 로직 테스트 15개 통과, APK 빌드·v3 서명 확인
- 미검증: 실제 휴대폰 설치·화면·접기/펼치기·절전 중 알람 (빌드 환경에 기기와 에뮬레이터가 없음)
- 미검증: Gradle(Android Studio) 빌드. 검증된 빌드 방법은 build.sh
- 완료: 자동 업데이트 코드, 내려받기·변조 거부 테스트 6개 통과
- 미검증: 휴대폰에서 실제 업데이트 설치
- 완료: GitHub 등록. 소스와 배포를 공개 저장소 KANG77556/FoldRing 하나로 관리

## 구조
- OverlayService 접근성 서비스, 창 배치 / OverlayView 링·캡슐 그리기 / RingPainter 공용 링
- MainActivity 홈·큰 타이머·설정 / TimerControl 조작·예약·종료음 / TimerState, Hole 순수 계산(테스트 대상)
- Api: Android 10~12 공개 API를 이름으로 호출(android-23.jar로 빌드하기 위함)

## 주의
- 업데이트는 같은 서명키(foldring.jks)로 해야 설정이 유지된다. 키와 암호는 GitHub에 올리지 않는다.
- 새 버전: version.properties 수정 → build.sh → build/release의 두 파일을 release/에 넣어 main에 올린다. 앱은 release/latest.txt를 읽는다.

## 변경 기록
- 1.1.1 업데이트 주소를 FoldRing 저장소로 변경. 1.1.0은 주소가 달라 자동 업데이트되지 않음.
- 1.1.0 자동 업데이트 추가. 인터넷 권한은 업데이트 확인에만 사용.
- 1.0.0 첫 버전. 모든 코드 신규 작성.
