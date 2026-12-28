# 변경 이력

## 2026-12-28 · 소비노트 v3.2 (버전 코드 22) 합계 날짜 헤더 개선

- BudgetScreens.kt에서 합계 화면의 날짜 오른쪽에 당일 합계를 크게 표시하고 아래에 수입·지출 문구와 금액을 각각 파랑과 적색으로 우측 정렬했습니다. 기존 집계와 데이터는 유지했습니다.

## 2026-12-28 · 소비노트 v3.2 (버전 코드 22) 날짜 헤더 통일

- BudgetScreens.kt에서 홈 수입·지출·합계 날짜를 ‘28일 월요일’ 형식으로 줄이고 일 수입은 파랑, 지출은 적색, 합계는 검정으로 표시했습니다. 어두운 테마에서는 대비를 유지했습니다.
- 상단 조회 연월, 우측 정렬, 집계 방식과 매출 화면은 유지했습니다.

## 2026-12-28 · 소비노트 v3.1 (버전 코드 21) 홈과 등록 화면 개선

- BudgetScreens.kt와 MainActivity.kt에서 선택 카드와 날짜별 거래 표시를 개선하고 합계에 날짜별 정산 접기·펼치기와 등록 진입을 추가했습니다. 정산은 수입 카테고리 이름 끝의 ‘정산’으로 구분합니다.
- EntryEditor.kt와 EntryForms.kt에서 수입·지출 초안을 따로 유지하고 금액 우선 입력과 거래수단·카테고리 카드를 적용했습니다.
- DemoActivity.kt와 DemoCapture.kt에 메모리 전용 수입·지출 각 10건을 추가했습니다. Debug·Demo 빌드 및 단위 테스트, Release Kotlin 컴파일, SM-S908N의 날짜별 정산 전환과 초안 유지 검증을 통과했습니다. 네 화면 촬영 후 추가 버튼이 금액을 가리지 않게 조정하고 재검증했습니다.

## 2026-12-28 · 소비노트 v3.1 (버전 코드 21) 촬영용 데모

- app/build.gradle.kts와 app/src/demo에 별도 패키지를 구성했습니다. BudgetViewModel.kt와 MainActivity.kt에서 메모리 장부를 전달하고 촬영 중 설정·백업 진입을 차단합니다. 일반 앱의 패키지명과 버전은 유지했습니다.
- 30일간 수입 20건·지출 15건·매출 15건을 생성하고 월별 수입에서 지출을 뺀 합계와 별도 매출을 확인했습니다.
- app/src/androidTestDemo와 capture-sobinote.ps1로 SM-S908N에서 홈·달력·거래내역·분석·수입 등록을 촬영했습니다. 입력 예시는 저장하지 않았습니다. 최종 폴더는 D:/dev/olli-screenshots/sobinote/2026-12-28-20261228-002919입니다.
- 단위 테스트 24건과 촬영 테스트가 통과했습니다. Release Kotlin 컴파일 결과에 데모 클래스가 없음을 확인했습니다.

## 2026-12-26 · 소비노트 v3.1 (버전 코드 21) · 거래 목록 표시 순서

- BudgetScreens.kt에서 홈·달력의 상단에 카테고리, 하단에 거래수단·시간과 거래내용을 표시한다. 분석 상세·거래내역은 기존 왼쪽 칸에 거래내용을 표시하고 가운데 제목에 카테고리를 표시한다.
- app/build.gradle.kts에서 버전을 3.1(21)로 올리고 디버그 앱에 .debug 접미사를 적용했다. SecondRevisionTest.kt에 빈 값과 구분점 테스트를 추가했다.

## 2026-12-26 · 소비노트 v3.0 (버전 코드 20) · 릴리스 점검

- app/build.gradle.kts와 기존 릴리스 APK 두 파일의 3.0(20) 버전을 확인했다. 홈페이지 sobinote/version.json의 버전 코드와 v3.0 APK 주소를 정정했다.

## 2026-12-25 · 소비노트 v2.8 (버전 코드 19) · 월 합계 색상과 분석 헤더

- CalendarScreen.kt에서 월 합계가 양수 또는 음수이면 웜 차콜, 0원이면 보조 회색으로 표시한다. 집계 방식과 월 행 배치는 유지했다.
- StatisticsScreen.kt와 CategoryAnalysis.kt에서 상세 통계 버튼을 월 이동 헤더 오른쪽으로 옮기고 수입·지출 토글을 같은 너비로 중앙에 배치했다. CalendarPreview.kt의 호출을 맞췄다.
- app/build.gradle.kts의 실제 버전을 2.7(18)에서 2.8(19)로 올렸다.

## 2026-12-24 · 소비노트 v2.8 (버전 코드 19) · 월별 탭과 카테고리 분석

- MainActivity.kt, BudgetScreens.kt, strings.xml, ic_budget_month.xml에서 하단 메뉴를 홈·달력·월별·분석·설정으로 확장하고 선택한 월을 홈에 연결했다.
- CalendarScreen.kt에서 연간 수입·지출·합계와 12월부터 1월까지의 기간과 금액을 표시한다. 매출은 합산하지 않는다.
- CategoryAnalysis.kt, StatisticsScreen.kt에서 월별 수입·지출을 전환하고 도넛과 전체 순위에서 카테고리 비중을 확인할 수 있다. 순위 항목을 누르면 해당 거래가 열린다. 기존 상세 통계는 유지했다.
- app/build.gradle.kts의 버전을 2.7(18)로 올리고 MonthlyTotalsTest.kt, HomeSummaryUiTest.kt와 CalendarPreview.kt를 갱신했다.

## 2026-12-24 · 소비노트 v2.6 (버전 코드 17) · 수입·지출 등록 기본값

- app/build.gradle.kts에서 버전을 2.6(17)으로 올렸다.
- EntryForms.kt와 EntryEditor.kt에 개별 등록과 저장 후 계속의 기본값을 적용했다. 수입은 카드사 정산·현금, 지출은 양념·카드다. 공백을 무시하며 해당 항목이 없으면 첫 활성 항목을 사용한다.
- SecondRevisionTest.kt에 기본값과 예외 검사를 추가하고 ThirdRevisionUiTest.kt에서 선택 패널의 선택된 항목을 구분했다.

## 2026-12-24 · 소비노트 v2.4 (버전 코드 15) · 기본 글꼴 변경

- Type.kt에서 내장 Pretendard Regular·Medium·Bold를 Material 3 기본 스타일 15종에 적용했다. 기존 글자 크기, 줄 높이, 굵기 지정과 시스템 글자 크기 배율을 유지했다.
- TypographyTest.kt에서 각 스타일의 글꼴 연결을 검사한다.

## 2026-12-24 · 소비노트 v2.3 (버전 코드 14) · 수입·지출 등록 화면 정리

- EntryEditor.kt와 IncomeSelectionPanel.kt에서 선택 화살표를 항목명 옆으로 옮기고 입력값을 오른쪽에 맞췄다. 금액은 큰 굵은 글씨와 고정폭 숫자(tnum)를 사용하고 원 단위는 작은 보조색으로 분리했다.
- ReceiptAttachment.kt에서 사진 선택·촬영을 둥근 테두리 버튼으로 변경했다. strings.xml과 ThirdRevisionUiTest.kt에서 계속하기 문구를 ‘저장 후 계속’으로 변경했다.

## 2026-12-24 · 소비노트 v2.2 (버전 코드 13) · 드래그 정렬 위치 보정

- SettingsScreen.kt에서 카테고리·거래수단을 끌 때 이웃 행의 실제 높이로 인덱스와 이동량을 보정하고 자동 스크롤 후 손가락 위치를 다시 계산하도록 수정했다.
- 완료 전에는 로컬 목록으로 정렬하고 저장 후 Room의 새 순서를 확인한 뒤 표시를 전환한다. 항목 구성이 바뀌면 이전 목록 저장을 차단한다.
- OrderDragTest.kt에 한 칸 이동, 높이가 다른 행의 양 끝 이동과 역방향 전환, 경계 보정 검사를 추가했다.

## 2026-12-24 · 소비노트 v2.1 (버전 코드 12) · 아이보리 테마와 거래 카드

- Theme.kt에서 Color.kt의 AppColors를 연결하고 CalendarScreen.kt, EntryEditor.kt에서 홈의 입출금 색상을 재사용했다. SettingsScreen.kt의 밝은 테마 이름을 아이보리·골드로 변경했다.
- BudgetScreens.kt에서 월간 요약과 매출 배지를 분리하고 선택선을 추가했다. 날짜별 카드는 일 수입·지출·합계의 화면 읽기 라벨을 유지하고 금액만 우측에 표시한다. 폭이 부족하면 월간 항목을 한 행씩 표시한다.
- MainActivity.kt에서 선택 메뉴 아이콘 배경과 홈 추가 버튼을 변경했다. HomeSummaryUiTest.kt의 배지 배치와 음수 합계 검사를 갱신했다.

## 2026-12-24 · 소비노트 v2.0 (버전 코드 11) · 입력과 월별 조회 개편

- EntryEditor.kt, EntryForms.kt에서 계속하기 성공 시 유형·날짜·거래수단만 남기고 카테고리부터 다시 입력하도록 변경했다.
- MainActivity.kt, BudgetScreens.kt, CalendarScreen.kt에서 홈·달력·분석·설정으로 메뉴를 정리하고 유형별 홈과 날짜별 집계, 선택일의 전체 거래를 표시한다.
- SettingsScreen.kt에서 카테고리·거래수단 순서를 임시 편집한 뒤 완료 시 저장한다. StatisticsScreen.kt에 월 요약, 비교 막대와 지출 비중 도넛을 추가했다.
- Theme.kt, strings.xml, ic_sobinote.xml, ic_launcher_background.xml, themes.xml과 sobinote_start.xml에 골드 강조색과 실행 화면을 적용했다.
- UpdateCheck.kt에서 직접 설치본은 version.json의 버전 코드를 확인하고 Play 설치본은 스토어로 연결한다. version.json 예제와 UPDATE_GUIDE.md를 추가했다.
- HomeSummaryUiTest.kt, ThirdRevisionUiTest.kt, MonthlyTotalsTest.kt, UpdateCheckTest.kt를 변경했다.

## 2026-12-23 · 소비노트 v2.0 (버전 코드 11) · 수동 백업과 안전 복원

- BudgetScreens.kt, MainActivity.kt에서 홈 상단 설정 버튼을 제거하고 오른쪽 끝에 검색을 유지했습니다.
- SettingsScreen.kt, DriveSyncScreen.kt에서 기본 설정, 백업 및 복원, 앱 정보를 구분했습니다. Google 계정 연결과 기기명 설정을 유지했습니다.
- DriveBackupClient.kt, BackupArchive.kt에서 새 Drive 백업 파일 생성, 메타데이터 표시, 이전 형식 읽기, 복원 전 비교와 로컬 안전 백업을 구현했습니다. 동기화와 거래 병합은 사용하지 않습니다.
- BudgetDatabase.kt, BudgetViewModel.kt에서 복원 전 변경 감지와 작업 중복 방지를 추가했습니다. 거래 교체 중 건수와 금액을 확인하고 기존 영수증을 보존합니다.
- UpdateCheck.kt에서 설치 버전과 GitHub 최신 정식 버전을 비교하고 공개 접근이 어려운 경우 안내합니다.
- AndroidManifest.xml과 data_extraction_rules.xml에서 자동 백업과 기기 이전을 제한하고 .gitignore의 비밀정보 제외 항목을 보완했습니다.

## 2026-12-22 · 소비노트 1.9 (버전 코드 10) · 달력과 연간 통계

- MainActivity.kt, strings.xml에서 하단 거래내역을 달력으로 변경하고 기존 필터와 상세 통계를 별도 버튼으로 유지했습니다.
- CalendarScreen.kt, EntryEditor.kt에 월 이동, 날짜별 금액, 확장 가능한 일별 상세와 선택일 거래 등록·수정 연결을 추가했습니다.
- CashPeriod.kt에서 거래일 기준으로 매출을 제외하고 수입·지출을 집계합니다. 연간 목록에서 월을 선택하면 달력을 열고 뒤로가기로 통계 위치를 복원합니다.
- CashPeriodTest.kt에 기간별 계산과 윤년·연도 경계 검증을 추가했습니다.

## 2026-12-22 · 소비노트 1.7 (버전 코드 8) · 실행 직후 종료 대응

- `app/build.gradle.kts`에서 AndroidX 초기화 중 발생한 Kotlin 클래스 접근 오류에 대응해 릴리즈 R8 최적화를 끄고 `androidx`, `kotlin`, `kotlinx` 패키지 범위 설정을 제거했습니다.
- 기존 1.6 설치에서 업데이트할 수 있도록 버전 코드를 7에서 8로 올렸습니다.

## 2026-12-22 · 소비노트 1.6 (버전 코드 7) · 홈 날짜별 헤더

- 날짜와 일 합계가 표시되는 행 전체에 라이트 모드에서는 밝은 베이지색, 다크 모드에서는 어두운 베이지색을 적용했습니다. 행 높이와 거래 목록 배경, 구분선은 유지했습니다.

## 2026-12-22 · 소비노트 1.5 (버전 코드 6) · 홈 플랫 디자인

- 홈 제목을 없애고 연월, 좌우 월 이동 화살표, 오늘, 검색과 설정을 한 줄에 배치했습니다.
- 월간 수입·지출·합계·매출을 각각 파랑·빨강·기본 글씨색·골드로 구분하고, 목록을 스크롤해도 네 항목이 한 줄에 고정되도록 했습니다. 긴 금액은 줄을 바꿔 모두 표시합니다.
- 날짜별로 표시된 수입에서 지출을 뺀 일 합계를 추가했습니다. 거래 내용 아래에 시간과 거래수단을 표시하고, 금액 배경을 없애고 행 간격을 줄였습니다.
- 플로팅 메뉴는 유지하고 홈 거래 추가 버튼을 작은 원형 + 버튼으로 바꿨습니다.

## 2026-12-22 · 미출시

### 홈과 하단 메뉴

- 수입·지출·합계·매출을 2×2 카드로 배치하고 합계를 골드로 강조했습니다. 큰 금액은 글자 크기를 최소 14sp로 유지하고 필요하면 줄을 바꿔 전체를 표시합니다.
- 거래 목록을 날짜와 요일별로 구분하고 수입과 지출 금액에 각각 +와 - 부호를 표시했습니다. 화면 여백과 글꼴, 카드 모서리도 통일했습니다.
- 홈·거래내역·영수증·통계·설정 순서를 유지하면서 하단 메뉴를 캡슐 형태로 띄우고 선택한 메뉴를 강조했습니다. 문자 기호는 벡터 아이콘으로 교체했습니다.

### 거래 등록과 수정

- 입력 카드와 회색 배경을 없애고 왼쪽 항목명과 오른쪽 입력값을 얇은 구분선으로 정리했습니다. 금액란도 다른 항목과 비슷한 높이로 줄이고 각 행에 최소 48dp 터치 영역을 확보했습니다.
- 날짜 → 카테고리 → 거래수단 → 거래 내용 → 금액 → 거래처 → 메모 순서로 거래 유형별 기존 항목을 배치했습니다. 영수증 사진 선택과 촬영은 작은 아이콘과 함께 한 줄로 정리하고, 신규 등록의 저장과 계속하기 버튼을 나란히 배치했습니다.
- 신규 지출에서 카테고리를 고르면 거래수단 선택창이 열리고, 거래수단을 고르면 거래 내용 입력란에 키보드가 표시됩니다. 키보드의 ‘다음’을 누르면 금액란으로 이동해 숫자 키패드가 열립니다. 원하는 항목을 직접 선택해 수정할 수도 있습니다.
- 기존 라이트·다크 테마와 수입·매출 등록 흐름, 거래 저장 및 계산 방식, 데이터베이스와 백업·복원 기능을 유지했습니다.

## 2026-12-04 · 소비노트 1.4 (버전 코드 5)

- `strings.xml`, `BudgetScreens.kt`, `SettingsScreen.kt`에서 Android 런처, 앱 홈 상단과 설정의 앱 이름을 **소비노트**로 통일했습니다.
- `settings.gradle.kts`에서 Gradle 프로젝트명을 `sobinote`로 변경했습니다.
- `app/build.gradle.kts`에서 표시 버전을 `1.4`, 버전 코드를 `5`로 변경했습니다. 로컬 릴리스 서명 설정을 UTF-8로 읽어 한글 키스토어 경로를 지원하고, `.gitignore`에 `keystore.properties`를 등록했습니다. 기존 패키지명과 릴리스 서명 설정을 유지했습니다.

## 2026-12-04 · 1.1 (버전 코드 2)

- `strings.xml`, `BudgetScreens.kt`, `SettingsScreen.kt`에서 Android 앱 이름, 홈 상단 제목, 앱 설정의 버전 표기에 공통 이름 `소비노트`를 사용했습니다.
- `settings.gradle.kts`에서 Gradle 프로젝트명을 `sobinote`로 변경했습니다.
- `app/build.gradle.kts`에 UTF-8 로컬 릴리스 서명 설정을 연결하고 `.gitignore`에 로컬 서명 파일을 추가했습니다.
- `PROJECT_SPEC.md`와 `DEVELOPMENT.md`에 변경 내용을 반영했습니다.
