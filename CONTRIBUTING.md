# Contributing to Madhumangal

Thank you for helping improve **Madhumangal**!

## License & Dual-Licensing Grant

Madhumangal is dual-licensed under **GNU Affero General Public License v3.0 or later (`AGPL-3.0-or-later`)** and an optional **Commercial License** (see [`COMMERCIAL_LICENSE.md`](COMMERCIAL_LICENSE.md)).

By submitting a pull request, patch, issue snippet, or other contribution to this repository, you agree that:

1. Your contribution is licensed under **`AGPL-3.0-or-later`**; and
2. You grant the maintainer (**Saurabh Kumar Goel**) a non-exclusive, perpetual, irrevocable, worldwide, royalty-free right to distribute and sublicense your contribution under both `AGPL-3.0-or-later` and the project's **Commercial License**.

## Quality & Verification Checklist

Before opening a pull request, please verify:
- Every Kotlin file stays `<= 400` physical lines (`python3 tools/check_static_gates.py`).
- All F-Droid FOSS and reproducibility checks pass (`python3 tools/check_fdroid_compliance.py`).
- Unit tests pass (`./gradlew testCoreDebugUnitTest :core:kernel:test --no-daemon`).
- Zero proprietary SDKs, trackers, analytics, or hardcoded credentials are introduced.
