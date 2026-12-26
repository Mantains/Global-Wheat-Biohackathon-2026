# WheatVision Android history

[简体中文](CHANGELOG.zh-CN.md)

Build numbers come from the APK manifest. Historical links point to source commits on the Android branch. Versions before 1.3.1 retain their original two-part names. These are development builds for field evaluation.

## Unreleased

## 1.18.0 (build 29)

- Save photos and plot progress without a team key in **Capture only**. Build 29 adds this default to the earlier build 28 preview. Local photos stay out of the upload queue even after you enable analysis. Export them from Library.

- Preview the sample plot map before importing a CSV. Reopen a saved map from Capture, Review or the session in Library.
- Search by accession on the map. Use **Choose plot** on Capture to find the next plot by block, ID, printed number or accession.
- Check which session and how many plots a replacement affects. Sessions with maps now require explicit confirmation before deletion.
- Find WheatVision by the Global Wheat logo and check the installed version at the top of Settings.
- Tap a peduncle or another structure in a GWHS full profile to inspect its saved mask and measurements. Only spikelets contribute to the spikelet count.

## 1.17.1 (build 27)

- Save a sample field design with 300 accessions in three complete blocks. Tap a plot on the map to read its accession.
- Start new plots with a target of three photos. Imported targets and existing sessions keep their own values.

## 1.17.0 (build 26)

- Pan and pinch to explore a large field design offline. Find a plot by its ID or printed number, jump to the current plot, or fit the whole field on screen.
- Tap a plot to see its block, position and photo progress. At a distance, colors show where collection is complete.

## 1.16.0 (build 25)

- Review a session's field design after importing or creating plots. See the current plot and each plot’s saved photo count against its target.
- Read plots by block and field row and column. Designs without usable coordinates show sampling order within each block.

## 1.15.0 (build 24)

- See how many photos and analyses are included when exporting an entire project from Library.
- Open manifest.json to find each model step and its saved output, including interrupted runs. Join result tables on record_id and filter by block in a spreadsheet.
- See why a preview layer is unavailable, choose visible models with a single Save, and distinguish waiting uploads from work in progress.

## 1.14.1 (build 23)

- Choose a destination folder once to save both a project ZIP and a matching folder you can browse.
- Read photo titles and new image filenames without random IDs. Use the permanent image ID in the exported tables to link analyses.

## 1.14.0 (build 22)

- Identify a photo by its experiment, session, plot and capture number on record cards and in exports. Repeat analyses keep the same photo label.
- See the current block and plot before and after taking a photo. During cropping, check the capture GPS or see why it is missing.
- Edit long field notes from Library. Use the export field dictionary to link images, plots and model results.

## 1.13.0 (build 21)

- Create plots on the phone or import a design with per-plot photo targets. See the saved count before moving to the next plot.
- Set experiment and session IDs, record field locations and add a photo note while cropping. Camera photos can also record a measured location.
- Find images by experiment, session and plot in the gallery and project ZIP. Export the field design, capture times, coordinates, notes and analysis settings together.

## 1.12.1 (build 20)

- Select field design CSV files that Android Downloads labels as comma-separated values, including the saved sample.

## 1.12.0 (build 19)

- Start a single-ear full profile with GWHS Structure and Symptom. Adjust the two confidence thresholds or choose the eight-pass SPROUT recipe in Parameters.
- Review matched, ambiguous and unmatched spikelets and export the original predictions with the match IDs and scores. Existing records keep their saved workflow.

## 1.11.0 (build 18)

- Choose either GWHS Mask2Former model to inspect a single ear and adjust its confidence threshold.
- See predicted classes in object details and export their exact labels in objects.csv.

## 1.10.2 (build 17)

- Turn masks, boxes and scores on or off when reviewing a photo or an individual spike.

## 1.10.1 (build 16)

- Frame a photo and compare upload sizes with the save action always in reach.
- Open a spike from the photo or its list and return to the same place in Review.

## 1.10.0 (build 15)

- Inspect the source resolution and choose a crop before saving the analysis JPEG.
- Import the field sampling order and attach a plot number as each photo is saved.
- Detect spikes across a photo, then inspect the spikelets detected within each spike.

## 1.9.1 (build 14)

- Share Settings on a projector or video call. The team key editor stays hidden from screenshots and screen sharing.

## 1.9.0 (build 13)

- Choose which of the 15 reviewed gateway models appear in the model picker. Keep three familiar models as defaults. Full profile remains a separate workflow.
- Configure model-specific upload inputs. Hold incomplete examples outside the upload queue.
- Show class masks, estimated counts, feature dimensions, answers and edited images separately from instance counts. Export exact estimates and raw JSON.

## 1.8.0 (build 12)

- Choose Fast or High resolution for capture, pending records and reruns. Preserve the existing JPEG when no change is requested.
- Link new records to their originals, verify source content before rebuilding, and remap SAM examples to the new JPEG dimensions. Older records keep their saved copies.
- Add image preparation settings to records.csv. Original locations and fingerprints remain private.

## 1.7.0 (build 11)

- Camera saves an unmodified original to Pictures/WheatField. Gallery imports keep their existing originals. A failed album write can be retried separately from analysis.
- Extract Capture controls, photo intake and original storage from MainActivity. Existing app records and exports keep their previous formats.

## 1.6.2 (build 10)

- Settings displays the packaged version and build code. Build metadata and this history are checked together.
- Add a repeatable debug packaging task, contributor checks and separate field and development guides. No database or gateway changes.

## 1.6.1 (build 9)

[fcf0a00](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/fcf0a00faac94c2d2e6d2f50deee562a5302564c) — Edit a queued record or multiple records before upload.

## 1.6.0 (build 8)

[8981f7d](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/8981f7d0a2a325087be1942c9c7abc9b4b952576) — Improve Capture, Review and Library navigation and selection feedback.

## 1.5.0 (build 7)

[870fbf5](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/870fbf50ca025157e318accee76166257c0dbfd5) — Move records across projects, delete projects and control automatic uploads.

## 1.4.0 (build 6)

[1ba9705](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/1ba970587edf3be4da5541ce3aa33458335b60c8) — Add sessions, result groups, record management and English/Chinese settings.

## 1.3.1 (build 5)

[1e6138a](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/1e6138a8c9062219df5782a8e4f18fd43e530d07) — Show in-memory crops and trait labels.

## 1.3 (build 4)

[853fa43](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/853fa43e4f940ebe5d052c37617f9fa119a059a1) — Make Review local and add direct navigation between result levels.

## 1.2 (build 3)

[e8b393f](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/e8b393fbb8da8fa24365a1aed737113abe6a9f88) — Add multi-pass profiles and multi-photo review.

## 1.1 (build 2)

[ee8d843](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/ee8d843596e1cad7d29f75727c70585cffcb0001) — Add English controls, spikelet counts and gateway parameters.

## 1.0 (build 1)

[0770912](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/commit/07709125ab4ffdb0c3b8ed807288b2e01e425601) — Capture, queue, segment and export wheat head records.
