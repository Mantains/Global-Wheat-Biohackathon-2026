# Build WheatField

[Field guide](docs/field-guide.md) · [Architecture](docs/architecture.md) · [Version history](CHANGELOG.md) · [Releases](docs/releases.md) · [Working agreements](../AGENTS.md)

## First checkout

Use the `android/wheatfield` branch. Install JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and platform-tools. Set `ANDROID_HOME` or put `sdk.dir` in `android/local.properties`. Use the Gradle Wrapper. The first build downloads dependencies. The checks run without a team key, a device or access to the inference service.

From the Git root, run

```sh
git config core.hooksPath .githooks
cd android
./gradlew :app:verifyVersion :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest :app:stageDebug
```

On Windows use `gradlew.bat`. Open the `android/` directory in Android Studio. Find the versioned debug APK under `app/build/distributions/`, unit test reports under `app/build/reports/tests/testDebugUnitTest/` and lint results in `app/build/reports/lint-results-debug.html`.

## Device checks

Use a dedicated emulator or test phone on Android 9 (API 28) or later. Installing over a prior version requires its signing key. Keep field data backed up. If signatures differ, use a separate device.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w org.globalwheat.field.test/org.globalwheat.field.LibraryChecks
```

Look for `library=passed`. The custom runner uses an in-memory database and scratch preferences. It exercises record operations and upload policy. It does not test the camera, physical connectivity or live inference. For manual checks turn off automatic uploads before capture and use approved samples only.
