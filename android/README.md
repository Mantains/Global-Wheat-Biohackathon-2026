# Build WheatField

[Contributing](CONTRIBUTING.md) · [Field guide](docs/field-guide.md) · [Architecture](docs/architecture.md) · [Version history](CHANGELOG.md) · [Releases](docs/releases.md) · [Working agreements](../AGENTS.md)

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

Look for `library=passed`. The custom runner uses an in-memory database and scratch preferences. It exercises schema migration, record operations and upload policy. It does not test the camera, physical connectivity or live inference. For manual checks turn off automatic uploads before capture and use approved samples only.

For the optional album test on Android 10 or later, run the following after installing both APKs.

```sh
adb shell am instrument -w -e gallery true org.globalwheat.field.test/org.globalwheat.field.LibraryChecks
```

Look for both `gallery=passed` and `library=passed`. The test writes a synthetic image via FileProvider, publishes it in Pictures/WheatField, checks a Fast-to-High rebuild, SAM geometry, batch rollback and original integrity after record deletion before removing its own gallery entry. No analysis job is scheduled. Separately check the camera app on the target device. Cancel once and confirm no new entry appears, then accept one photo and check the album and the selected session.

On Android 10 or later, pass `-e settings true` to the instrumentation command to check screen sharing. This opens Settings, verifies that only the key editor blocks capture, applies a synthetic value and cancels Settings without saving. Look for `settings=passed`.

Field sampling uses a synthetic rotated JPEG and an in-memory database in the device checks. Look for `fieldSampling=passed`. The test interrupts a simulated child prediction, resumes the same analysis and checks the exported crop offsets, saved plot, and per-spike counts. The optional Settings check also opens the actual photo preflight, changes its region and skips the synthetic photo. See the [field sampling design](docs/field-sampling.md).
