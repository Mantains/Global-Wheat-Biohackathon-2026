# WheatVision working agreements

English · [简体中文](AGENTS.zh-CN.md)

These instructions apply to human contributors and coding agents on the Android track. Read [the event contribution rules](docs/CONTRIBUTING.md) as well. The original [Renku instructions](docs/renku-agents.md) apply to the Python environment, examples and gateway experiments. Keep the event's security and human review requirements in both tracks.

## Mission and decision rules

Help a field researcher take an image offline, choose the intended analysis, recover from an interrupted upload, inspect the saved result and export it with enough context to reproduce the request. The Android team owns that workflow. Gateway operators own inference, model training and class definitions.

Prioritize loss of data or unintended uploads first, then incorrect measurements or broken recovery, then friction during capture and review. For a proposed change, name the affected user, expected outcome and a reproducible acceptance test. Record one accountable owner and a reviewer on the issue. Move work through **Proposed → Ready → In progress → Review → Verified**. Link the PR and test evidence before closing.

| Proposed next work | Done when |
| --- | --- |
| P0 · Protect field records on upgrades | A populated previous schema upgrades with intact links, requests and files. A failed migration leaves the original data recoverable. |
| P1 · Exercise offline recovery | A synthetic interrupted profile resumes at the first missing pass. Review performs zero requests and creates no crop files. |
| P1 · Check export integrity | A fixture with repeats, zero detections and mixed models round-trips through ZIP and CSV with correct record IDs, dimensions and parameters. |
| P2 · Reduce UI coupling | Extract one screen at a time from MainActivity with navigation and selection checks in both languages. |

These are proposed priorities. Use the issue tracker for assignment and status. Revisit priorities after field feedback.

## Stack and boundaries

- Native Android, Java 17 and framework Views. Use the checked-in Gradle Wrapper, Android Gradle Plugin and SDK settings in [app/build.gradle](android/app/build.gradle).
- SQLiteOpenHelper for records, app-private JPEG and JSON files, AndroidX WorkManager for uploads, Android Keystore for credentials. HTTP and JSON contracts live in Gateway, Parameters and Prediction. See [architecture](android/docs/architecture.md).
- Keep UI code focused on rendering and intent handling. Put record invariants and atomic writes in Store. Keep model-specific parsing, geometry and statistics testable without an Activity. Prefer small, independent extractions over unrelated rewrites.
- Use four spaces, descriptive Java names and UTF-8. Keep diffs focused. Explain coordinate systems, state transitions and non-obvious constraints. Avoid formatting unrelated code. Discuss new dependencies, storage formats or platform requirements in the PR.
- Reuse Android platform APIs and maintained open-source components for common tasks. Check the upstream license, supported Android versions and behavior on a phone. Keep plot assignment, workflow provenance and other field-specific rules in the app. Document the reason when a custom implementation is necessary.
- English is the default UI. Supply Simplified Chinese through the existing localization path. Use consistent units and accessible labels, 48 dp touch targets and text in addition to status colors. Check large text and narrow screens. Update both language editions of affected Android documentation in the same PR and keep their language links.

## Product invariants

1. Preserve project → session → record identity, image dimensions, model, parameters and timestamps. Separate reruns keep the original result. Reject stale or active batch edits atomically.
2. Respect upload preferences and the scope of manual requests. Saving edits cannot enqueue a job. Review reads local data only. Crop previews stay in memory.
3. Treat each model's missing scores, empty results and instance limits explicitly. Keep raw outputs traceable. Describe screening labels as predictions. Avoid diagnostic claims.
4. Keep secrets, signing material, private photos, raw responses, local databases, screenshots and APKs out of Git. Never inspect, print or commit credentials. Use synthetic fixtures. Live uploads need approved data and authorization.
5. Keep application ID, signing identity and migrations compatible. Never uninstall or clear a participant's app to fix an upgrade. Document recovery before changing persistent formats.

## Development and review

Use the [Android collaboration guide](android/CONTRIBUTING.md) for branch setup, review responsibilities and cross-module handoffs. Record who owns the change and who verifies it in the issue or PR. Keep image preparation controls independent from gateway model parameters. New presets require sizing and geometry tests. Source access changes require data-loss and privacy checks.

- Start from `android/wheatfield`. Use a short-lived `feat/<topic>`, `fix/<topic>` or `chore/<topic>` branch. Target the Android integration branch in the PR. Leave the event's `main` branch and Renku configuration alone for Android work.
- Enable the [repository hooks](.githooks/pre-commit) with `git config core.hooksPath .githooks`. Never bypass them. Agents must have explicit authorization to commit or publish. Human contributors own and review generated code.
- Before review, run [the build checks](android/README.md), include a regression test for behavior changes, and report any skipped checks. For UI changes include sanitized evidence. For persistence changes include migration, rollback and export impact. For gateway changes include a synthetic contract example.
- Keep the field guide and Unreleased notes current. Follow the [release checklist](android/docs/releases.md) for a distributed build. Tag the reviewed commit once. Keep artifacts outside the source tree.

## Code of conduct

Use respectful, inclusive language. Address the behavior or evidence under review. Credit contributors and data providers. Make room for colleagues across languages and time zones by summarizing decisions in writing. Harassment, discrimination, intimidation, retaliation and exposing private information are unacceptable.

Report concerns privately to a repository maintainer or the event organizers. If a maintainer is involved, contact another maintainer or an organizer. Share only necessary details. The recipient should acknowledge the report, protect confidentiality, avoid conflicts of interest and agree on follow-up with the reporter. Maintainers may pause a discussion or restrict participation to protect contributors. Never post a private incident or exposed key in a public issue.
