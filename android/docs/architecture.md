# Android architecture

[Production code](../app/src/main/java/org/globalwheat/field/) · [JVM tests](../app/src/test/java/org/globalwheat/field/) · [Device checks](../app/src/androidTest/java/org/globalwheat/field/)

WheatField has one application module. Classes share the `org.globalwheat.field` package and use package-private contracts. Keep those access boundaries when extracting a feature. The table maps current responsibilities to source files.

| Area | Entry points | Contract |
| --- | --- | --- |
| Capture and navigation | MainActivity, CaptureScreen, Library, ParameterDialog | Select a project and session. Snapshot the request at intake. Distinguish defaults, pending edits and reruns. |
| Photo intake | PhotoIntake, OriginalAlbum | Keep camera and picker results separate. Publish only confirmed camera bytes to the system gallery. Retry album writes independently of the upload queue. |
| Local records | Store | Normalize to a private JPEG, maintain SQLite links, serialize claims and batch mutations. |
| Network and secrets | Upload, Gateway, Vault | Check policy before work, scope manual IDs, encrypt the team key and handle retries. |
| Model contract | Parameters, Prediction, Profile | Validate per-model settings, parse normalized-image coordinates and persist multi-pass results. |
| Review | Review, Overlay, Distribution, DetectionList, CropData, CropView | Read saved results, aggregate only the chosen scope and crop in memory. |
| Export | Export | Package photos, available raw results and CSV rows with matching record IDs. |

## State and recovery

A new photo starts in `waiting`. A worker claims it as `active`. Success produces `done`. Recoverable interruptions can return it to `waiting`. A terminal failure becomes `failed` until the user retries. Check both queue state and existing result files before editing. A partial profile can already have results while waiting. A completed rerun gets a separate record.

SQLite transactions protect metadata. Filesystem writes have a separate failure boundary. When changing persistence, test interruptions between the file write and state update, and verify that retries recognize completed passes. Keep coordinates tied to the stored JPEG, including after orientation correction. Never transfer one photo's example coordinates to another.

## Where to add tests

Use JVM tests for deterministic parsing, bounding boxes, grouping and missing fields. Use LibraryChecks for SQLite and queue policy. Validate UI, lifecycle, migration and file access on a test device. A gateway response change requires a small synthetic example and expected local result. Record the gateway model ID and coordinate convention in the PR.
