# 参与 WheatVision 开发

[English](CONTRIBUTING.md)

请先阅读[项目协作约定](../AGENTS.zh-CN.md)、[田间工作流程](docs/field-guide.zh-CN.md)和[构建检查说明](README.zh-CN.md)。议题、审查意见和代码统一使用英语。通话中作出的决定应记录在议题中，方便不同时区的协作者跟进。

## 第一次贡献

1. 使用 [Android 议题模板](../.github/ISSUE_TEMPLATE/android.md)创建 GitHub 议题。说明一项田间任务、一个可验证的预期结果，以及一个应避免的故障。确定一位负责人和另一位负责验证结果的协作者。
2. 从 Android 集成分支创建短期分支。在 Git 仓库根目录运行以下命令。

   ```sh
   git fetch origin
   git switch -c feat/processing-preview origin/android/wheatfield
   git config core.hooksPath .githooks
   ```

3. 并行开发前先约定接口。以图像尺寸预览为例，界面开发者可使用 `ImageSettings.fit`，测试人员可检查横图、竖图和小图的处理结果。两项工作都无需修改网关。
4. 每次提交聚焦一项改动，并包含相关测试和文档。运行 [Android 检查](README.zh-CN.md)和 `git diff --check`。准备分享时，运行 `git push -u origin HEAD`。没有仓库写入权限的贡献者可以推送到自己的 Fork。
5. 向 **android/wheatfield** 提交 PR。使用[审查模板](../.github/PULL_REQUEST_TEMPLATE.md)，关联对应议题，并附上使用合成数据得到的验证材料。未经许可的田间照片和密钥须留在 GitHub 之外。截图应隐藏设备上的文件路径。
6. 请一位队友复现验收用例。处理反馈，并检查 Android 工作流程。维护者合并已通过审查的改动，再按[发布流程](docs/releases.zh-CN.md)操作。自动构建通过后，仍需有人在手机上验证工作流程。

## 建议的审查分工

团队成员可以轮流承担这些职责。小团队中，同一人可以负责多个范围。

| 改动范围 | 贡献者职责 | 审查所需的验证材料 |
| --- | --- | --- |
| 田间工作流程和界面 | 与田间研究人员一起明确任务，提供清楚易用的控件 | 中英文、窄屏、取消操作和离线行为 |
| 图像预处理 | 维护 `ImageSettings`、`ImageProcessor` 和 `ImageGeometry` | 预期尺寸、JPEG 质量、示例坐标和内存限制 |
| 数据和隐私 | 维护 `Store`、`OriginalLink`、`PhotoIntake` 和 `Export` | 带已有数据的升级、源图缺失、回滚、记录完整性和脱敏导出 |
| 网关协议 | 与 API 团队协调请求和响应的改动 | 合成测试数据、预期单位、空结果和向后兼容性 |
| 集成 | 审查跨模块改动，为通过测试的构建指定版本 | 通过 CI、设备实测结果、版本记录和恢复方案 |

一次发布的数据库结构或版本改动由同一人负责集成。涉及多个范围时，先约定示例输入和输出。互不相关的界面、存储和模型改动应分别提交 PR。将团队接受的取舍记录在[架构文档](docs/architecture.zh-CN.md)中。

## 验收用例

关闭自动上传后，田间用户以“快速”模式导入一张 2016 × 1344 的 JPEG。待上传的副本尺寸为 1008 × 672。改用“高分辨率”并将长边上限设为 3072 像素，重新生成的副本应恢复到 2016 × 1344。坐标为 (100, 200) 的 SAM 点应移至 (200, 400)。保留原照片 ID、批次和队列状态。如果批量重新生成前源图被替换，所有已有副本都应完整保留。使用合成数据进行此项检查。
