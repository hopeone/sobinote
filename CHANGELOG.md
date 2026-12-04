# 변경 이력

## 2026-12-04 · 소비노트 1.4 (버전 코드 5)

- `strings.xml`, `BudgetScreens.kt`, `SettingsScreen.kt`에서 Android 런처, 앱 홈 상단과 설정의 앱 이름을 **소비노트**로 통일했습니다.
- `settings.gradle.kts`에서 Gradle 프로젝트명을 `sobinote`로 변경했습니다.
- `app/build.gradle.kts`에서 표시 버전을 `1.4`, 버전 코드를 `5`로 변경했습니다. 로컬 릴리스 서명 설정을 UTF-8로 읽어 한글 키스토어 경로를 지원하고, `.gitignore`에 `keystore.properties`를 등록했습니다. 기존 패키지명과 릴리스 서명 설정을 유지했습니다.

## 2026-12-04 · 1.1 (버전 코드 2)

- `strings.xml`, `BudgetScreens.kt`, `SettingsScreen.kt`에서 Android 앱 이름, 홈 상단 제목, 앱 설정의 버전 표기에 공통 이름 `소비노트`를 사용했습니다.
- `settings.gradle.kts`에서 Gradle 프로젝트명을 `sobinote`로 변경했습니다.
- `app/build.gradle.kts`에 UTF-8 로컬 릴리스 서명 설정을 연결하고 `.gitignore`에 로컬 서명 파일을 추가했습니다.
- `PROJECT_SPEC.md`와 `DEVELOPMENT.md`에 변경 내용을 반영했습니다.
