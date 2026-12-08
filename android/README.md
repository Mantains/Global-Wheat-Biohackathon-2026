# 穗田 WheatField

Android 9 及以上的田间采集客户端。模型运行在 [Global Wheat 网关](https://github.com/UTokyo-FieldPhenomics-Lab/gwhs-biohackathon-api-gateway)，手机负责采集、队列、结果可视化和导出。

## 使用

1. 点击页首项目名，新建或切换项目。建议每个地块或采集批次建一个项目，记录备注填写品种、样方号或处理条件。
2. 点击「拍照采集」调用系统相机，或「从相册选择」批量导入。Android ImageDecoder 按方向解码，等比限制长边到 1008 px，小图不放大，转为 sRGB JPEG（质量 93）。应用保存的是提交给模型的照片，不保留相机全尺寸原件或原 EXIF。若需要原片，请先用系统相机拍摄再从相册导入。
3. 在「设置」填写团队密钥。未配置时可离线采集。配置后所有项目联网自动上传，暂停作用于全部项目，进行中的请求会继续完成。密钥用 Android Keystore 的 AES-GCM 加密，清除密钥会停止后续请求。请仅提交允许上传的图像。
4. 「上传队列」显示当前项目待处理、分析中和失败记录。点入记录可查看错误、重试、写备注或删除。已完成的记录支持双指缩放、拖动、独立开关掩膜、边框和分数。网关未提供的图层不绘制。
5. 「项目统计」按照片累计检测数，柱形图显示最近 30 张已完成记录。零检出计入均值。重叠照片可能重复计数，混用模型时请按导出文件中的 model 分组比较。
6. 「导出 ZIP」选择保存位置。导出是点击时的项目快照，待处理照片也会包括在内。应用关闭系统备份，卸载或清除应用数据前请导出。

## 接口与限制

每张记录固定采集时的模型。向 `https://api.global-wheat.com/models/{model}/predict/upload` 发送 multipart 字段 `file`，以 `X-API-Key` 认证，提示词为 `wheat head`。

- 默认 [SPROUT 2](https://docs.global-wheat.com/models/sprout/) 使用 `sprout2-instance`，最多 31 个实例。密植场景宜缩小拍摄范围，避免依靠接近上限的总数推断密度。
- 可选 [SAM 3.1](https://docs.global-wheat.com/models/sam3.1-meta/) 使用 `sam3.1-meta`，imgsz 为 1008，confidence_threshold 为 0.31。返回零个对象也属于成功。不同模型的分数不能直接比较。
- SQLite 保存项目与记录，文件保存在应用私有目录。WorkManager 串行处理联网任务，临时网络错误、408、429 和 5xx 使用指数退避，初始等待 30 秒，最多自动重试 3 次。401 或 403 暂停队列，更新密钥后恢复。手机厂商的省电限制可能延迟后台任务。

## 数据格式

| ZIP 内容 | 含义 |
| --- | --- |
| records.csv | 项目、记录 ID、加入时间（UTC）、备注、模型、状态、照片宽高、检出数、错误 |
| objects.csv | 记录 ID、实例索引、x、y、宽高、分数和面积，缺失值留空 |
| photos/{id}.jpg | 经过方向、尺寸和格式处理的上传图像 |
| photos/{id}.json | 已完成记录的原始网关响应，含 COCO 压缩 RLE |

像素坐标以 JPG 左上角为原点。bbox 为 [x,y,width,height]，RLE size 为 [height,width]，按列解码。CSV 将可能触发电子表格公式的项目名和备注加前导单引号。导出文件含照片和备注，不含团队密钥。

## 本地构建

使用 JDK 17、Android SDK Platform 35、Build Tools 35.0.0 和 platform-tools。配置 ANDROID_HOME 或 local.properties 中的 sdk.dir。可直接用 Android Studio 打开此目录，也可以执行以下命令。

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

测试覆盖 COCO RLE 的列顺序和有符号差分、异常尺寸、空响应、端点白名单和 ZIP 内容。调试签名用于开发和现场测试，公开发行前请使用自己的发布签名。不要在仓库中放入密钥、签名文件、采集图像或导出包。
