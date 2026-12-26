# Build WheatVision

English · [简体中文](README.zh-CN.md)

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

On Android 10 or later, run the full device checks with a test phone unlocked.

```sh
adb shell am instrument -w -e gallery true -e settings true org.globalwheat.field.test/org.globalwheat.field.LibraryChecks
```

Look for `library=passed`, `trace=passed`, `fieldSampling=passed`, `folderExport=passed`, `gallery=passed` and `settings=passed`, followed by `INSTRUMENTATION_CODE: -1`. The runner reports a failure in the instrumentation output even when the shell command exits successfully.

The checks exercise the crop screen, protect the key editor during screen sharing, verify the project ZIP and matching directory, and inspect a saved peduncle mask independently of the spikelet count. Field tests save and import the 900-plot sample, then pinch, pan and select plots in a separate 12,000-plot layout. Another test resumes an interrupted per-spike analysis and checks the exported crop offsets. See the [field sampling guide](docs/field-sampling.md) and [export reference](docs/export-reference.md).
