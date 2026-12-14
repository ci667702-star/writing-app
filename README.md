# Personal Writing Studio

Markdown으로 소설·에세이를 쓰고, 챕터로 정리하고, PDF로 만들 수 있는 안드로이드 글쓰기 앱입니다.
서버 없이 기기 안에서만 동작합니다.

**사용법은 앱 안의 `설정 → 도움말`에 있습니다.**

## 요구 사항

- 실행: Android 9 (API 28) 이상
- 빌드: JDK 17 이상 (21 권장), Android SDK Platform **37.2** (`platforms;android-37.2`)
  - Android Studio를 쓰면 SDK Manager에서 설치할 수 있습니다.
  - 명령줄: `sdkmanager "platforms;android-37.2"`

## 빌드

Android Studio에서 이 폴더를 열고 ▶ Run 하면 연결된 기기에 바로 설치됩니다.

명령줄로 빌드할 때는 `ANDROID_HOME` 환경 변수나 `local.properties`의 `sdk.dir`로 SDK 위치를 알려 주세요.

```bash
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk (약 6.5MB)
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # 단위 테스트
```

Windows에서는 `gradlew.bat`을 사용합니다.

## 설치

- USB 디버깅이 켜진 기기: `adb install -r app/build/outputs/apk/release/app-release.apk`
- 또는 APK 파일을 휴대폰으로 옮겨 열기 (출처를 알 수 없는 앱 설치 허용 필요)

릴리스 APK는 개인 설치용이라 디버그 키로 서명됩니다.
다른 키로 서명한 APK로 바꾸려면 기존 앱을 지워야 하고, 그러면 앱 안의 글도 함께 지워집니다.
바꾸기 전에 반드시 `설정 → 백업 및 복원`에서 백업 파일을 저장해 두세요.

## 웹앱 (아이폰·아이패드용)

`web/` 폴더는 같은 기능의 웹앱(PWA)입니다. 백업 파일 형식이 같아서 안드로이드 앱과 서로 옮길 수 있습니다.

```bash
cd web
npm install
npm run dev        # http://localhost:5173 에서 실행
npm test           # 단위 테스트
npm run build      # web/dist 에 배포용 파일 생성
```

Node.js 22.12 이상(또는 20.19 이상)이 필요합니다.

### 아이폰에 설치

1. `web/dist` 폴더를 **HTTPS** 주소로 올립니다 (GitHub Pages, Cloudflare Pages, Netlify 등).
   하위 경로(`https://아이디.github.io/저장소/`)에 올려도 동작합니다.
2. 아이폰 **Safari**로 그 주소를 엽니다.
3. 공유 버튼 → **홈 화면에 추가**.

홈 화면에서 열면 앱처럼 전체 화면으로 실행되고, 처음 한 번 연 뒤에는 인터넷 없이도 동작합니다.
글은 그 기기의 브라우저 저장소에만 있으므로, `설정 → 백업 및 복원`으로 가끔 백업 파일을 저장해 두세요.
