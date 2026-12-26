# WheatVision · Global Wheat BioHackathon

English · [简体中文](README.zh-CN.md)

WheatVision is an Android client for collecting wheat photos in the field. A researcher can capture a session offline, submit selected work to the team gateway, inspect saved masks and counts, and export the records for analysis.

[Download Android test builds](https://github.com/Mantains/Global-Wheat-Biohackathon-2026/releases) and check the version at the top of **Settings**. In 1.18.0 and later, try **Capture → Preview sample plot map** in an empty session or **Plot map** in a planned session.

**Android integration branch** · `android/wheatfield` · [Build history](android/CHANGELOG.md) · [Current build metadata](android/version.properties)

| I want to… | Start here |
| --- | --- |
| Collect, review or export photos | [Field guide](android/docs/field-guide.md) |
| Set up a sampling route or try the 300-accession trial | [Field sampling](android/docs/field-sampling.md) · [Sample CSV](android/app/src/main/assets/field-design.csv) |
| Join exported photos, plots and detections | [Export reference](android/docs/export-reference.md) · [Field traceability](android/docs/field-traceability.md) |
| Build the app or run checks | [Android quick start](android/README.md) |
| Join the Android team | [Collaboration guide](android/CONTRIBUTING.md) |
| Plan work or review a change | [Project charter and working agreements](AGENTS.md) |
| Understand data flow and failure cases | [Architecture](android/docs/architecture.md) |
| Prepare an Android build | [Release procedure](android/docs/releases.md) |
| Use the original hackathon environment | [Renku and Python examples](docs/renku.md) · [Contributor guidelines](docs/CONTRIBUTING.md) |

The Android client lives in `android/`. The original Renku environment and Python examples share this repository. The [gateway](https://github.com/UTokyo-FieldPhenomics-Lab/gwhs-biohackathon-api-gateway) is maintained separately. Never include a team key or private field data in an issue, commit or test fixture.
