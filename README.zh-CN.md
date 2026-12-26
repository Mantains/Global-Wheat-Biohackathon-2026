# WheatVision · 全球小麦 BioHackathon

[English](README.md) · 简体中文

WheatVision 是用于田间小麦表型采集的 Android 应用。研究人员可以离线按小区采集照片，联网后将选定的分析任务提交到团队网关，在手机上查看已保存的掩膜和计数，并导出照片、结果和元数据。

[下载 Android 测试版 APK](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/releases) · 在 **设置** 顶部核对版本。1.18.0 起，空批次可从 **采集 → 预览示例小区地图** 直接体验。已有设计请点 **小区地图**。

**Android 集成分支** · `android/wheatfield` · [版本历史](android/CHANGELOG.zh-CN.md) · [当前构建版本](android/version.properties)

| 我想做什么 | 从哪里开始 |
| --- | --- |
| 采集照片、复核结果或导出项目 | [田间使用手册](android/docs/field-guide.zh-CN.md) |
| 设置采样路线或试用含 300 份材料的示例 | [田间采样](android/docs/field-sampling.zh-CN.md) · [示例 CSV](android/app/src/main/assets/field-design.csv) |
| 把导出的照片、小区和检测结果关联起来 | [导出数据字典](android/docs/export-reference.zh-CN.md) · [田间数据追溯](android/docs/field-traceability.zh-CN.md) |
| 构建应用或运行测试 | [Android 开发快速入门](android/README.zh-CN.md) |
| 加入 Android 项目开发 | [协作指南](android/CONTRIBUTING.zh-CN.md) |
| 规划任务或评审改动 | [项目目标与工作约定](AGENTS.zh-CN.md) |
| 了解数据流和故障处理 | [架构说明](android/docs/architecture.zh-CN.md) |
| 准备交付 Android 版本 | [发布流程](android/docs/releases.zh-CN.md) |
| 使用活动原有的开发环境 | [Renku 与 Python 示例](docs/renku.md) · [活动贡献指南](docs/CONTRIBUTING.md) |

Android 客户端代码在 `android/`，与活动原有的 Renku 环境和 Python 示例共用此仓库。合作者单独维护推理网关。团队密钥和私有田间数据应保存在本地，不得写入 issue、提交或测试样例。[网关仓库](https://github.com/UTokyo-FieldPhenomics-Lab/gwhs-biohackathon-api-gateway)
