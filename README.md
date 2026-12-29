# 🚨 공부 감시자 (Study Guard) — Android

인스타그램 · X(트위터) · 유튜브 · 네이버 웹툰 · 네이버 시리즈 · 크롬을 쓰다가 정해진 시간을 넘기면
**17장 중 랜덤으로 고른 짤 1장이 화면을 가득 채우는 폭격 화면**과 **3단계 확인 + 공부 내용 입력**을 띄워 주는 네이티브 안드로이드 앱입니다.

- 언어: Kotlin + XML View / ViewBinding
- 최소 지원: Android 8.0 (API 26)
- 타깃: Android 15 (API 35), compileSdk 35

## 주요 기능

| 기능 | 내용 |
| --- | --- |
| 감시 대상 앱 | 인스타그램(`com.instagram.android`), X(`com.twitter.android`), 유튜브(`com.google.android.youtube`), 네이버 웹툰(`com.nhn.android.webtoon`), 네이버 시리즈(`com.nhn.android.nstore`, 구버전 `com.naver.series`), 크롬(`com.android.chrome`) |
| 연속 사용 제한 | 한 번 켜서 감시 대상 앱을 **연속 10분** 사용하면 발동 |
| 하루 누적 제한 | 감시 대상 앱 **하루 합산 60분**을 넘으면 발동 (자정 기준 자동 초기화) |
| 공부 인증 | 3단계 확인 후 과목 선택 + 10자 이상 공부 내용 입력을 통과하면 **선택한 시간(15/20/30분, 기본 15분)만큼만 임시 허용**, 끝나면 다시 감시 |
| 발동 화면 | 뒤로가기로 닫히지 않는 전체 화면. 17장 중 매번 랜덤 1장을 어두운 배경에 `fitCenter`로 꽉 차게 띄워 자막이 잘리지 않고, 그 위 반투명 카드에서 단계별 확인 |
| 그만 보기 | "그만 보고 공부할게요" 계열 버튼을 누르면 홈 화면으로 이동 + 딴짓 방어 기록 |
| 메인 화면 | 권한 상태, 감시 시작/중지, 오늘 누적/연속 사용 시간, 앱별 사용 현황, 최근 기록, "지금 바로 테스트" |
| 백그라운드 감시 | `AppMonitorService` (Foreground Service, `specialUse`)가 `UsageStatsManager`로 추적 |

### 발동 화면 단계

1. **0단계** — "핸드폰을 공부용으로 사용하고 있나요?"
   - [네, 공부용이에요] / [아니요, 그만 보고 공부할게요]
2. **1단계** — "진짜 공부용으로 쓰고 있나요? (1/3)"
   - [진짜 공부용입니다] / [들켰다... 끌게요]
3. **2단계** — "진짜 공부용으로 쓰고 있나요? (2/3)"
   - [네, 정말이에요] / [반성하고 공부할게요]
4. **3단계** — "마지막 확인! 진짜 공부용으로 쓰고 있나요? (3/3)"
   - [어, 진짜 공부용이야!] / [그만 볼게요]
5. **최종 입력** — "진짜 공부용이라면 지금 공부할 내용을 정확히 입력해 주세요"
   - 과목 선택(수학/영어/국어/탐구/정보·코딩/기타), 임시 허용 시간(15/20/30분), 공부 내용 입력
   - 최소 10자, 자음/모음 나열 금지, 같은 글자 반복 금지, 너무 단순한 내용 금지, 두 단어 이상
   - 통과 시 공부 기록 저장 + 임시 허용

> 메인 화면의 **"지금 바로 테스트"** 버튼으로 짤 폭격 화면을 언제든 체험할 수 있습니다.
> 테스트 모드는 실제 감시 기록·임시 허용에 영향을 주지 않습니다.

## 권한 설정 방법 (처음 한 번만)

앱을 실행하면 메인 화면의 **권한 설정** 카드에서 두 가지 권한을 허용해 주세요.

### 1) 사용 정보 접근 (`PACKAGE_USAGE_STATS`) — 필수

앱 사용 시간을 읽기 위한 권한입니다.

1. 앱 메인 화면에서 **"사용 정보 접근 설정 열기"** 버튼을 누릅니다.
2. 설정의 **특별한 앱 접근 → 사용 정보 접근** 목록에서 **공부 감시자**를 찾습니다.
3. **허용** 스위치를 켭니다.

기종에 따라 경로가 다를 수 있습니다: `설정 → 애플리케이션 → 특별한 앱 접근 → 사용 정보 접근`.
(삼성: `설정 → 애플리케이션 → 공부 감시자 → 사용 정보 접근 허용`)

### 2) 다른 앱 위에 표시 (`SYSTEM_ALERT_WINDOW`) — 필수

인스타그램·유튜브 등을 쓰는 도중에 짤 폭격 화면을 띄우기 위한 권한입니다.

1. 앱 메인 화면에서 **"다른 앱 위에 표시 설정 열기"** 버튼을 누릅니다.
2. **공부 감시자**의 **허용** 스위치를 켭니다.

### 3) 알림 권한 (Android 13 이상)

처음 **"감시 시작"**을 누를 때 뜨는 알림 권한 요청을 **허용**해 주세요.
감시 중임을 알려 주는 고정 알림을 표시하기 위한 것입니다.

### 4) (권장) 배터리 최적화 예외 / 자동 시작 허용

감시 서비스가 백그라운드에서 오래 유지되도록, 기기 설정에서 공부 감시자의 **배터리 사용 제한을 없음(최적화 제외)**으로 두는 것을 권장합니다.
삼성·샤오미·화웨이 등 일부 기기는 `설정 → 애플리케이션 → 공부 감시자 → 배터리 → 제한 없음`과 자동 실행 허용을 함께 켜 주세요.

## 사용 방법

1. 위 권한을 허용합니다.
2. 메인 화면에서 **"감시 시작"**을 누릅니다.
3. 이제부터 감시 대상 앱을 연속 10분 넘게 쓰거나, 오늘 합산 60분을 넘기면 짤 폭격 화면이 뜹니다.
4. 짤 폭격 화면에서는 뒤로가기로 닫을 수 없습니다. 정말 공부용일 때만 3단계 확인 + 공부 내용 입력으로 통과하세요. 통과해도 15/20/30분만 임시 허용되고 다시 감시합니다.

## Android Studio로 빌드하기

1. Android Studio(최신 Ladybug 이상 권장)를 실행합니다.
2. **File → Open**으로 이 프로젝트 폴더(`study-guard-android`)를 엽니다.
3. Gradle 동기화가 끝나면 상단에서 실행 기기(USB 디버깅이 켜진 안드로이드 폰)를 선택합니다.
4. **Run ▶** 버튼을 누르면 폰에 설치되고 실행됩니다.

또는 터미널에서:

```bash
./gradlew assembleDebug
# 결과물: app/build/outputs/apk/debug/app-debug.apk
```

- JDK 17이 필요합니다.
- `gradlew` / `gradle/wrapper/gradle-wrapper.jar`(Gradle 8.9), Android Gradle Plugin 8.7.3, Kotlin 2.0.21 설정이 포함되어 있습니다.

## GitHub Actions로 APK 받기 (Android Studio 없이)

1. GitHub에 새 저장소를 만들고 이 프로젝트를 push합니다.

   ```bash
   git init
   git add .
   git commit -m "공부 감시자 안드로이드 앱"
   git branch -M main
   git remote add origin https://github.com/<아이디>/<저장소>.git
   git push -u origin main
   ```

2. push하면 `.github/workflows/build-apk.yml` 워크플로가 자동으로 실행됩니다.
   (Actions 탭에서 **Build Debug APK** → 최신 실행을 눌러 진행 상황을 볼 수 있어요.)
3. 빌드가 끝나면 실행 페이지 아래 **Artifacts** 영역에서 **study-guard-debug-apk**를 눌러 ZIP을 받습니다.
4. ZIP 안의 `app-debug.apk`를 안드로이드 폰으로 옮겨 설치합니다.
   - 폰에서 "출처를 알 수 없는 앱 설치"를 허용해야 할 수 있습니다.
   - 문서·사진 열기로 APK를 설치하거나, PC에서 `adb install app-debug.apk`를 실행해도 됩니다.

수동 실행: GitHub 저장소의 **Actions → Build Debug APK → Run workflow**.

## 프로젝트 구조

```
study-guard-android/
├─ .github/workflows/build-apk.yml   # push 시 debug APK 빌드 + Artifact 업로드
├─ build.gradle.kts / settings.gradle.kts / gradle.properties
├─ gradlew, gradlew.bat, gradle/wrapper/…
└─ app/
   ├─ build.gradle.kts
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ java/com/studyguard/app/
      │  ├─ MainActivity.kt          # 권한, 시작/중지, 오늘 현황, 테스트 버튼
      │  ├─ GuardActivity.kt         # 랜덤 짤 1장 풀스크린 + 3단계 확인 + 공부 내용 입력
      │  ├─ AppMonitorService.kt     # Foreground Service 사용 시간 추적
      │  ├─ UsageRepository.kt       # UsageStatsManager 오늘 사용 시간 계산
      │  ├─ GuardConfig.kt           # 감시 대상, 제한 시간, 상수
      │  ├─ StudyTextValidator.kt    # 공부 내용 검증
      │  ├─ StudyLogStore.kt         # 공부/딴짓 방어 기록 저장
      │  ├─ Formats.kt               # 시간 표시 포맷
      │  └─ BootReceiver.kt          # 재부팅 후 감시 재시작
      └─ res/
         ├─ drawable/meme_01.jpg ~ meme_17.jpg   # 짤 17장
         ├─ drawable/*.xml                       # 배경/버튼/아이콘
         ├─ layout/activity_main.xml, activity_guard.xml, item_*.xml
         └─ values/colors.xml, strings.xml, themes.xml
```

## 동작 참고 / 주의사항

- **사용 시간 계산**: `UsageStatsManager.queryEvents(오늘 0시 ~ 현재)`로 앱이 포그라운드에 있던 구간을 합산합니다. 현재 사용 중인 시간도 실시간으로 반영되며, 자정이 지나면 자동으로 0부터 다시 셉니다.
- **연속 사용**: 감시 대상 앱에서 다른 감시 대상 앱으로 넘어가도 "연속"으로 봅니다. 홈 화면·다른 앱으로 나가거나 화면이 꺼지면 연속 시간이 초기화됩니다.
- **홈 버튼으로 빠져나가기**: 짤 폭격 화면에서 홈 버튼을 누르면 화면은 닫히지만 딴짓 방어로 기록되고, 다시 감시 대상 앱을 쓰면 기준 초과 시 즉시 다시 발동합니다(하루 60분 초과 상태 등).
- **제조사 정책**: 일부 제조사는 백그라운드 앱의 화면 띄우기나 서비스를 강하게 제한합니다. "다른 앱 위에 표시" 권한과 배터리 최적화 예외를 꼭 켜 주세요.
- **APK 서명(고정 키)**: 로컬 빌드와 GitHub Actions 빌드 모두 같은 고정 키스토어로 서명되므로, 새 버전 APK를 기존 앱 위에 덮어쓰기 업데이트할 수 있습니다. 서명 키는 저장소 밖(예: `/workspace/.keys/study-guard-signing.jks`)에 보관하며 저장소에는 절대 커밋하지 않습니다(`.gitignore`에 `*.jks`, `*.keystore`, `keystore.properties` 포함).
  - 로컬 빌드: 프로젝트 루트에 `keystore.properties`(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`)를 두거나 환경변수 `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`를 지정하면 `./gradlew assembleDebug`에 고정 서명이 적용됩니다.
  - GitHub Actions: 저장소 Secrets의 `SIGNING_KEY_BASE64`(키스토어 파일 base64), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`를 빌드 전에 복원해 같은 키로 서명합니다. Secrets가 없으면 기본 debug 서명으로 빌드됩니다.
- **미리보기용 웹 버전**: `../mini-apps/study-guard/`의 HTML 미니앱은 그대로 남아 있으며 이 안드로이드 앱과 별개입니다.
