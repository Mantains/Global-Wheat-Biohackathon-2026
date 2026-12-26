# Tracing a field photo to its plot

[简体中文](field-traceability.zh-CN.md)

WheatVision keeps the original experiment, session and plot alongside each acquisition. Use the [field guide](field-guide.md) for the controls and the [export reference](export-reference.md) for the corresponding columns.

## What should follow a photo

| Record | Identifier and field context | Location to record |
| --- | --- | --- |
| Project or experiment | Keep the team's experiment code alongside its display name. Offer an editable suggestion when the crew has no code. | A named site or reference point for the experiment. |
| Collection session | Give each visit its own ID and a link to the project. Revisiting a field on Tuesday should preserve Monday's observations. | The field or area visited. If it comes from the project, label that source. |
| Plot | Preserve identifiers such as `001` as text. Retain the field layout, including block, row, column and treatments when supplied. Two visits can refer to the same physical plot. | A plot label and, when available, a surveyed or entered plot location. A walking sequence describes sampling order. |
| Image | Give each acquisition its own ID. Carry its plot assignment, field location, acquisition time and observer's note into the export. Link each analysis run to that acquisition. | Store the location associated with the subject separately from the camera's position. Record the source of each point and accuracy when supplied. |

A researcher can photograph a detached ear in the laboratory. That photo should link to the field plot where the ear grew and may have a camera fix at the laboratory. A gallery import should use available source metadata. Leave an unknown capture time or location empty and label the import time separately. For coordinates, use named WGS84 latitude and longitude columns in decimal degrees. GeoJSON encodes a point as `[longitude, latitude]`. [BrAPI images](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/Images) · [GeoJSON coordinates](https://www.rfc-editor.org/rfc/rfc7946#section-4)

## Decisions for the field crew

1. **Set up the walk.** On **Capture**, import a CSV in walking order or use **Create plots** for a numbered walk. Preview the sequence before applying it. The sample CSV covers three blocks of 300 plots, with three photos per plot. Use **Plot map → Find** to locate a plot by full ID, printed number or accession. Field Book also supports a start corner, walking direction and pattern when creating entries. [Field Book field guide](https://github.com/PhenoApps/Field-Book/blob/main/docs/fields.md) · [Field Book field creation source](https://github.com/PhenoApps/Field-Book/blob/cd1cb478af18b1694f1a3ff060aaa7602c98b10d/app/src/main/java/com/fieldbook/tracker/viewmodels/FieldCreatorViewModel.kt)
2. **Track saved acquisitions per plot.** Capture shows progress such as `Plot 001 · 2/3 photos`. The app adds to that count after a photo saves successfully. A cancelled crop, upload retry or second model run contributes zero additional captures. Tap the active plot button, then **Choose plot**, to return for extra views.
3. **Record what the observer saw.** Enter **Photo note** in **Prepare photo**. In **Capture details**, check the note, acquisition time and separate camera and field location sources. An image-level field position takes precedence over the plot, session and project positions, in that order.
4. **Trace an exported analysis to its acquisition.** The JPEG filename includes readable experiment, session and plot codes and the capture number. **Library → Export entire project** saves a ZIP and a matching folder. Use `field_design.csv` to include plots with no photos, `records.csv` for image paths and acquisition metadata, and `manifest.json` for each model step. Join analyses by `record_id` within the export. Use the permanent `image_id` to group reruns of the same acquisition. A readable label such as `EXP1-S1-P01-#1` follows a photo after a move or rerun. If all records in its original numbering scope are deleted, a later photo can reuse its label and has a different `image_id`.

## Community practices and scope

| Reference | What WheatVision can reuse | Work needed for formal exchange |
| --- | --- | --- |
| MIAPPE | Describe the study, biological material, experimental factors, observation units and observed variables. Map the physical plot to an observation unit when the plot is the measured unit. A sampling visit supplies timing and collection context. [MIAPPE overview](https://www.miappe.org/overview/) | Complete the experiment checklist with the study lead. Identify the material and specify trait, method and scale for each formal variable. |
| BrAPI v2.1 | Link an image to an observation unit. Keep the plot's layout or geometry separate from the camera position, image timestamp and filename. [Observation units](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/ObservationUnits) · [Images](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/Images) | Agree on the receiving system's study and unit IDs, implement the exchange and validate it with that system. |

These are field mappings and design references. A claim of MIAPPE completeness or BrAPI interoperability would require the corresponding validation.
