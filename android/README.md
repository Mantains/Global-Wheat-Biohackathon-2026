# WheatField for Android

WheatField 1.1 captures field photographs, queues offline work and sends normalized JPEGs to the [Global Wheat gateway](https://github.com/UTokyo-FieldPhenomics-Lab/gwhs-biohackathon-api-gateway). See the [five-page model and parameter guide](WheatField-Model-Guide.docx) for the 15 gateway IDs and their outputs.

## Field workflow

1. Tap the project title to select, create or rename a collection. Add plot and cultivar notes by opening a record.
2. Select **Wheat heads** for plants in a field or **Spikelets** for a close-up of one ear. Start with **SPROUT 2**. A count of 31 can mean the model reached its limit. Check the overlay before using the count.
3. Choose **Camera** or **Gallery**. The app corrects orientation, scales the long side to at most 1008 px and saves an sRGB JPEG at quality 93. To retain a full-resolution original, take a photo outside the app and import it.
4. Enter the team key under **Settings** when ready to upload all queued photos to api.global-wheat.com. The app encrypts it with Android Keystore. **Queue** shows the current project. Pause and resume apply across projects.
5. Inspect masks, boxes and available scores. **Count spikelets** uses SPROUT 2 on an existing head photo. **Run again** creates a separate record with independent model settings. Neither changes the first result.
6. In **Summary**, select the target to see totals and the latest 30 completed results. Counts include repeated analyses and overlapping views. Separate repeated records before reporting plot totals.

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
