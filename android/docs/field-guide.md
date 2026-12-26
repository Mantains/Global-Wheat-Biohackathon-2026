# WheatVision field guide

[简体中文](field-guide.zh-CN.md)

WheatVision saves field photographs and plot progress without an internet connection. Optional analysis sends prepared JPEGs to the [Global Wheat gateway](https://github.com/UTokyo-FieldPhenomics-Lab/gwhs-biohackathon-api-gateway). The [archived v1.1 model guide](reference/model-guide-v1.1.docx) describes the gateway at that time. See [Models and parameters](#models-and-parameters) for current upload controls.

## Capture without a server

**Capture → Capture only** is selected on first use, including after an upgrade from build 28 or earlier. WheatVision remembers the choice across projects and restarts. You need no team key. The hackathon server is offline, so keep this mode selected for fieldwork.

1. Select the project and session. Import a field design, create plots or collect without a map.
2. Choose **Camera** or **Gallery**, check the crop and saved resolution, add notes and tap **Save photo**. The record shows **Saved on device** and counts toward the plot target. The camera original also goes to Gallery, where the phone’s backup settings apply.
3. In **Library**, expand a session and choose **Capture only** to inspect, move or delete records. **Export entire project** includes their JPEGs and metadata. The export contains the prepared copy, so keep gallery originals for full-resolution work.

This mode blocks automatic and manual uploads across projects. A request already sent may finish. Earlier results remain available in Review. When a server is available, **With analysis** asks for confirmation before restoring the previous upload policy. Pending analysis jobs may resume. Capture-only records stay out of the queue permanently. To request a separate analysis later, explicitly import the original again in **With analysis**. That import counts as another capture.

## Start a traceable collection

On the Android home screen, tap **WheatVision**, marked with the Global Wheat logo.

Enter an existing experiment ID when creating the project or accept the suggestion derived from its name. Set the first session ID in the same form. Each new session accepts its own collection ID. Use Project details or Session details to enter a WGS84 reference point. A session inherits its project location until it has its own point. IDs already associated with a photo are permanent.

During crop review, write a **Photo note** such as “yellow lower leaves”. **Field coordinates (optional)** overrides the assigned field position for this image. The most specific available point is used, from image, plot, session or project. **Settings → Record phone location for camera photos** enables optional foreground device positioning. Imported images use available source metadata. Missing capture times and GPS values stay empty. **Capture details** on a saved record shows the recorded identifiers, time and location sources.

Records use the original experiment, session, plot and a number such as `EXP1-S1-P01-#1`. Each plot starts at 1. Photos without a plot are numbered within their session. Retrying, moving a record and repeating an analysis preserve the capture label. Deleting some captures preserves the numbering sequence. Removing every record from the original numbering scope allows its next photo to start at 1 again. The permanent image ID distinguishes the new photo from an earlier photo with the same label.

New camera originals and exported JPEGs use readable field names and capture numbers. The export table retains the full experiment and session codes and permanent image ID. Existing gallery files keep their names. Images acquired without a plot use `unassigned`. Repeat analyses append the record ID to the exported JPEG filename. In the ZIP, **records.csv** links each image path with its acquisition and analysis metadata. **field_design.csv** includes the project, sessions, planned plots, targets, recorded counts and coordinates even before a plot has any images. The ZIP JPEG embeds the available capture time and camera GPS in EXIF. The assigned field position is recorded in the CSV. UTC columns use ISO 8601; `source_local_time` preserves an original EXIF wall-clock time even when its offset is unknown. The CSV includes SHA-256 hashes for the available original, the normalized analysis input and the exported JPEG. Read the [ZIP and CSV field dictionary](export-reference.md) for all columns and worked join instructions. See [field traceability and community practices](field-traceability.md).

## Optional workflow with analysis

Choose **Capture → With analysis** when the gateway is available.

1. Choose the project and session at the top of **Capture**. In **Library → Project actions**, open **Project details** to rename a project, or choose **Export project** or **Delete project**. Open a record to add plot and cultivar notes.
2. To count wheat heads in the field or spikelets in a close-up, open **Single model** or tap your target if **Wheat heads** and **Spikelets** are already shown. Choose **SPROUT 2** from the model picker, then confirm **Wheat heads** or **Spikelets**. A count of 31 can mean the model reached its limit. Check the overlay before using the count.
3. Choose **Camera** or **Gallery**. After you confirm a photo, **Camera** saves the original supplied by the camera app to **Pictures/WheatField**. **Gallery** imports do not make a second gallery copy. The [image processing](#image-processing) setting controls the separate analysis JPEG. If the album write fails, free up space and use **Retry saving originals to Gallery** on Capture. This retry never uploads photos. Android 9 requires storage permission for camera originals.
4. In **Settings**, choose **Set team key** or **Change team key**. Enter the key on the phone, tap **Apply**, then **Save**. The app encrypts the key with Android Keystore. With **Auto-upload** enabled, eligible queued photos can upload to api.global-wheat.com. For a manual upload with Auto-upload off, use **Queue → Upload once** for the current project. Pause and resume apply across projects.
5. Inspect masks, boxes and available scores. **Count spikelets in whole photo** uses SPROUT 2 on an existing head photo. **Run again with another model or settings** creates a separate record with independent model settings. Both preserve the first result.
6. In **Review**, choose **Wheat heads** or **Spikelets**, then **Counts** for distributions and counts by photo. Counts include repeated analyses and overlapping views. Separate repeated records before reporting plot totals.

## Sampling by plot

In a session without a design, tap **Preview sample plot map** on Capture or Review. You can inspect all 900 plots offline without saving a file, setting the sampling route or uploading anything. Search for `ACC-027` to see the three blocks in which the accession appears.

Tap **Capture → Choose plot** to search by plot ID, printed number, block or accession and set the next capture location. A tap on the map only inspects a plot. In **Library**, expand the session to open its map. Replacing a map removes progress for IDs absent from the new design. Check the session and plot counts before tapping **Replace map**. Deleting a session with a map also deletes its sampling progress.

On Capture, **Create plots** sets up a walk without a CSV. Enter an optional plot ID prefix, starting number, plot count and target photos per plot. The default target is three. For example, prefix `B-`, starting number `009` and count `3` produce `B-009`, `B-010` and `B-011`. Tap **Preview** to check the IDs and targets, then **Use design** to apply the walk. To sample without a planned walk, use Camera or Gallery directly.

For an existing design, choose **Import field design → Choose CSV**, review the sampling order, then tap **Use design**. **Save sample CSV** saves the 900-plot randomized complete block example. Each of the three blocks contains the same 300 synthetic accessions once. Each plot has a target of three photos. Tap a plot on the map to see its accession. The UTF-8 CSV needs a unique `plot_id` or `plot_number` for each row in walking order. If both are present the ID identifies the plot and the number labels it in the field. Optional `target_images` sets a positive whole-number target. New imports use three when the value is omitted or blank. Older saved designs without a target retain one photo per plot. Optional `latitude` and `longitude` specify the plot location together in WGS84 decimal degrees. Leave both blank to inherit the session or project location. Include block, replicate, treatment and variety as additional columns.

Capture and Prepare photo both show the current block when supplied and the plot number. Prepare photo also displays capture GPS separately from the assigned field location. Gallery imports show “Missing (gallery import)” for the live capture reading. Any available source EXIF is preserved in the saved metadata. After saving the design, **Plot map** opens automatically. Reopen it from Capture or Review. When reviewing all sessions, choose the session whose layout you want to inspect. Drag or pinch the map. Use **Fit field** to see all blocks and **Current plot** to center the map on the active plot. The colors show which plots have zero photos, some photos, or enough photos to meet their target. Zoom in to read plot numbers and saved / target counts. Tap a plot for its position and progress, or enter its full ID, printed number or accession in **Find**. If numbers repeat, choose a block and ID from the matches.

Within a block, unique non-negative integer `row` and `column` (or `col`) pairs determine positions. A gap between nonconsecutive coordinates occupies one empty space. Blocks appear in first-seen order and wrap to fit the field diagram. When positions are missing or duplicated within a block, its plots follow sampling order from left to right. The diagram shows relative positions within blocks. The preview uses local data and browsing keeps the current capture assignment.

The active plot button on Capture shows saved photos against its target. Tap it for **Edit current plot** to adjust the target and its location, **Choose plot** to revisit another plot, or **Import replacement CSV** or **Create replacement plots** to change the walk. Replacing the design preserves sampling counts for plot IDs shared by both walks. A new session starts a new walk.

After the camera or gallery returns, **Prepare photo** shows the oriented original size. Adjust the rectangular handles or enter pixel coordinates, select the saved resolution, then tap **Save photo**. **Full image** resets the region. Once the target is reached, saving advances to the next unfinished plot. The walk wraps to earlier unfinished plots if needed. Clear **Move to next plot when target is reached** to take additional views in the same plot. **Skip** keeps the current plot for the next image. Android Back ends the remaining import. Only a successful capture or gallery import adds to the sampling count. Retrying, reanalyzing, moving or deleting a record leaves that acquisition history intact.

For multi-spike photos, choose **Spikelets per spike** on Capture or **Count spikelets per spike** on a completed record. Open **Review → Spikelets per spike**, select the photo, then tap a spike to inspect its spikelets. The export includes `spikes.csv`, `spikelet_instances.csv` and the raw parent and child responses under `spike-runs/`. Join on `record_id` and `spike_id`. Each spikelet box has crop-local and analysis-photo coordinates. The source rectangle and dimensions in `records.csv` relate the analysis JPEG to the original. See the [field sampling and per-spike analysis guide](field-sampling.md).

## Image processing

On **Capture**, tap **Image processing** above Camera and Gallery. New single-model captures default to **Fast**. **Capture only** and composite workflows default to **High resolution**. The app remembers all three preferences separately. Settings are captured when the camera or picker opens.

| Mode | Maximum long edge | JPEG quality |
| --- | --- | --- |
| Fast | 1008 px | 93 |
| High resolution | 1536, 2048, 2560 or 3072 px | 80, 85, 90, 93, 95 or 100 |

Both modes correct orientation, preserve aspect ratio, avoid upscaling and encode an sRGB JPEG. A 3.8 megapixel ceiling limits memory use. For example, 5568 × 3712 becomes 1008 × 672 in Fast and approximately 2386 × 1592 at the 3072 setting. The details page shows actual dimensions. Higher quality increases upload size and cannot recover lost details. SAM input size is a separate model parameter. Single-model and Full profile requests send the analysis copy. The per-spike workflow sends an additional crop for each detected spike.

- **Change queued photos.** Open a record or check multiple rows, then tap **Image processing**. Select only editable photos with linked originals. Changing the image preserves model settings and rescales SAM examples. Changes to an existing queue do not schedule an upload. Turn off automatic uploads before capture to allow time for editing.
- **Run again.** For a completed record, choose another run, then keep the saved JPEG or select a new image setting. Full profile also offers a choice when all sources are linked. The original result stays intact. A model-only edit or a Count spikelets shortcut reuses the saved analysis copy.
- **Unavailable originals.** Older records and some one-time document providers have no durable link. Import the original again to create a new linked record. If the file changed or access was lost, restore it or reimport it. A failed in-place batch leaves all previous copies intact.
- **Export.** In records.csv, width and height describe the saved JPEG. The processing_mode, max_long_edge and jpeg_quality columns describe how it was made. Legacy rows have unknown limits. Original URIs and content fingerprints stay private.

## Projects, sessions and records

A **Session** groups photos from one collection visit. Select a project on Capture, then use **+ Session** to start a visit. The app remembers the active session for each project. On upgrade, earlier records stay in their original project under **Session 1**, which you can rename. Repeat analyses inherit their source session. Capture lists the active session. Queue covers every session in the project. Review lets you switch between individual sessions and **All sessions**.

Open **Library** and select a project, expand a session, then choose **All records**, **Capture only**, **Wheat heads**, **Spikelets**, **Full profile** or a custom target. The counts here are records, including pending work. Tap **Edit** beside a session to rename it or remove an empty session if the project has another one.

Check a record directly in **Capture** or **Library**, or long-press its row. Tap more rows to extend the selection. **All** includes all eligible records in the current list, including unloaded pages. Back or **Cancel** clears the selection. Tap an unselected row outside selection mode to see details and edit notes.

**Move** chooses a destination project and session in one panel. You can also create a project here. The destination becomes the active session for subsequent captures. **Return to previous session** switches back without undoing the move. Photos, parameters, notes and results move together without reanalysis. **Delete** permanently removes selected app copies and results after confirmation. Gallery originals and independent repeat runs remain intact. Records under analysis cannot be moved or deleted.

**Library → Project actions → Delete project** removes the entire project including its queued records. Check the name and totals in the confirmation dialog. Deletion is blocked during analysis or if the record list changes. If you delete the last project the app creates a new empty one.

Checkboxes indicate selection only. Analyzed rows show the count, including zero, and the time. Tap a record for the full timestamp. New analyses show their completion time. **Result saved** on older records uses the result file timestamp when available. The project ZIP includes session ID, session name and completion time in UTC in records.csv. Missing completion times stay blank.

**Settings** is available from every screen. English is the default. Choose Simplified Chinese or follow the system language (Chinese for zh locales, English otherwise). Project names, notes, API prompts and raw results retain their original text. You can also change the record order, mask highlighting and dense overlay labels. Changing display settings never queues analysis. You can show Settings during screen sharing. Only the team key editor is hidden. Close it on the phone to return to the shared settings.

In **With analysis**, **Auto-upload** controls automatic uploads across all projects. Turning it off leaves new analysis requests queued for manual upload. An in-flight request may finish. In **Queue**, **Upload once** schedules only the current project’s pending records at the time of the tap. It leaves Auto-upload off. **Pause all** temporarily blocks both modes. Resume does not switch on automatic uploads. Enabling Auto-upload or changing the key in Review requires a manual resume in Queue.

## Full profile for one ear per image

On **Capture**, choose **Full profile**, then use Camera or Gallery. On a saved photo, tap **Run full profile** to keep the first result and create a separate analysis. In **Capture** or **Library**, check records and choose **Profile** to queue the eligible subset. Older images cannot regain original detail. For close-ups, import full-resolution originals where possible.

**GWHS Mask2Former** is the default recipe for new Full profiles. On a fresh install Capture opens in Full profile. Choose **Parameters** to set separate Structure and Symptom confidence thresholds (0–1, both initially 0.5), or select the SPROUT 2 recipe. Single model runs either head independently. **Spikelets per spike** still uses a whole-photo SPROUT head pass followed by a SPROUT spikelet pass on each crop.

GWHS sends the same prepared JPEG twice and saves each raw response. A retry reuses completed passes. The spikelet count includes the recognized Structure spikelets. Peduncles and unknown Structure classes are reported separately. To inspect a peduncle, open **Review → Spikelets → Photos** and tap the thumbnail for a completed GWHS Full profile. On **Image**, choose **Layer → Structure**, then tap the peduncle on the image to see its mask, box and available score. Use Back to return to the photo. The **Spikelets** list contains the counted spikelets.

Each spikelet can receive at most one symptom detection. Both masks must select each other as their unique best intersection over union (IoU), with IoU at least 0.30. A tie or contested match is ambiguous. A missing or low-overlap result is unmatched. Raw duplicates remain available. **Review → Spikelets → Traits** shows structure and symptom appearance with the structure spikelet count as the denominator, and separates GWHS profiles from SPROUT profiles. Tap a spikelet for both model scores and the match IoU. Symptom appearance describes the colour or spotting predicted by the model.

The export contains both raw passes under `profiles/<id>/`, a versioned `summary.json`, and `gwhs_spikelets.csv` with class names, source IDs, scores, match status and IoU. Join those rows to `records.csv` on `record_id`. Find peduncles and other raw Structure detections in `objects.csv`. The table `gwhs_spikelets.csv` contains only recognized Structure spikelets. An interrupted analysis exports the passes already saved. Saved and queued profiles keep their original recipe. Reruns create new records.

### SPROUT 2 eight-pass recipe

Each SPROUT profile makes eight sequential requests to the team gateway. The queue saves each successful JSON response before the next request. Retry resumes at the first missing pass. Pausing takes effect between requests. A completed profile needs all eight responses, including valid empty responses. The raw layers can be viewed offline.

| Layer | SPROUT 2 pass | Use |
| --- | --- | --- |
| Spikelets | Instance | IDs and masks for up to 31 individual spikelets |
| Development | Semantic | Underdeveloped or normal |
| Health | Semantic | Healthy or visibly stressed |
| Symptoms | Semantic | Green, bleached, black spotted, brown or blackened |
| Black spots | Semantic | Separate binary comparison against other spikelets |
| Peduncle | Semantic | Peduncle extent |
| Heads | Instance | Inspect raw detections. Close-ups can split a single ear into several predictions. |
| Tip | Semantic | Experimental terminal vs other masks. No terminal count is reported because this prompt was unreliable. |

### Review saved results

Review reads the on-device database, JPEGs and result files. Navigation does not submit images, schedule work, change records or fetch missing layers. Existing jobs in the separate queue may continue. To run new analyses use Capture. Manage retries and pause uploads in Queue.

1. Choose a project and tap **Wheat heads** or **Spikelets**. A dash means no dedicated count runs. Zero means an analysis completed without detections. In a project with only full profiles, the head card links to saved experimental masks separately from dedicated counts.
2. **Photos** lists records. Tap the thumbnail for the image or the number on the right to go straight to the individual detections. **Counts** shows the distribution and a row per image. **Traits** uses only saved full profiles. Check rows in **Photos** to filter the charts. **Clear filter** restores the full set.
3. On a photo, switch between **Image**, **Heads** or **Spikelets**, and **Traits** when available. Choose **Layer** for stored profile masks. Dense overlays start with boxes and score labels hidden. Toggle them independently.
4. Tap a detection in the image or list to open its location and measurements. **Previous** and **Next** move between detections. The heading uses the original detection ID, while the position counter shows the browsing order. Back returns to the previous level and preserves the list position.

Each detection row draws its bounding box directly from a shared, in-memory copy of the saved photo. Review creates no thumbnail files or disk cache. By default, **Focus mask** dims the surrounding pixels when a mask is available. SPROUT profiles show health, development, symptoms, black spots and experimental tip overlap together. Tip overlap measures the fraction of the instance covered by the terminal mask. It cannot confirm tip identity. Count-only rows show the available model labels and measurements.

For each of the four SPROUT traits the app intersects an instance mask with every class mask from the corresponding pass. A class gets the label only when it covers more than half of the instance area. Ties, weak coverage or missing masks yield **Unassigned**. The two symptom tasks are independent and can disagree. Health and symptom classes describe visible appearance and cannot establish the cause of stress.

### Compare profiles

**Review → Spikelets → Traits** starts with all completed profiles for this target. Check rows in **Photos** to include any subset. The charts pool spikelets across selected records, including unassigned observations in the denominator. Photo counts include completed profiles with zero detections. Repeat analyses contribute separately. Area uses pixels of the stored JPEG, so compare sizes only with consistent framing and resolution. A SPROUT result at 31 instances or a GWHS pass at 100 can be truncated.

For SPROUT profiles the project ZIP adds **spikelets.csv** with one row per instance, box dimensions, area, width/height ratio, score, trait labels and individual coverage fractions. Join to records.csv on photo_id = id. **profiles/{id}/** contains raw JSON for each pass, including compressed masks and boxes, and a summary.json with prompts and local results. Incomplete runs export available passes without adding observations to the review distributions. The ZIP always exports the project, even when Review is filtered.

## Models and parameters

Open **Settings → Models on Capture**. Check the models you want to use, then tap **Save** once. Cancel discards the draft selection. Keep at least one. **Restore default models** restores both GWHS heads, SPROUT 2, SAM 3.1 and WeVisOne. GWHS Structure is the initial single model. Hiding a model removes it from pickers. Saved records, parameters and pending uploads stay intact. If you hide the selected model, Capture uses GWHS Structure when enabled, or the first enabled model. Full profile uses its own saved recipe.

The app includes 17 reviewed model IDs as of 2026-12-10. This is a local catalog. Visibility does not guarantee current server capacity. [Gateway model documentation](https://docs.global-wheat.com/models/) describes each model family. This app uses the photo upload endpoint.

| Capture model | Controls | Limits |
| --- | --- | --- |
| SPROUT 2 | Target prompt | 31 instances. Palette similarity scores are uncalibrated. |
| SAM 3.1 | Prompt, threshold, input size, optional example boxes and points on reruns | Default app threshold 0.31, size 1008 px. |
| WeVisOne | Prompt, maximum instances | Default 64, range 1–100. No scores. |
| SPROUT 2 Semantic | Comma-separated English classes | 1–9 categories. Class masks do not count individual plants. |
| GWHS Mask2Former · Structure | Confidence threshold, 0–1 (default 0.5) | Single-ear instance masks for spikelet position, development and the peduncle. The total includes detected peduncles. |
| GWHS Mask2Former · Symptom | Confidence threshold, 0–1 (default 0.5) | Single-ear instance masks for five spikelet colour and spotting classes. |
| SegFormer B4 and SPROUT-L GWFSS | Fixed | Wheat organ masks. |
| TasselNetV4 | Example boxes on each photo | Estimated count, including fractions. Raw density and points are retained when returned. |
| YOLO26 and YOLO26 Seg | Confidence, 640 / 1024 / 1280 px | COCO objects, with masks for Seg. |
| DINOv3 ViT-L/16 and ViT-H+/16 | Long edge, 224–768 or 224–640 px | Grid dimensions and embedding length. Full vectors in raw JSON. |
| InternVL-U | Prompt, output mode and image size | Text answers or edits of the uploaded image. |
| Nano Banana 2.1, 2 and Pro | Prompt, aspect ratio and model-specific output size | Uploaded image edits use Google Vertex AI through the gateway. Use only approved images. |

For **GWHS Mask2Former**, frame one ear, choose either model on Capture and use **Parameters** to set the threshold. In Review, open an object to see its predicted class. The same label is in the `category` column of `objects.csv`. Each model runs separately. [Gateway model guide](https://github.com/UTokyo-FieldPhenomics-Lab/gwhs-biohackathon-api-gateway/blob/main/docs/content/models/gwhs-mask2former.md)

For **TasselNetV4**, capture first, then open **Edit parameters** for each record marked **Needs input**. Enter examples such as `[[12,20,30,40,1]]` in saved JPEG pixels. Each example must enclose one object and use label 1. Save and start the waiting jobs from Queue if needed. No example is copied across different photos. See the [exemplar format](https://docs.global-wheat.com/models/tasselnetv4/).

Review shows estimates, text, edited images and feature summaries separately from instance-count distributions. Export keeps the full reply for each completed record. The estimated_count column retains fractional counts. The instances column is blank for non-instance models.

Tap the model name on Capture to switch models. **Parameters** opens the editable controls directly and saves numeric settings per model. For Full profile, tap **Parameters** to choose its recipe. SPROUT 2, SAM 3.1 and WeVisOne share a target. Other models remember their own controls. These controls set defaults for future captures.

On **Capture**, tap **Edit parameters** under a queued or failed record to change its model, target and model settings in place before upload. For example, replace `mouse` with `laptop` and tap **Save**. Check multiple rows and tap **Edit parameters · N** to apply one configuration to the eligible photos. Each SAM photo keeps its own example coordinates during bulk SAM edits. Switching away from SAM removes its examples. Active records and records with saved results (including partial profiles) are protected. Use **Run again** for a separate analysis of a completed record.

Saving leaves upload settings and capture defaults alone. Waiting records use the new values when picked up. Failed records still need a retry. Turn off auto-upload before capture if you need time to review settings.

Example coordinates use the saved JPEG, with origin at the top left. Use one JSON array for each field, such as `[[20,40,30,50,1]]` for boxes or `[[35,60,1]]` for points. Label 1 indicates a positive example and 0 a negative one.

## Export and privacy

For the file layout, individual CSV columns, join keys and worked geometry conventions, see the [project export reference](export-reference.md).

Choose **Library → Export entire project**. The button shows the number of unique photos and analysis records across all sessions. Select a writable destination folder with space for both copies. WheatVision saves a shareable ZIP and a matching directory. Open the directory to inspect the files directly.

Start with `manifest.json` to find each analysis workflow, its model steps and the relative path for every saved step. A step without a saved result is marked `no_saved_result` with an empty path. Join analysis results on `record_id`. Filter `field_design.csv` or `records.csv` by block. The export includes project records in `records.csv`, instance coordinates and scores in `objects.csv`, and a named JPEG for each record. Use `image_path` and `raw_result_path` to find the image and main saved prediction in either export. Use the manifest for additional passes and interrupted runs. The `target` and `parameters_json` columns identify each analysis. Version 1.1 uses `instances` in place of the earlier `heads` column. Boxes use `[x,y,width,height]`. COCO RLE size is `[height,width]` and runs traverse columns.

Gallery originals can contain location metadata and may sync through your gallery backup settings. They survive app record deletion and are separate from ZIP exports, which contain the prepared copies. Only upload photographs approved for sharing. Export before uninstalling or clearing app data. Neither the APK nor the exports contain the team key.
