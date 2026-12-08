# WheatField for Android

WheatField 1.3 captures field photographs, queues offline work and sends normalized JPEGs to the [Global Wheat gateway](https://github.com/UTokyo-FieldPhenomics-Lab/gwhs-biohackathon-api-gateway). See the version 1.1 [five-page model and parameter guide](WheatField-Model-Guide.docx) for the 15 gateway IDs and their outputs.

## Field workflow

1. Tap the project title to select, create or rename a collection. Add plot and cultivar notes by opening a record.
2. Select **Wheat heads** for plants in a field or **Spikelets** for a close-up of one ear. Start with **SPROUT 2**. A count of 31 can mean the model reached its limit. Check the overlay before using the count.
3. Choose **Camera** or **Gallery**. The app corrects orientation, scales the long side to at most 1008 px for standard capture or 3072 px and 3.8 MP for Full profile and saves an sRGB JPEG at quality 93. To retain a full-resolution original, take a photo outside the app and import it.
4. Enter the team key under **Settings** when ready to upload all queued photos to api.global-wheat.com. The app encrypts it with Android Keystore. **Queue** shows the current project. Pause and resume apply across projects.
5. Inspect masks, boxes and available scores. **Count spikelets** uses SPROUT 2 on an existing head photo. **Run again** creates a separate record with independent model settings. Neither changes the first result.
6. In **Review**, choose **Wheat heads** or **Spikelets**, then **Counts** for distributions and counts by photo. Counts include repeated analyses and overlapping views. Separate repeated records before reporting plot totals.

## Full profile for one ear per image

On **Capture**, choose **Full profile**, then use Camera or Gallery. On a saved photo, tap **Run full profile** to keep the first result and analyze the same stored JPEG. In **Capture**, use **Run full profile on saved photos** to queue multiple records. Older images cannot regain original detail. For close-ups, import full-resolution originals where possible.

Each photo makes eight sequential requests to the team gateway. The queue saves each successful JSON response before the next request. Retry resumes at the first missing pass. Pausing takes effect between requests. A completed profile needs all eight responses, including valid empty responses. The raw layers can be viewed offline.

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
2. **Photos** lists records. Tap the thumbnail for the image or the number on the right to go straight to the individual detections. **Counts** shows the distribution and a row per image. **Traits** uses only saved full profiles. **Filter photos** limits the active target to a subset.
3. On a photo, switch between **Image**, **Heads** or **Spikelets**, and **Traits** when available. Choose **Layer** for stored profile masks. Dense overlays start with boxes and score labels hidden. Toggle them independently.
4. Tap a detection in the image or list to open its location and measurements. **Previous** and **Next** move between detections. The heading uses the original detection ID, while the position counter shows the browsing order. Back returns to the previous level and preserves the list position.

Each detection row draws its bounding box directly from a shared, in-memory copy of the saved photo. Review creates no thumbnail files or disk cache. By default, **Focus mask** dims the surrounding pixels when a mask is available. Full profiles show health, development, symptoms, black spots and experimental tip overlap together. Tip overlap measures the fraction of the instance covered by the terminal mask. It cannot confirm tip identity. Count-only rows show the available model labels and measurements.

For each of four traits the app intersects an instance mask with every class mask from the corresponding pass. A class gets the label only when it covers more than half of the instance area. Ties, weak coverage or missing masks yield **Unassigned**. The two symptom tasks are independent and can disagree. Health and symptom classes describe visible appearance and cannot establish the cause of stress.

### Compare profiles

**Review → Spikelets → Traits** starts with all completed profiles for this target. Tap **Filter photos** to include any subset. The charts pool spikelets across selected records, including unassigned observations in the denominator. Photo counts include completed profiles with zero detections. Repeat analyses contribute separately. Area uses pixels of the stored JPEG, so compare sizes only with consistent framing and resolution. A 31-instance result can be truncated.

The project ZIP adds **spikelets.csv** with one row per instance, box dimensions, area, width/height ratio, score, trait labels and individual coverage fractions. Join to records.csv on photo_id = id. **profiles/{id}/** contains raw JSON for each pass, including compressed masks and boxes, and a summary.json with prompts and local results. Incomplete runs export available passes without adding observations to the review distributions. The ZIP always exports the project, even when Review is filtered.

## Models and Pro mode

| Capture model | Controls | Limits |
| --- | --- | --- |
| SPROUT 2 | Target prompt | 31 instances. Palette similarity scores are uncalibrated. |
| SAM 3.1 | Prompt, threshold, input size, optional example boxes and points on reruns | Default app threshold 0.31, size 1008 px. |
| WeVisOne | Prompt, maximum instances | Default 64, range 1–100. No scores. |

Use the **Model** picker on Capture. **Pro mode** saves numeric settings per model. The selected target carries across models. A record retains the exact request parameters used at intake, including when retried. Example coordinates use the saved JPEG, with origin at the top left. Use one JSON array for each field, such as `[[20,40,30,50,1]]` for boxes or `[[35,60,1]]` for points. Label 1 indicates a positive example and 0 a negative one.

## Export and privacy

**Export ZIP** includes project records in records.csv, instance coordinates and scores in objects.csv, and photos/{id}.jpg with the matching raw result JSON when available. The target and parameters_json columns identify each analysis. Version 1.1 uses instances in place of the earlier heads column. Boxes use [x,y,width,height]. COCO RLE size is [height,width] and runs traverse columns.

Only upload photographs approved for sharing. Export before uninstalling or clearing app data. Neither the APK nor the exports contain the team key.

## Build and test

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and platform-tools. Set ANDROID_HOME or sdk.dir in local.properties. Minimum supported device version is Android 9. From this directory run

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Debug builds are for development and field evaluation. Keep signing keys, credentials and field data outside Git.
