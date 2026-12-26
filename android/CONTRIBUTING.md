# Working together on WheatVision

[简体中文](CONTRIBUTING.zh-CN.md)

Start with the [working agreements](../AGENTS.md), [field workflow](docs/field-guide.md) and [build checks](README.md). English is the shared language for issues, review notes and code. Summarize decisions from calls in the issue so collaborators in other time zones can follow them.

## First contribution

1. Open a GitHub issue with the [Android template](../.github/ISSUE_TEMPLATE/android.md). Describe one field task, one observable outcome and one failure to avoid. Agree on an owner and a second person to verify the result.
2. Start a short branch from the Android integration branch. From the Git root run

   ```sh
   git fetch origin
   git switch -c feat/processing-preview origin/android/wheatfield
   git config core.hooksPath .githooks
   ```

3. Agree on the interface before working in parallel. For a size preview, the UI contributor can use ImageSettings.fit while the test contributor checks portrait, landscape and small-image cases. Neither needs to change the gateway.
4. Commit a focused change with its tests and documentation. Run the [Android checks](README.md) and `git diff --check`. Use `git push -u origin HEAD` when ready to share. Contributors without write access can push to a fork.
5. Open a PR targeting **android/wheatfield**. Use the [review template](../.github/PULL_REQUEST_TEMPLATE.md), link the issue and include synthetic evidence. Keep unapproved field photos and keys off GitHub. Avoid exposing device paths in screenshots.
6. Ask a teammate to reproduce the acceptance case. Resolve feedback and check the Android workflow. The maintainer merges reviewed work, then follows the [release checklist](docs/releases.md). A green build covers automated checks. A person still verifies the workflow on a phone.

## Suggested review responsibilities

These roles can rotate. One person can cover several areas on a small team.

| Change area | Contributor's responsibility | Review evidence |
| --- | --- | --- |
| Field workflow and UI | Define the task with a field researcher and implement clear controls | English and Chinese, narrow screens, cancellation, offline behavior |
| Image preparation | Maintain ImageSettings, ImageProcessor and ImageGeometry | Expected dimensions, JPEG quality, example coordinates and memory limits |
| Data and privacy | Maintain Store, OriginalLink, PhotoIntake and Export | Populated upgrade, missing source, rollback, record integrity and sanitized export |
| Gateway contract | Coordinate request and response changes with the API team | Synthetic fixtures, expected units, empty results and backward compatibility |
| Integration | Review cross-module changes and version the tested build | Passing CI, device evidence, changelog and recovery plan |

Use one person to integrate schema or version changes in a release. When work crosses areas, agree on example inputs and outputs first. Split unrelated UI, storage and model changes into separate PRs. Record accepted trade-offs in [architecture](docs/architecture.md).

## Example acceptance case

A field user imports a 2016 × 1344 JPEG in Fast mode with automatic uploads off. The pending copy is 1008 × 672. Rebuilding in High resolution at 3072 restores 2016 × 1344. A SAM point at (100, 200) moves to (200, 400). The photo ID, session and queue state stay the same. Replacing the source before a batch rebuild must leave all existing copies untouched. Use synthetic data for this check.
