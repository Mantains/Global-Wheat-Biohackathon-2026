# Android architecture

[Production code](../app/src/main/java/org/globalwheat/field/) · [JVM tests](../app/src/test/java/org/globalwheat/field/) · [Device checks](../app/src/androidTest/java/org/globalwheat/field/)

WheatField has one application module. Classes share the `org.globalwheat.field` package and use package-private contracts. Keep those access boundaries when extracting a feature. The table maps current responsibilities to source files.

| Area | Entry points | Contract |
| --- | --- | --- |
| Capture and navigation | MainActivity, CaptureScreen, Library, ParameterDialog | Select a project and session. Snapshot the request at intake. Distinguish defaults, pending edits and reruns. |
| Photo intake | PhotoIntake, OriginalAlbum | Keep camera and picker results separate. Publish only confirmed camera bytes to the system gallery. Retry album writes independently of the upload queue. |
| Image processing | ImageSettings, ImagePreferences, ProcessingDialog | Define size and quality, persist the two capture defaults and present user choices. |
| Source and geometry | OriginalLink, ImageProcessor, ImageGeometry | Verify original bytes, create a private sRGB JPEG and map examples onto its coordinate system. |
| Local records | Store | Maintain SQLite links and serialize claims and batch mutations. |
| Network and secrets | Upload, Gateway, Vault | Check policy before work, scope manual IDs, encrypt the team key and handle retries. |
| Model catalog | ModelCatalog, ModelPicker, CatalogForm | Restrict destinations to known IDs, stage visibility changes, render and validate controls. |
| Model contract | Parameters, Prediction, Profile, GwhsProfile, ProfileSettings, ResultSummary, ResultPanel | Validate per-model settings, parse normalized-image coordinates and persist multi-pass results. |
| Review | Review, Overlay, Distribution, GwhsTraits, DetectionList, CropData, CropView | Read saved results, aggregate only the chosen scope and crop in memory. |
| Export | Export | Package photos, available raw results and CSV rows with matching record IDs. |

## State and recovery

A new photo starts in `waiting` or `input` when required examples are absent. Worker claims exclude `input`. Completing the inputs moves the record to `waiting` without creating a job. A worker claims it as `active`. Success produces `done`. Recoverable interruptions can return it to `waiting`. A terminal failure becomes `failed` until the user retries. Check both queue state and existing result files before editing. A partial profile can already have results while waiting. A completed rerun gets a separate record.

SQLite transactions protect metadata. Filesystem writes have a separate failure boundary. When changing persistence, test interruptions between the file write and state update, and verify that retries recognize completed passes. Keep coordinates tied to the stored JPEG, including after orientation correction. Never transfer one photo's example coordinates to another.

The GWHS full profile stores `workflow=gwhs-single-ear-v1` with the structure model and snapshots both confidence thresholds in the record. A plain structure request remains a single call. Legacy SPROUT records with `full_profile=true` retain the eight-pass contract. No database migration or result-file rewrite is required. Use this build or later to review GWHS profiles; an earlier app does not understand the new recipe. Structure and Symptom use independent instance IDs and the same JPEG coordinates. Review reads the versioned local summary. Deleting a record removes its raw sidecars and summary.

## Where to add tests

Use JVM tests for deterministic parsing, bounding boxes, grouping and missing fields. Use LibraryChecks for SQLite and queue policy. Validate UI, lifecycle, migration and file access on a test device. A gateway response change requires a small synthetic example and expected local result. Record the gateway model ID and coordinate convention in the PR.


## Original links and replacement

Schema 4 adds original_uri, original_hash, long_edge and jpeg_quality. Schema 3 rows retain their existing files and get no guessed links or image settings. Camera originals use a MediaStore URI. Gallery documents use persisted read access when the provider supports it. A pending album save can temporarily use a private path. Store updates the link after album retry and releases document access after deletion of the last referring record.

ImageSettings.fit is a pure sizing function. ImageProcessor performs decoding on the worker thread. A change of preset requires a matching SHA-256 fingerprint. A missing or changed original fails the rebuild. An unchanged preset can reuse the saved copy. Geometry uses independent X and Y ratios after integer rounding. Masks and boxes from completed runs remain tied to their own JPEG.

For an in-place batch, stage new files first, then check every snapshot inside a transaction shared with worker claims. Roll back all metadata if any photo changed. Delete staged files on failure or old copies after commit. SQLite cannot atomically delete files. A process death between staging and cleanup can leave unreferenced private copies. Preserve referenced files when introducing any future cleanup job.

A downgrade to an app that expects schema 3 cannot open schema 4. Recover with a compatible forward build and the same signing identity. Never clear a participant's storage to downgrade.

## Adding a gateway model

Check the authenticated directory and the provider documentation first. Do not copy deployment details, credentials or user photos into the repository. Add a reviewed ID, two display descriptions, an output kind and validated controls to ModelCatalog. The HTTPS destination stays fixed in Gateway. Never accept a caller-supplied host or forward the team token to another domain.

Add request serialization and synthetic response tests to ModelCatalogTest. For a new output type, define its local view, unit of measurement, upload checks and export fields. Only instance results enter object-count distributions. Confirm that hiding the model still allows old records to load. Update the field guide and use the review checklist before enabling a model by default.

### Field traceability in schema 6

Each capture owns one immutable acquisition snapshot. Repeated analyses keep the capture reference. Moving a record changes its current filing location and preserves its acquisition context. Schema 6 assigns external IDs to existing projects, sessions and captures; historical acquisition details that cannot be reconstructed stay unknown. A downgraded binary cannot open schema 6. Retain the database and use a forward build signed with the same key for recovery.

Plot progress counts successful acquisitions within the SQLite transaction that saves the record. Normalized analysis images and camera originals link by capture ID. GPS measurements, time sources and manually assigned field coordinates are stored separately. See [field traceability](field-traceability.md).

### Capture numbers in schema 7

Each successful acquisition gets the next number for its original experiment, session and plot. Unassigned photos have their own sequence within the session. SQLite allocates the number in the transaction that creates the capture and advances the field route. A retry or a new analysis of the same acquisition keeps the original number.

Migration assigns numbers in ascending original capture ID order, even when only a later analysis survives. A moved record keeps its capture scope. Removing individual records leaves the counter at its highest assigned number while that scope has any surviving captures. Removing its last capture resets the next number to 1. The permanent image ID in the records table distinguishes images across resets. New exports resolve visible filename collisions within the destination. Existing gallery files retain their names. Use a schema-7-compatible build with the same signing identity to reopen an upgraded database.

### Offline field layout

The field design viewer uses [Leaflet 1.9.4](https://github.com/Leaflet/Leaflet/tree/v1.9.4) for its flat coordinate system, gestures, controls and canvas tile lifecycle. [RBush 3.0.1](https://github.com/mourner/rbush/tree/v3.0.1) indexes plot and block rectangles for visible-tile drawing and hit testing. Both browser distributions and their licenses ship in Android assets. A capped in-memory overview replaces individual shapes at distant zoom levels.

FieldMapAssets serves a consistent snapshot of one session and an allowlist of bundled files to the WebView. The viewer has no native scripting bridge, file access or external network access. Refresh progress by reopening the viewer.
