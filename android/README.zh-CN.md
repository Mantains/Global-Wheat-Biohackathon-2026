# 构建 WheatVision

[English](README.md) · 简体中文

[协作指南](CONTRIBUTING.zh-CN.md) · [田间使用手册](docs/field-guide.zh-CN.md) · [架构说明](docs/architecture.zh-CN.md) · [版本历史](CHANGELOG.zh-CN.md) · [发布流程](docs/releases.zh-CN.md) · [项目工作约定](../AGENTS.zh-CN.md)

## 首次构建

检出 `android/wheatfield` 分支。安装 JDK 17、Android SDK Platform 35、Build Tools 35.0.0 和 platform-tools。设置 `ANDROID_HOME`，或在 `android/local.properties` 中填写 `sdk.dir`。使用仓库自带的 Gradle Wrapper。首次构建会下载依赖。下列构建检查可以在开发机上离线运行，前提是所需依赖已经缓存；无需团队密钥或真机。

在仓库根目录运行以下命令。

```sh
git config core.hooksPath .githooks
cd android
./gradlew :app:verifyVersion :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest :app:stageDebug
```

Windows 使用 `gradlew.bat`。用 Android Studio 打开 `android/` 目录。带版本号的调试 APK 位于 `app/build/distributions/`，单元测试报告位于 `app/build/reports/tests/testDebugUnitTest/`，lint 报告位于 `app/build/reports/lint-results-debug.html`。

## 设备验证

使用 Android 9（API 28）或更新系统的专用模拟器或测试手机。覆盖安装需要与原应用相同的签名，先备份田间数据。签名不同时应改用另一台设备。

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w org.globalwheat.field.test/org.globalwheat.field.LibraryChecks
```

检查输出中是否有 `library=passed`。测试使用内存数据库和临时偏好设置，验证数据库迁移、记录操作和上传策略。实际相机、现场网络和在线推理需另行验证。手动测试时先关闭自动上传，并使用已获准上传的样本。

在 Android 10 或更新版本上，安装上述两个 APK 后可单独测试相册流程。

```sh
adb shell am instrument -w -e gallery true org.globalwheat.field.test/org.globalwheat.field.LibraryChecks
```

应同时看到 `gallery=passed` 和 `library=passed`。测试通过 FileProvider 写入合成图，保存到 `Pictures/WheatField`，验证从快速模式切换至高分辨率、SAM 坐标变换、批量操作回滚，以及删除记录后原图仍完整。结束时清理测试相册条目，全程使用本地数据。用目标手机的相机再实测两次，第一次取消拍照并确认相册未新增照片，第二次接受照片并检查相册和所选采集批次。

在 Android 10 或更新版本上解锁测试手机后，可运行完整设备检查。

```sh
adb shell am instrument -w -e gallery true -e settings true org.globalwheat.field.test/org.globalwheat.field.LibraryChecks
```

核对输出中有 `library=passed`、`trace=passed`、`fieldSampling=passed`、`folderExport=passed`、`gallery=passed`、`settings=passed`，最后为 `INSTRUMENTATION_CODE: -1`。即使 shell 命令成功退出，测试仍可能在输出中报告失败。

检查覆盖裁剪页、共享屏幕时的密钥保护、项目 ZIP 与同名目录，以及在小穗计数之外单独复核穗下节（peduncle）掩膜。田间测试会保存并导入 900 个小区的示例，再在另一份 12,000 个小区的布局中缩放、拖动和点选。逐穗分析测试还会恢复中断的任务，检查导出的裁剪偏移量。[田间采样指南](docs/field-sampling.zh-CN.md) · [导出数据字典](docs/export-reference.zh-CN.md)
