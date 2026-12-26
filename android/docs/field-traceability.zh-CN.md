# 将田间照片追溯到小区

[English](field-traceability.md)

WheatVision 会随每次采集保留原始试验、采集批次和小区信息。操作步骤见[田间操作指南](field-guide.zh-CN.md)，相应列名见[导出参考](export-reference.zh-CN.md)。

## 随照片保留的信息

| 层级 | 标识和田间信息 | 记录的位置 |
| --- | --- | --- |
| 项目或试验 | 将团队的试验编号和显示名称一并保存。团队没有编号时，可以采用应用建议的编号或自行修改。 | 试验地点的名称或参考点。 |
| 采集批次 | 为每次采集设定独立编号，并关联项目。周二再次到访时仍能查到周一的观察记录。 | 本次采集的田块或区域。继承项目位置时标明来源。 |
| 小区 | 将 `001` 等编号作为文本保存。保留已有的田间布局信息，包括区组、行、列和处理。两次到访可以关联同一实体小区。 | 小区标牌编号，以及可用的测绘位置或手工输入的位置。行走路线用于记录采样顺序。 |
| 图像 | 为每次采集分配独立标识，并导出所属小区、田间位置、拍摄时间和观察备注。每次分析均关联到该次采集。 | 分开记录拍摄对象所属的位置与相机所在位置。记录各点的来源，有精度信息时一并保存。 |

例如，研究人员可以在实验室拍摄一支离体麦穗。田间位置关联麦穗生长的小区，相机定位可以在实验室。从相册导入时，使用原图中可用的元数据。未知的拍摄时间或位置留空，导入时间单独记录。坐标使用有明确列名的 WGS84 十进制度纬度和经度。GeoJSON 点的顺序为 `[longitude, latitude]`。[BrAPI 图像](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/Images) · [GeoJSON 坐标](https://www.rfc-editor.org/rfc/rfc7946#section-4)

## 田间采集操作

1. **设置采样路线。** 在**采集**中导入按行走顺序排列的 CSV，或用**创建小区**生成连续编号的路线。应用前先预览顺序。示例 CSV 包含 3 个区组，每个区组有 300 个小区，每个小区目标为 3 张照片。在**查看田间设计 → 查找**中，用完整 ID 或田间标牌编号定位小区。Field Book 创建条目时还支持指定起始角、行进方向和路线模式。[Field Book 田间指南](https://github.com/PhenoApps/Field-Book/blob/main/docs/fields.md) · [Field Book 创建田间设计的源代码](https://github.com/PhenoApps/Field-Book/blob/cd1cb478af18b1694f1a3ff060aaa7602c98b10d/app/src/main/java/com/fieldbook/tracker/viewmodels/FieldCreatorViewModel.kt)
2. **跟踪各小区已保存的照片。** 采集页显示类似“小区 001 · 2/3 张照片”的进度。照片保存成功后才增加计数。取消裁剪、重试上传或再次分析同一张照片均不会增加采集数。点当前小区按钮，再点**选择小区**，即可返回某个小区补拍。
3. **记录观察人员所见。** 在**照片预检**中填写**照片备注**。打开**采集详情**可查看备注、拍摄时间以及相机和田间位置各自的来源。田间位置按照片、小区、采集批次、项目的顺序取首个可用值。
4. **把导出的分析追溯到采集。** JPEG 文件名包含易读的试验、批次和小区编号，另有拍摄序号。通过**资料库 → 导出整个项目**保存 ZIP 和同内容的文件夹。使用 `field_design.csv` 纳入尚未拍照的小区，使用 `records.csv` 查找图像路径与采集元数据，使用 `manifest.json` 查看每个模型步骤。在同一份导出中使用 `record_id` 关联分析表，用永久 `image_id` 归并同一次采集的重复分析。移动记录或重复分析后，照片仍保留 `EXP1-S1-P01-#1` 这样的标签。如果原编号范围内的记录全部删除，日后可再次使用该标签，新照片具有不同的 `image_id`。

## 社区实践与应用范围

| 参考 | WheatVision 可借鉴的做法 | 正式交换数据所需的工作 |
| --- | --- | --- |
| MIAPPE | 描述研究、种质材料、试验因素、观测单元和观测变量。若测量单位是实体小区，可将小区对应到观测单元。采集批次提供时间及采集背景。[MIAPPE 概览](https://www.miappe.org/overview/) | 和研究负责人共同填写试验检查表。标明材料，并为每个正式变量明确性状、方法和量表。 |
| BrAPI v2.1 | 将图像关联到观测单元。单独记录小区布局或几何形状、相机位置、图像时间戳和文件名。[观测单元](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/ObservationUnits) · [图像](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/Images) | 约定接收系统中的研究 ID 和单元 ID，实现数据交换，并在接收端验证。 |

这里列出的是字段对应关系与设计参考。要确认符合 MIAPPE 的完整要求或可与 BrAPI 系统互操作，需要分别完成相应验证。
