# Android release procedure

[简体中文](releases.zh-CN.md)

The integration branch is `android/wheatfield`. [version.properties](../version.properties) supplies the manifest, Settings and debug artifact name. [CHANGELOG.md](../CHANGELOG.md) records field-facing changes and historical source commits. Android build codes are independent of SQLite schema versions.

1. During development, add user-facing changes under **Unreleased** in [CHANGELOG.md](../CHANGELOG.md) and **未发布** in the [Simplified Chinese changelog](../CHANGELOG.zh-CN.md). Do not increment the version for each PR.
2. For a build going to testers, choose `MAJOR.MINOR.PATCH`. Increment major for breaking user data or export contracts, minor for backward-compatible features and patch for fixes or maintenance. Increase the integer build code even for a rebuilt distribution. Never reuse a released pair.
3. Update both properties and move the unreleased entries in both changelogs under the new version. Keep older versions intact. In `CHANGELOG.md` preserve the heading format `## 1.6.2 (build 10)` and the exact spelling `## Unreleased`. Gradle checks the latest English release heading, version name uniqueness and increasing build codes.
4. Run the [quick start](../README.md) checks from a clean checkout. Use a test device to verify an upgrade, queue recovery, offline Review and a sample export. Record the device, test results and outstanding risks. Do not distribute a debug build as a production release.
5. After review, tag the exact integration commit as `android-v<versionName>`. Verify it against the build metadata. Publish only the intended tag and approved artifact with a SHA-256 checksum. Never move a published tag. A local tag becomes visible to collaborators only after publication.
6. Retain the previous known-good artifact and signing identity outside Git. If a regression affects records, pause distribution and preserve the device data. Ship a corrected build with a higher code. Verify schema compatibility before reusing earlier code.

To inspect an old build without changing the working tree, use `git show <commit>:android/app/build.gradle` for versions through 1.6.1 and `git show <commit>:android/version.properties` for later builds. Historical Android development builds have no guarantee of production signing or byte-for-byte reproducibility.
