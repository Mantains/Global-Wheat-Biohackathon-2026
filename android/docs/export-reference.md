# Read a WheatVision project export

[简体中文](export-reference.zh-CN.md)

Choose **Library → Export entire project**, then select a writable destination folder in the Android file picker. WheatVision writes a ZIP and a directory with the same base name, such as `WheatField_Trial-A_20261210-153000.zip` and `WheatField_Trial-A_20261210-153000/`. Open the directory to inspect the CSVs, photos and results. Share the ZIP to send the same files together. Allow space for both copies. WheatVision adds a suffix such as ` (2)` to both names if either name already exists. If the app reports an incomplete export, check the destination for partial files before retrying.

The Library button shows the number of distinct photos and the number of analyses in the project. Each export covers all records currently filed in the project, including waiting, failed and repeated analyses. Start with `records.csv`, then open the image named in `image_path`. To compare predictions, select a completed run and join the relevant results table using its record ID.

The table below uses paths relative to either copy. Photo names are for reading in the field. Use the exact `image_path` to locate a JPEG, and use the permanent `image_id` in the table for cross-run joins. Older experiment or session codes can contain a generated suffix. The visible capture label omits recognized machine suffixes, while `capture_experiment_id` and `capture_session_code` preserve the complete values.

## Files and relationships

| Relative path | When present | Contents |
| --- | --- | --- |
| `manifest.json` | Always | Export schema version, project totals, units, tables and a per-analysis index of model steps and result paths. |
| `field_design.csv` | Every project export | Current sampling plan and cumulative acquisition counts. A session without a plan has a row with blank plot fields. |
| `records.csv` | Always | One row per record, including capture-only photos and each rerun. An empty project has a header only. |
| `objects.csv` | Always | One row per object in a completed record's main response. A class mask can also be an object. |
| `photos/<image name>.jpg` | Every record | Upright, cropped and resized JPEG. Reruns normally add `_run-<id>` to the filename. If preferred names collide, the affected files instead use `_photo-<record_id>`. Available capture time and camera GPS are embedded in EXIF. The original source image may still be in the phone gallery. |
| `photos/<id>.json` | Completed records and single-model records with a saved response | Main gateway response, including available object masks, warnings and model-specific fields such as count, features or answers. For a composite workflow, this is its primary model response. |
| `gwhs_spikelets.csv` and `profiles/<id>/{structure,symptom,summary}.json` | GWHS full profile | CSV rows and local summary require a completed run. Each saved raw pass is also exported for an interrupted run. |
| `spikelets.csv` and `profiles/<id>/{spikelets,development,health,symptoms,spots,peduncle,heads,terminal,summary}.json` | SPROUT full profile | Eight named raw passes and a local summary. Each available pass is included. CSV rows and summary require completion. |
| `spikes.csv`, `spikelet_instances.csv` and `spike-runs/<id>/detector.json` and `spike-<spike_id>.json` in the same folder | Spikelets per spike | Each saved detector response and each completed per-spike response. An interrupted run can already contribute rows. |

A workflow's CSV exists when the project contains at least one record of that workflow. It can contain only a header. A single-model run of GWHS Structure or Symptom uses the general objects table and the main JSON.

**Join on `record_id` across all analysis and result tables.** The legacy aliases remain available. The `id` column in `records.csv` identifies an analysis in the local app database. The object and trait tables also call it `photo_id`. The per-spike tables use `record_id`. `image_id` is the permanent acquisition identifier shared by reruns. Count distinct `image_id` values to count saved images represented in an export. `plot_uid` links to the current plan within the original experiment and session. A moved record can refer to an original plot outside the exported project. Only join nonempty plot IDs. When combining exports from several phones, scope numeric record IDs by their source database or export.

## CSV field dictionary

All tables use comma-separated UTF-8 text. `records.csv` starts with a UTF-8 BOM. Use a CSV reader that supports quoted notes containing commas and newlines. In a spreadsheet, import IDs, codes and plot numbers as **text** to retain leading zeroes. The writer adds a leading apostrophe to potentially executable text such as `=1+1`. Numeric coordinates and scores remain numeric.

### field_design.csv

| Columns | Meaning |
| --- | --- |
| `experiment_id`, `project`, `session_code`, `session` | Current external IDs and display names. |
| `walking_order`, `plot_id`, `plot_number`, `plot_uid` | One-based position in the walk, plot identifier, display number, and combined experiment/session/plot identifier. |
| `target_images`, `captured_images` | Planned quota and successful acquisitions recorded for the plot. A rerun adds zero. Deleting or moving a photo preserves the plot's sampling history, so a ZIP can contain fewer distinct images than this count. |
| `block`, `plot_metadata_json` | Block in its own column, plus plot attributes, including user-supplied columns such as block, row, treatment and variety when provided. |
| `project_latitude`, `project_longitude`, `session_latitude`, `session_longitude`, `plot_latitude`, `plot_longitude` | Explicit reference coordinates at each level, WGS84 decimal degrees. |
| `field_latitude`, `field_longitude`, `field_location_level` | Effective planned field location and its source level (plot, session or project). |

### records.csv

| Columns | Meaning |
| --- | --- |
| `id` (also `record_id`), `capture_id`, `image_id` | Local analysis-record ID, local ID of the original acquisition record, and permanent image identifier. The original acquisition record may have been deleted. |
| `capture_sequence`, `capture_label` | Acquisition number within its original experiment/session/plot scope and its readable field label. Use the label on a field sheet and the permanent image ID for joins. |
| `project`, `experiment_id`, `session`, `session_id`, `session_code` | Current project name and external experiment ID, followed by the current session name, local numeric ID and external code. |
| `capture_experiment_id`, `capture_session_code`, `plot_id`, `plot_number`, `plot_uid`, `plot_metadata_json`, `block`, `context_origin` | Acquisition context and plot attributes retained when filing changes. `context_origin` distinguishes information captured at intake from the context recovered at upgrade. |
| `capture_note`, `note` | Snapshot of the note at intake and the editable note on this record. |
| `captured_utc`, `capture_time_source`, `source_local_time`, `added_utc`, `analyzed_utc` | Capture time when known, its source, original EXIF local time, time this record was added and analysis completion time. UTC fields use ISO 8601. Local EXIF time can have an unknown time zone. |
| `image_latitude`, `image_longitude`, `image_location_source`, `image_location_accuracy_m`, `image_location_utc` | Measured camera position, source of the reading, reported accuracy in metres and fix time, where available. |
| `project_latitude`, `project_longitude`, `session_latitude`, `session_longitude`, `plot_latitude`, `plot_longitude`, `image_site_latitude`, `image_site_longitude` | Acquisition-time WGS84 reference positions at the four assignment levels. A site assigned to the image describes the subject's field location. |
| `field_latitude`, `field_longitude`, `field_location_level` | Effective subject location and supplying level. Priority runs from image to plot to session to project. |
| `model`, `target`, `parameters_json`, `state`, `error` | Main gateway model ID, target grouping, saved request/workflow settings, queue state and last progress/error message. States include `local`, `input`, `waiting`, `active`, `failed` and `done`. |
| `instances`, `estimated_count` | Completed instance count, or separate fractional estimate from a count model. For per-spike workflows `instances` counts parent spikes. For GWHS full profiles it counts only recognized Structure spikelets. Blank means unavailable or inapplicable. Zero can be a completed result. |
| `width`, `height`, `source_width`, `source_height`, `crop_left`, `crop_top`, `crop_right`, `crop_bottom` | Analysis JPEG dimensions, upright source dimensions and source crop edges in pixels. Right and bottom are exclusive. Historical records can lack source geometry. |
| `processing_mode`, `max_long_edge`, `jpeg_quality` | Processing preset (`fast`, `high` or `legacy`), requested longest edge in pixels and JPEG quality when known. |
| `image_path`, `raw_result_path` | Exact relative paths to the exported analysis JPEG and available main response. An empty raw path can coexist with saved partial passes in a workflow folder. |
| `original_sha256`, `normalized_sha256`, `exported_jpeg_sha256` | Hex SHA-256 of available original bytes, normalized analysis input and exported JPEG. Verify the ZIP JPEG against `exported_jpeg_sha256`. Writing capture EXIF to the exported copy can change the bytes. |

### objects.csv and full-profile tables

| File and row unit | Columns |
| --- | --- |
| `objects.csv` — one object in the main response | `record_id`, `photo_id`, model-local `idx`, bounding box `x,y,width,height`, optional model `score`, model-reported `area_px` and `category`. Completed GWHS full profiles expose all Structure objects here, including peduncles and other structures. |
| `gwhs_spikelets.csv` — one recognized Structure spikelet | `photo_id,structure_idx,structure,structure_score,symptom_idx,symptom,symptom_score,match_status,mask_iou,area_px,record_id`. Join `(photo_id,structure_idx)` to `(photo_id,idx)` in `objects.csv` for the box. Structure and Symptom have separate IDs. Status is `matched`, `unmatched` or `ambiguous`. A match requires reciprocal unique best mask IoU ≥ 0.30. Unassigned rows carry the literal symptom `Unassigned` and blank match ID, score and IoU. Area counts pixels in the Structure mask. |
| `spikelets.csv` — one SPROUT full-profile spikelet | `photo_id,idx,x,y,width,height,area_px,bbox_ratio,score`, then the four trait groups listed below, followed by `record_id`. The `bbox_ratio` is width divided by height. Area comes from the decoded instance mask. |

Each SPROUT trait group contains a predicted label and fractions of the individual spikelet mask covered by each semantic class. A label requires coverage above 0.5. A zero-area instance has empty fractions. The terminal spikelet pass is available in `terminal.json`. The table contains the following columns.

- `health`, `health_healthy_fraction`, `health_stressed_fraction`
- `development`, `development_underdeveloped_fraction`, `development_normal_fraction`
- `symptoms`, `symptoms_green_fraction`, `symptoms_bleached_fraction`, `symptoms_black_spotted_fraction`, `symptoms_brown_fraction`, `symptoms_blackened_fraction`
- `spots`, `spots_black_spotted_fraction`, `spots_other_fraction`

### Per-spike tables

| File and row unit | Columns |
| --- | --- |
| `spikes.csv` — one parent spike detection | `capture_id,record_id,spike_id,detector_idx,x,y,width,height,score,crop_left,crop_top,crop_width,crop_height,state,spikelets`. The ordinal `spike_id` starts at 1 within each run. `detector_idx` is the parent model's ID. The crop is the integer, image-clipped region used for the child request. `state` is `pending` or `done`. `spikelets` is blank for a pending child and can be zero for a completed child. |
| `spikelet_instances.csv` — one child detection | `capture_id,record_id,spike_id,spikelet_idx,x_in_spike,y_in_spike,x_in_photo,y_in_photo,width,height,score`. Join to its parent on **both** `record_id` and `spike_id`. Child boxes are available in spike-crop and analysis-photo coordinates. |

## Using the geometry and counts

Box coordinates use a top-left origin, with x increasing rightwards and y downwards. Child boxes translate to photo pixels by adding the parent's `crop_left` and `crop_top` in `spikes.csv`. The original-image coordinates require a second transform using `records.csv`. For example, `x_source = crop_left + x_in_photo × (crop_right − crop_left) / width`. Apply the corresponding height ratio for y. Use the upright original for that overlay.

Use each object's `rle` in the relevant raw JSON for its mask, when available. COCO run-length encoding (RLE) stores dimensions as `[height,width]` and runs down columns. Per-spike child masks use the spike crop. In GWHS full profiles, look up a Symptom ID in `symptom.json` and a Structure ID in `structure.json`. Each bounding box, score, class and mask belongs to its own pass. The raw Structure response includes peduncles and other non-spikelet structures. The local `summary.json` reports them separately under `peduncles` and `other_structure`. Only recognized Structure spikelets contribute rows to `gwhs_spikelets.csv` and set the denominator for trait percentages.

For sampling progress, begin with `field_design.csv` so unsampled plots stay visible. To measure spikelets per spike, filter to the selected runs, join the two per-spike tables and include completed parent rows with zero children. For symptom frequencies, use `gwhs_spikelets.csv`, retain the unmatched and ambiguous groups, and report the matched count alongside all Structure spikelets. Repeated analyses of the same acquisition need an explicit selection rule before pooling counts.

## Capture-only photos

Filter `records.csv` to `state=local` and open the JPEG at `image_path`. Identifiers, plot, notes, crop and available time and location metadata are preserved. Model, target, parameters, analysis time, counts and raw result path are blank. Exclude those empty counts from detection statistics. These photos contribute to `photo_count` only. Their manifest entries use `workflow=capture_only` with an empty `steps` array.

## Reading manifest.json

Export schema version 1 includes `photo_count` (distinct acquisitions), `analysis_count`, `tables` (CSV files actually written), `units` and one entry per saved record in `records`. Each entry includes `record_id`, `image_id`, `workflow`, `state`, `image_path`, `raw_result_path` and an ordered `steps` list. The workflow values are `capture_only`, `single_model`, `gwhs_profile`, `sprout_profile` and `spikelets_per_spike`.

Each step lists `step`, `model`, `status` and `path`. A `saved` step includes its relative JSON path. A step with `no_saved_result` has an empty path. A per-spike run lists the detector first and adds one child step with a `spike_id` per parent identified in the saved detector response. Completed full profiles include a `summary_path`. For an interrupted analysis, check `steps` even when `raw_result_path` is empty.

The `block` column in both `field_design.csv` and `records.csv` uses the design's `block`, `block_number` or `block_id`, including mixed-case headers. Missing values stay empty. Import the column as text to preserve identifiers such as `001`.

## Format considerations

The ZIP uses a project-wide export and a different CSV layout for each workflow. Check the headers in an old archive to identify the fields available in that version. A main response from a completed composite workflow also appears in its workflow folder. Numeric record IDs are local to the app database, and a readable capture label can recur in a later collection. Archives produced before version 1.15.0 use the older key names and omit the manifest.
