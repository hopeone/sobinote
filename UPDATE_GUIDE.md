# 소비노트 업데이트 정보 관리

[version.json](version.json)은 2026-12-23 변경 이력의 2.0(11)을 기준으로 한 예제다. 실제 공개일과 배포 여부는 업로드 전에 확인한다. 이번 개발본은 아직 배포하지 않았다.

1. 배포 승인 후 기존 패키지와 동일한 키로 서명한다. 앱 모듈의 versionCode와 versionName을 배포본에 맞추고 기존 설치 위에서 업데이트를 검증한다.
2. GitHub의 hopeone/sobinote 저장소에 정식 릴리스를 게시한 뒤 로그아웃 상태에서도 https://github.com/hopeone/sobinote/releases/latest 에 접근할 수 있는지 확인한다. 비공개라면 공개 전까지 업데이트를 공지하지 않는다.
3. JSON에 해당 APK의 양의 정수 versionCode, 문자열 versionName, 실제 공개일 releaseDate(YYYY-MM-DD), 변경 사항 문자열 배열 releaseNotes를 넣는다. downloadUrl은 위 주소로 고정한다. 공개 저장소가 변경되면 앱의 UpdateCheck.kt 허용 주소도 먼저 변경해야 한다.
4. 기존 서버 파일을 보관한 뒤 UTF-8 JSON을 64KiB 이내로 작성해 https://olli.co.kr/sobinote/version.json 에 게시한다. 리디렉션 없이 HTTP 200과 application/json으로 제공한다. 잘못 게시한 경우 이전 JSON을 복구한다.
5. 설정의 업데이트 확인으로 동일·이전 코드와 새 코드, 미등록(404), 오프라인을 검증한다. Play 설치본은 홈페이지를 조회하지 않고 스토어에서 확인한다. 자동 설치나 다운그레이드는 지원하지 않는다.
