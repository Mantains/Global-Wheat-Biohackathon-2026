# Collecting field photos and counting spikelets per spike

[简体中文](field-sampling.zh-CN.md)

## Field sampling plan

| Person and task | Interaction | Acceptance check |
| --- | --- | --- |
| The trial coordinator prepares the walk | Import a CSV for the collection session and confirm the plot order on the phone. For an ARC(B)D trial, include the allocated check and test plots in walking order. | The preview retains identifiers such as 001. An invalid replacement leaves the current design available. |
| The field researcher photographs a plot | Check the active plot before opening the camera. Inspect the oriented source image, frame the target region and select the analysis JPEG resolution. | The original is available after cropping. Canceling a record leaves the same plot selected. Saving it also records the plot assignment. |
| The researcher samples the next plot | Advance when the current plot reaches its target, or keep the same plot to take another view. | The next visit can be resumed offline. A rerun of an existing record leaves the sampling count unchanged. |
| A reviewer checks a multi-spike photo | Open the analysis, choose a detected spike, then inspect its spikelets. | Each spikelet has a parent spike. A spike with a completed empty result has a count of zero. A missing result remains pending. |

## On the phone

1. In **Capture**, select the project and session. Tap **Create plots** for a numbered walk or **Import field design → Choose CSV** for an existing layout. Preview the sampling order and tap **Use design**. To explore the example without importing it, tap **Preview sample plot map** before setting up the walk. Use **Save sample CSV** to save an editable copy. It has 900 plots, with 300 synthetic accessions in each of three blocks and a target of three photos per plot.
2. Open **Plot map** on Capture, Review or an expanded session in Library. Use **Fit field**, drag or pinch to navigate, and use **Find** to locate a plot by full ID, printed number or accession. Tap a plot to see its progress and any accession entered in the design. **Current plot** centers the map on the active plot. To change the capture assignment, tap **Choose plot** on Capture, search for the plot or accession, then select a result.
3. If the photo contains several spikes and you want an individual count for each, choose **Spikelets per spike** on Capture before taking or importing it. On a completed record, **Count spikelets per spike** starts a separate analysis of the saved photo.

In **Prepare photo**, drag a corner or tap **Crop coordinates**. Choose **Fast** or **High resolution** to see the upload dimensions. **Full image** restores the original frame. **Save photo** confirms the displayed region and plot.

In **Review**, open a **Spikelets per spike** photo. Under either preview, toggle **Mask**, **Boxes** or **Score**. Boxes include the detection numbers. Unavailable layers are dimmed. Tap a spike on the image or choose its row to inspect the spikelet crops, sizes and available scores. Tap **‹ Spikes** or use Android Back to return to the photo. **Pending analysis** means that the spike has no saved spikelet result yet.

## Analysis contract

The multi-spike workflow uses the gateway's SPROUT 2 instance model with the prompt `wheat head` on the analysis JPEG. For each detected spike it submits a crop using the prompt `wheat spikelet`. A photo with four detected spikes therefore needs five successful inference requests. The queue controls when these requests may run. Review uses the saved responses.

Record coordinates in the oriented image. The acquisition crop specifies the region of the original used to prepare the analysis JPEG. A spike box locates a crop in that JPEG. A spikelet box belongs to the individual spike response. Locate a spikelet on the analysis JPEG by adding the spike crop's left and top offsets to its local coordinates. Retain the crop origin, scale and dimensions alongside the predictions so exported results can also be mapped to the original.

Predicted spikelets in overlapping spike crops can include a neighboring spike's tissue. Check the per-spike crops when interpreting sums. Detection quality depends on visible detail at the selected resolution.

## Photo and analysis identifiers

Choose **Library → Export entire project** to save a ZIP and a matching browsable folder. Start with `manifest.json` to find the whole-photo detector response and each saved per-spike response. Join `spikes.csv` and `spikelet_instances.csv` on both `record_id` and `spike_id`. Keep completed parents with zero children when summarizing counts. A pending parent has a blank count.

In `records.csv`, `id` (also `record_id`) identifies an analysis record. Reruns share the same permanent `image_id` and local `capture_id` and keep independent results. Historical records without an explicit relationship use their own record ID as `capture_id`. Use `image_id` to count distinct acquisitions represented in the export. See the [field guide](field-guide.md) for capture and review controls and the [export reference](export-reference.md) for geometry and joins.

## Components

The field sheet follows the one-entry-per-row convention documented by PhenoApps Field Book. Apache Commons CSV reads quoted fields and embedded newlines. Optional columns stay associated with the capture. The default randomized complete block example contains 300 synthetic accessions in each of three blocks. Each block has 15 rows and 20 columns, with a target of three photos per plot. To reproduce the allocation in Python, start each block with ACC-001 through ACC-300 in ascending order, then shuffle the list with `random.Random(20261210 + block_number - 1).shuffle(accessions)`. Assign the result in physical row-major order. CSV records follow a serpentine walk, with even rows visited in reverse column order. Download the [sample field sheet](../app/src/main/assets/field-design.csv). [Field Book field formats](https://github.com/PhenoApps/Field-Book/blob/main/docs/fields.md) · [Apache Commons CSV](https://commons.apache.org/proper/commons-csv/)

CanHub's Android Image Cropper supplies the selection handles. Android ImageDecoder orients and scales the confirmed region and AndroidX WorkManager manages connectivity and retries. WheatVision implements the plot transaction and the per-spike response relationships. [CanHub Android Image Cropper](https://github.com/CanHub/Android-Image-Cropper)
