# Collecting field photos and counting spikelets per spike

## Field sampling plan

| Person and task | Interaction | Acceptance check |
| --- | --- | --- |
| The trial coordinator prepares the walk | Import a CSV for the collection session and confirm the plot order on the phone. For an ARC(B)D trial, include the allocated check and test plots in walking order. | The preview retains identifiers such as 001. An invalid replacement leaves the current design available. |
| The field researcher photographs a plot | Check the active plot before opening the camera. Inspect the oriented source image, frame the target region and select the analysis JPEG resolution. | The original is available after cropping. Canceling a record leaves the same plot selected. Saving it also records the plot assignment. |
| The researcher samples the next plot | Advance after saving, or keep the same plot to take another view. | The next visit can be resumed offline. A rerun of an existing record consumes no plot. |
| A reviewer checks a multi-spike photo | Open the analysis, choose a detected spike, then inspect its spikelets. | Each spikelet has a parent spike. A spike with a completed empty result has a count of zero. A missing result remains pending. |

## On the phone

In **Prepare photo**, drag a corner or tap **Crop coordinates**. Choose **Fast** or **High resolution** to see the upload dimensions. **Full image** restores the original frame. **Save photo** confirms the displayed region and plot.

In **Review**, open a **Spikelets per spike** photo. Under either preview, toggle **Mask**, **Boxes** or **Score**. Boxes include the detection numbers. Unavailable layers are dimmed. Tap a spike on the image or choose its row to inspect the spikelet crops, sizes and available scores. Tap **‹ Spikes** or use Android Back to return to the photo. **Pending analysis** means that the spike has no saved spikelet result yet.

## Analysis contract

The multi-spike workflow uses the gateway's SPROUT 2 instance model with the prompt `wheat head` on the analysis JPEG. For each detected spike it submits a crop using the prompt `wheat spikelet`. A photo with four detected spikes therefore needs five successful inference requests. The queue controls when these requests may run. Review uses the saved responses.

Record coordinates in the oriented image. The acquisition crop specifies the region of the original used to prepare the analysis JPEG. A spike box locates a crop in that JPEG. A spikelet box belongs to the individual spike response. Locate a spikelet on the analysis JPEG by adding the spike crop's left and top offsets to its local coordinates. Retain the crop origin, scale and dimensions alongside the predictions so exported results can also be mapped to the original.

Predicted spikelets in overlapping spike crops can include a neighboring spike's tissue. Check the per-spike crops when interpreting sums. Detection quality depends on visible detail at the selected resolution.

## Photo and analysis identifiers

In records.csv, `capture_id` identifies the acquired photo and `id` identifies its analysis record. New reruns share the original capture ID and keep independent results. Historical records without an explicit relationship use their own record ID. Within a run, use the spike ID together with the record ID to identify a spike. Include its parent spike ID when looking up a spikelet.

## Components

The field sheet follows the one-entry-per-row convention documented by PhenoApps Field Book. Apache Commons CSV reads quoted fields and embedded newlines. Optional columns stay associated with the capture. The default randomized complete block example contains 300 synthetic accessions in each of three blocks. Each block has 15 rows and 20 columns, with a target of three photos per plot. To reproduce the allocation in Python, start each block with ACC-001 through ACC-300 in ascending order, then shuffle the list with `random.Random(20261210 + block_number - 1).shuffle(accessions)`. Assign the result in physical row-major order. CSV records follow a serpentine walk, with even rows visited in reverse column order. Download the [sample field sheet](../app/src/main/assets/field-design.csv). [Field Book field formats](https://github.com/PhenoApps/Field-Book/blob/main/docs/fields.md) · [Apache Commons CSV](https://commons.apache.org/proper/commons-csv/)

CanHub's Android Image Cropper supplies the selection handles. Android ImageDecoder orients and scales the confirmed region and AndroidX WorkManager manages connectivity and retries. WheatField implements the plot transaction and the per-spike response relationships. [CanHub Android Image Cropper](https://github.com/CanHub/Android-Image-Cropper)
