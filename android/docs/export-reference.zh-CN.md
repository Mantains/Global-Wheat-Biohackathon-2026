# 阅读 WheatVision 项目导出文件

[English](export-reference.md)

选择 **资料库 → 导出整个项目**，然后在 Android 文件选择器中选择一个可写的目标文件夹。WheatVision 会在其中生成同名的 ZIP 压缩包和文件夹，例如 `WheatField_Trial-A_20261210-153000.zip` 和 `WheatField_Trial-A_20261210-153000/`。打开文件夹即可查看 CSV、照片和分析结果。分享 ZIP 可一次发送同一批文件。请预留两份文件所需的空间。如果任一名称已存在，WheatVision 会给两者加上相同的后缀，例如 ` (2)`。如果应用提示导出未完成，请先检查目标文件夹中是否有残留文件，再重试。

资料库中的导出按钮会显示项目中的照片数和分析次数，同一张照片只计一次。每次导出包含当前归档在项目中的所有记录，包括等待、失败和重复运行的分析。先打开 `records.csv`，再按 `image_path` 找到对应图片。要比较预测结果，请选定一次已完成的分析，再按记录 ID 关联相应的结果表。

下表中的路径均相对于 ZIP 或同名文件夹的根目录。照片文件名便于在田间辨认。请按 `image_path` 精确定位 JPEG，并用永久标识 `image_id` 关联同一张照片的多次分析。较早的试验 ID 或采集批次代码可能带有自动生成的后缀。显示的采集标签省略应用能识别的自动生成后缀，`capture_experiment_id` 和 `capture_session_code` 保留完整值。

## 文件及其关系

| 相对路径 | 何时包含 | 内容 |
| --- | --- | --- |
| `manifest.json` | 始终包含 | 导出格式版本、项目汇总、单位、表清单，以及每次分析的模型步骤和结果路径索引。 |
| `field_design.csv` | 每次项目导出 | 当前采样计划和累计采集数。没有采样计划的采集批次仍有一行，小区字段为空。 |
| `records.csv` | 始终包含 | 每条记录一行，包含仅采集照片和每次重复分析。空项目只有表头。 |
| `objects.csv` | 始终包含 | 已完成分析的主响应中，每个目标一行。类别掩膜也可能作为一个目标。 |
| `photos/<image name>.jpg` | 每条记录 | 已校正方向、裁剪并调整尺寸的 JPEG。重复分析通常在文件名中增加 `_run-<id>`。如果预定文件名冲突，相关文件使用 `_photo-<record_id>` 后缀。可用的拍摄时间和相机 GPS 会写入 EXIF。源图像可能仍保存在手机相册中。 |
| `photos/<id>.json` | 已完成的记录，以及已保存响应的单模型记录 | 网关主响应，包含可用的目标掩膜、警告以及计数、特征或答案等模型字段。对于组合流程，此文件保存主模型的响应。 |
| `gwhs_spikelets.csv` 和 `profiles/<id>/{structure,symptom,summary}.json` | GWHS 综合分析 | CSV 数据行和本地摘要在分析完成后生成。中断的分析也会导出已保存的各步原始响应。 |
| `spikelets.csv` 和 `profiles/<id>/{spikelets,development,health,symptoms,spots,peduncle,heads,terminal,summary}.json` | SPROUT 综合分析 | 八个有名称的原始响应和本地摘要。每个已有的原始响应都会导出，CSV 数据行和摘要在分析完成后生成。 |
| `spikes.csv`、`spikelet_instances.csv`、`spike-runs/<id>/detector.json` 及同一子目录中的 `spike-<spike_id>.json` | 逐穗小穗计数 | 已保存的整图麦穗检测响应和各个已完成的逐穗响应。中断的分析也可能已有可导出的数据行。 |

项目中只要有某种流程的记录，就会导出该流程的 CSV，即使只有表头。单独运行 GWHS 结构或症状模型时，结果写入通用的目标表和主响应 JSON。

**用 `record_id` 关联分析表与各结果表。** 旧字段名依然可用。`records.csv` 中的 `id` 标识本应用数据库中的一次分析，在目标表和性状表中也称为 `photo_id`。逐穗表使用 `record_id`。同一次采集的所有分析共享永久标识 `image_id`。统计不同 `image_id` 的数量即可得到导出中涉及的照片数。`plot_uid` 关联原试验和采集批次中的小区计划。记录移动后，原小区可能位于本次导出的项目之外。只关联非空的小区标识。合并多部手机的导出时，请同时用源数据库或导出批次区分数值记录 ID。

## CSV 字段说明

所有表均为逗号分隔的 UTF-8 文本。`records.csv` 开头带有 UTF-8 字节顺序标记（BOM）。请使用能解析带引号字段的 CSV 工具，以便正确读取备注中的逗号和换行。在电子表格中应按**文本**导入 ID、代码和小区编号，保留前导零。导出会在可能被当作公式执行的文本前加半角单引号，例如 `=1+1`。坐标和评分等数值字段仍为数字。

### field_design.csv

| 字段 | 含义 |
| --- | --- |
| `experiment_id`, `project`, `session_code`, `session` | 当前对外使用的试验 ID、项目显示名称、采集批次代码和采集批次显示名称。 |
| `walking_order`, `plot_id`, `plot_number`, `plot_uid` | 从 1 开始的采样路线序号、小区标识、显示编号，以及由试验、采集批次和小区组成的标识。 |
| `target_images`, `captured_images` | 计划照片数及该小区已成功采集的照片数。重复分析不增加采集数。删除或移动照片会保留小区的采样历史，因此 ZIP 中的去重照片数可能小于累计采集数。 |
| `block`, `plot_metadata_json` | 单独列出的区组，以及小区属性。用户提供的区组、行、处理和品种等字段也会保留在属性中。 |
| `project_latitude`, `project_longitude`, `session_latitude`, `session_longitude`, `plot_latitude`, `plot_longitude` | 各层级明确设置的参考坐标，使用 WGS84 十进制度。 |
| `field_latitude`, `field_longitude`, `field_location_level` | 生效的计划田间位置及其来源层级（小区、采集批次或项目）。 |

### records.csv

| 字段 | 含义 |
| --- | --- |
| `id`（也称 `record_id`）, `capture_id`, `image_id` | 本地分析记录 ID、原始采集记录的本地 ID、永久图像标识。原始采集记录可能已经删除。 |
| `capture_sequence`, `capture_label` | 在原试验、采集批次和小区范围内分配的采集序号，以及便于辨认的田间标签。标签适合抄录到纸质采样表，永久图像标识用于关联数据。 |
| `project`, `experiment_id`, `session`, `session_id`, `session_code` | 当前项目名称和对外试验 ID，以及当前采集批次名称、本地数值 ID 和对外代码。 |
| `capture_experiment_id`, `capture_session_code`, `plot_id`, `plot_number`, `plot_uid`, `plot_metadata_json`, `block`, `context_origin` | 采集时的上下文和小区属性，记录归档位置变更时仍保留。`context_origin` 区分采集时保存的信息和升级时补录的信息。 |
| `capture_note`, `note` | 采集时的备注快照和当前记录中可编辑的备注。 |
| `captured_utc`, `capture_time_source`, `source_local_time`, `added_utc`, `analyzed_utc` | 已知的拍摄时间、其来源、原始 EXIF 本地时间、记录添加时间和分析完成时间。UTC 字段采用 ISO 8601 格式。EXIF 本地时间可能没有已知时区。 |
| `image_latitude`, `image_longitude`, `image_location_source`, `image_location_accuracy_m`, `image_location_utc` | 可用时，此处记录拍摄位置实测坐标、定位来源、报告的精度（米）和定位时间。 |
| `project_latitude`, `project_longitude`, `session_latitude`, `session_longitude`, `plot_latitude`, `plot_longitude`, `image_site_latitude`, `image_site_longitude` | 保存采集时项目、采集批次、小区和图像四个层级的 WGS84 参考坐标。指定到图像的位置表示被拍摄对象的田间位置。 |
| `field_latitude`, `field_longitude`, `field_location_level` | 生效的被摄对象位置及其来源层级。优先级依次为图像、小区、采集批次、项目。 |
| `model`, `target`, `parameters_json`, `state`, `error` | 主网关模型 ID、分析目标分组、已保存的请求或流程设置、队列状态和最近一次进度或错误消息。状态包括 `local`、`input`、`waiting`、`active`、`failed` 和 `done`。 |
| `instances`, `estimated_count` | 已完成分析的实例数，或计数模型提供的独立估计值（可能带小数）。逐穗流程的 `instances` 统计上一级的麦穗数。GWHS 综合分析只统计结构模型识别的小穗。空白表示无可用值或不适用，零可以是已完成的分析结果。 |
| `width`, `height`, `source_width`, `source_height`, `crop_left`, `crop_top`, `crop_right`, `crop_bottom` | 分析用 JPEG 尺寸、校正方向后的源图尺寸，以及源图中的裁剪边界（像素）。右边界和下边界不包含在裁剪区域内。历史记录可能缺少源图的几何信息。 |
| `processing_mode`, `max_long_edge`, `jpeg_quality` | 图像处理预设（`fast`、`high` 或 `legacy`）、设定的最长边（像素），以及已知的 JPEG 质量。 |
| `image_path`, `raw_result_path` | 分析用 JPEG 和可用主响应的精确相对路径。主响应路径为空时，流程子目录中可能仍有部分步骤的已保存结果。 |
| `original_sha256`, `normalized_sha256`, `exported_jpeg_sha256` | 可用的源文件、规范化后的分析输入和导出 JPEG 各自的十六进制 SHA-256。校验 ZIP 中的 JPEG 时请使用 `exported_jpeg_sha256`。向导出副本写入拍摄 EXIF 可能改变文件字节。 |

### objects.csv 和综合分析表

| 文件及每行含义 | 字段 |
| --- | --- |
| `objects.csv`，主响应中的一个目标 | `record_id`、`photo_id`、模型内的 `idx`、边框 `x,y,width,height`、可用的模型评分 `score`、模型报告的面积 `area_px` 和类别 `category`。已完成的 GWHS 综合分析会列出所有结构目标，包括穗下节和其他结构。 |
| `gwhs_spikelets.csv`，一个被识别的小穗 | `photo_id,structure_idx,structure,structure_score,symptom_idx,symptom,symptom_score,match_status,mask_iou,area_px,record_id`。用 `(photo_id,structure_idx)` 关联 `objects.csv` 的 `(photo_id,idx)` 可查到边框。结构和症状各有自己的实例 ID。状态为 `matched`（已匹配）、`unmatched`（未匹配）或 `ambiguous`（匹配有歧义）。匹配要求两张掩膜互为唯一最佳匹配，且交并比（IoU）≥ 0.30。未分配的行在症状字段中写入 `Unassigned`，症状实例 ID、评分和 IoU 为空。面积按结构掩膜的像素数计算。 |
| `spikelets.csv`，一个 SPROUT 综合分析小穗 | 字段依次为 `photo_id,idx,x,y,width,height,area_px,bbox_ratio,score`、下列四组性状字段及 `record_id`。`bbox_ratio` 是宽高比，面积来自解码后的实例掩膜。 |

每组 SPROUT 性状包含一个预测标签，以及各语义类别覆盖单个小穗掩膜的比例。覆盖率超过 0.5 才会分配标签。实例面积为零时，比例为空。顶端小穗分析的结果可在 `terminal.json` 中查看。表内包含以下字段。

- `health`, `health_healthy_fraction`, `health_stressed_fraction`
- `development`, `development_underdeveloped_fraction`, `development_normal_fraction`
- `symptoms`, `symptoms_green_fraction`, `symptoms_bleached_fraction`, `symptoms_black_spotted_fraction`, `symptoms_brown_fraction`, `symptoms_blackened_fraction`
- `spots`, `spots_black_spotted_fraction`, `spots_other_fraction`

### 逐穗计数表

| 文件及每行含义 | 字段 |
| --- | --- |
| `spikes.csv`，一个上一级麦穗检测结果 | `capture_id,record_id,spike_id,detector_idx,x,y,width,height,score,crop_left,crop_top,crop_width,crop_height,state,spikelets`。`spike_id` 在每次分析内从 1 开始。`detector_idx` 为麦穗检测模型给出的实例 ID。裁剪区域使用整数像素边界，限制在图像范围内，用于后续的小穗检测请求。`state` 为 `pending`（待分析）或 `done`（已完成）。待分析的麦穗的 `spikelets` 字段为空，已完成的麦穗可以为零。 |
| `spikelet_instances.csv`，一个下一级小穗检测结果 | `capture_id,record_id,spike_id,spikelet_idx,x_in_spike,y_in_spike,x_in_photo,y_in_photo,width,height,score`。使用 `record_id` 和 `spike_id` **两个字段**关联所属麦穗。小穗边框同时提供相对麦穗裁剪区域和分析用照片的坐标。 |

## 使用坐标和计数

边框坐标以左上角为原点，x 向右增大，y 向下增大。将小穗边框坐标分别加上其麦穗在 `spikes.csv` 中的 `crop_left` 和 `crop_top`，即可得到分析用照片的像素坐标。还原到源图需要根据 `records.csv` 再转换一次，例如 `x_source = crop_left + x_in_photo × (crop_right − crop_left) / width`。y 坐标按相应的高度比例计算。叠加结果时请使用已校正方向的源图。

原始 JSON 中有 `rle` 时，可以用该字段还原目标掩膜。COCO 游程编码（RLE）的尺寸顺序是 `[height,width]`，按列自上而下编码。逐穗流程中的小穗掩膜以麦穗裁剪区域为基准。在 GWHS 综合分析中，症状实例 ID 应在 `symptom.json` 中查找，结构实例 ID 应在 `structure.json` 中查找。边框、评分、类别和掩膜均属于生成它们的分析步骤。结构模型的原始响应包含穗下节和其他非小穗结构。本地 `summary.json` 在 `peduncles` 和 `other_structure` 中分别记录这两类计数。只有被识别的结构小穗会写为 `gwhs_spikelets.csv` 中的数据行，并作为性状百分比的分母。

计算采样进度时，请以 `field_design.csv` 为起点，这样尚未采样的小区也会显示。计算每个麦穗的小穗数时，请筛选所选分析、关联两张逐穗计数表，并纳入已完成分析且没有小穗的麦穗。计算症状频率时，请使用 `gwhs_spikelets.csv`，保留未匹配及匹配有歧义的分组，并同时报告匹配数与全部结构小穗数。合并统计前，请明确如何选择同一次采集的重复分析。

## 仅采集照片

在 `records.csv` 中筛选 `state=local`，用 `image_path` 打开 JPEG。编号、小区、备注、裁剪范围和可用的时间、位置照常保存。模型、分析目标、参数、分析时间、检测数量和原始响应路径留空。统计检测数时应排除这些空值。仅采集照片计入 `photo_count`，不计入 `analysis_count`。对应的 `workflow` 为 `capture_only`，`steps` 是空数组。

## 阅读 manifest.json

导出格式版本 1 包含 `photo_count`（去重后的采集数）、`analysis_count`、`tables`（实际写出的 CSV 文件）、`units`，以及 `records` 中每条记录对应的一项。每项包含 `record_id`、`image_id`、`workflow`、`state`、`image_path`、`raw_result_path` 和按顺序排列的 `steps`。`workflow` 的取值为 `capture_only`、`single_model`、`gwhs_profile`、`sprout_profile` 或 `spikelets_per_spike`。

每个步骤包含 `step`、`model`、`status` 和 `path`。状态为 `saved` 的步骤包含其 JSON 相对路径，状态为 `no_saved_result` 时路径为空。逐穗分析先列出整图检测步骤，再为已保存的响应中识别出的每个麦穗添加一个带 `spike_id` 的小穗检测步骤。已完成的综合分析还包含 `summary_path`。分析中断时，即使 `raw_result_path` 为空，也请检查 `steps`。

`field_design.csv` 和 `records.csv` 的 `block` 列读取田间设计的 `block`、`block_number` 或 `block_id`，表头不区分大小写。缺失值留空。按文本导入此列可保留 `001` 等标识。

## 格式兼容性

ZIP 覆盖整个项目，各分析流程有相应的 CSV 结构。检查旧压缩包的表头可以了解当时导出的字段。已完成的组合流程的主响应也保存在对应的流程子目录中。数值记录 ID 仅在本应用数据库内有效，同一个易读的采集标签可能在后续采集中再次出现。1.15.0 之前生成的压缩包使用旧字段名，且没有清单文件。
