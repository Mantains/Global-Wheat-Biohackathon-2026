# Tracing a field photo to its plot

This design note proposes how a field crew should identify, locate and count photos. Use the [field guide](field-guide.md) for the controls available in your build.

## What should follow a photo

| Record | Identifier and field context | Location to record |
| --- | --- | --- |
| Project or experiment | Keep the team's experiment code alongside its display name. Offer an editable suggestion when the crew has no code. | A named site or reference point for the experiment. |
| Collection session | Give each visit its own ID and a link to the project. Revisiting a field on Tuesday should preserve Monday's observations. | The field or area visited. If it comes from the project, label that source. |
| Plot | Preserve identifiers such as `001` as text. Retain the field layout, including block, row, column and treatments when supplied. Two visits can refer to the same physical plot. | A plot label and, when available, a surveyed or entered plot location. A walking sequence describes sampling order. |
| Image | Give each acquisition its own ID. Carry its plot assignment, field location, acquisition time and observer's note into the export. Link each analysis run to that acquisition. | Store the location associated with the subject separately from the camera's position. Record the source of each point and accuracy when supplied. |

A researcher can photograph a detached ear in the laboratory. That photo should link to the field plot where the ear grew and may have a camera fix at the laboratory. A gallery import should use available source metadata. Leave an unknown capture time or location empty and label the import time separately. For coordinates, use named WGS84 latitude and longitude columns in decimal degrees. GeoJSON encodes a point as `[longitude, latitude]`. [BrAPI images](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/Images) · [GeoJSON coordinates](https://www.rfc-editor.org/rfc/rfc7946#section-4)

## Decisions for the field crew

1. **Start with or without a design file.** Accept a CSV in walking order or let a crew create numbered plots on the phone. Preview the sequence before applying it. Field Book offers local entry creation with a start corner, walking direction and pattern, and can import positions for individual entries. A simple numbered walk covers the first WheatField use case. [Field Book field guide](https://github.com/PhenoApps/Field-Book/blob/main/docs/fields.md) · [Field Book field creation source](https://github.com/PhenoApps/Field-Book/blob/cd1cb478af18b1694f1a3ff060aaa7602c98b10d/app/src/main/java/com/fieldbook/tracker/viewmodels/FieldCreatorViewModel.kt)
2. **Count saved acquisitions per plot.** Show progress such as `Plot 001 · 2 of 3 photos`. Count a capture after saving succeeds. A cancelled crop, upload retry or second model run contributes zero additional captures. Offer a way to return to a plot for extra images.
3. **Record what the observer saw.** On the crop screen accept notes such as “yellow lower leaves” in the observer's own words. Preserve that text separately from model predictions and scores.
4. **Make an exported image understandable on its own.** Include the readable experiment, session, plot and capture number in the filename. Export the exact relative path, permanent image identifier and parent links in the metadata tables. Include the crop, processed dimensions, model identifier and request parameters so a collaborator can reconstruct the input and inspect the saved output.

## Community practices and scope

| Reference | What WheatField can reuse | Work needed for formal exchange |
| --- | --- | --- |
| MIAPPE | Describe the study, biological material, experimental factors, observation units and observed variables. Map the physical plot to an observation unit when the plot is the measured unit. A sampling visit supplies timing and collection context. [MIAPPE overview](https://www.miappe.org/overview/) | Complete the experiment checklist with the study lead. Identify the material and specify trait, method and scale for each formal variable. |
| BrAPI v2.1 | Link an image to an observation unit. Keep the plot's layout or geometry separate from the camera position, image timestamp and filename. [Observation units](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/ObservationUnits) · [Images](https://github.com/plantbreeding/BrAPI/tree/brapi-V2.1/Specification/BrAPI-Phenotyping/Images) | Agree on the receiving system's study and unit IDs, implement the exchange and validate it with that system. |

These are field mappings and design references. A claim of MIAPPE completeness or BrAPI interoperability would require the corresponding validation.
