#!/usr/bin/env python3
"""F-Droid reproducible build and FOSS dependency compliance checker.

Pure Python 3 stdlib script verifying open-source license presence, deterministic
versioning, disabled AGP dependency metadata blocks, zero proprietary blobs, and
Fastlane en-US metadata limits.
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

PROPRIETARY_PATTERN = re.compile(
    r"com\.google\.android\.gms"
    r"|com\.google\.firebase"
    r"|com\.android\.billingclient"
    r"|com\.facebook"
    r"|appsflyer"
    r"|\badjust\b"
    r"|mixpanel",
    re.IGNORECASE,
)

RE_INCLUDE_IN_APK_FALSE = re.compile(r"includeInApk\s*=\s*false")
RE_INCLUDE_IN_BUNDLE_FALSE = re.compile(r"includeInBundle\s*=\s*false")
RE_NON_DETERMINISTIC_VCODE = re.compile(r"versionCode\s*=\s*[^\n]*System\.currentTimeMillis")


def parse_version_properties(path: Path) -> tuple[dict[str, str], list[str]]:
    errors: list[str] = []
    if not path.is_file():
        return {}, [f"Missing version.properties at {path.name}"]

    props: dict[str, str] = {}
    for line_no, raw_line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = raw_line.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            errors.append(f"version.properties:{line_no}: malformed line '{line}'")
            continue
        key, value = line.split("=", 1)
        props[key.strip()] = value.strip()

    raw_code = props.get("VERSION_CODE", "")
    try:
        code = int(raw_code)
        if code <= 0:
            errors.append(f"version.properties: VERSION_CODE must be > 0 (got {code})")
    except ValueError:
        errors.append(f"version.properties: invalid integer VERSION_CODE '{raw_code}'")

    if not props.get("VERSION_NAME", "").strip():
        errors.append("version.properties: VERSION_NAME must be non-empty")

    return props, errors


def check_fdroid_compliance(repo_root: Path) -> list[str]:
    """Return a list of F-Droid compliance failure messages (empty if compliant)."""
    failures: list[str] = []

    license_file = repo_root / "LICENSE"
    if not license_file.is_file() or not license_file.read_text(encoding="utf-8", errors="replace").strip():
        failures.append("[1/5] FAIL: Root LICENSE file is missing or empty")
    else:
        license_text = license_file.read_text(encoding="utf-8", errors="replace")
        if "GNU AFFERO GENERAL PUBLIC LICENSE" not in license_text or "Version 3" not in license_text:
            failures.append("[1/5] FAIL: Root LICENSE must be canonical FSF GNU AGPL v3 (AGPL-3.0-or-later)")

    commercial_file = repo_root / "COMMERCIAL_LICENSE.md"
    if not commercial_file.is_file() or not commercial_file.read_text(encoding="utf-8", errors="replace").strip():
        failures.append("[1/5] FAIL: Root COMMERCIAL_LICENSE.md is missing or empty")
    else:
        commercial_text = commercial_file.read_text(encoding="utf-8", errors="replace")
        if "AGPL-3.0" not in commercial_text:
            failures.append("[1/5] FAIL: COMMERCIAL_LICENSE.md must reference AGPL-3.0")

    fdroid_yml = repo_root / "fdroid" / "io.github.fossrevive.madhumangal.yml"
    if fdroid_yml.is_file():
        yml_text = fdroid_yml.read_text(encoding="utf-8", errors="replace")
        if not re.search(r"^License:\s*AGPL-3\.0-or-later\b", yml_text, re.MULTILINE):
            failures.append("[1/5] FAIL: fdroid/io.github.fossrevive.madhumangal.yml must specify 'License: AGPL-3.0-or-later'")

    app_gradle = repo_root / "app" / "build.gradle.kts"
    if not app_gradle.is_file():
        failures.append("[2/5] FAIL: app/build.gradle.kts not found")
    else:
        gradle_text = app_gradle.read_text(encoding="utf-8", errors="replace")
        if not RE_INCLUDE_IN_APK_FALSE.search(gradle_text):
            failures.append("[2/5] FAIL: app/build.gradle.kts missing 'includeInApk = false' in dependenciesInfo")
        if not RE_INCLUDE_IN_BUNDLE_FALSE.search(gradle_text):
            failures.append("[2/5] FAIL: app/build.gradle.kts missing 'includeInBundle = false' in dependenciesInfo")
        if RE_NON_DETERMINISTIC_VCODE.search(gradle_text):
            failures.append("[2/5] FAIL: app/build.gradle.kts uses System.currentTimeMillis() for versionCode")

    props, prop_errors = parse_version_properties(repo_root / "version.properties")
    for err in prop_errors:
        failures.append(f"[3/5] FAIL: {err}")

    scan_files: list[Path] = []
    toml_file = repo_root / "gradle" / "libs.versions.toml"
    if toml_file.is_file():
        scan_files.append(toml_file)
    for path in sorted(repo_root.rglob("*.gradle.kts")):
        parts = path.relative_to(repo_root).parts
        if "build" in parts or ".git" in parts:
            continue
        scan_files.append(path)

    for dep_file in scan_files:
        rel = dep_file.relative_to(repo_root).as_posix()
        text = dep_file.read_text(encoding="utf-8", errors="replace")
        for idx, line in enumerate(text.splitlines(), 1):
            match = PROPRIETARY_PATTERN.search(line)
            if match:
                failures.append(f"[4/5] FAIL: Proprietary dependency '{match.group(0)}' in {rel}:{idx}")

    en_us_dir = repo_root / "fastlane" / "metadata" / "android" / "en-US"
    meta_limits = [
        ("title.txt", 30),
        ("short_description.txt", 80),
        ("full_description.txt", 4000),
    ]
    for filename, max_chars in meta_limits:
        meta_path = en_us_dir / filename
        if not meta_path.is_file():
            failures.append(f"[5/5] FAIL: Missing fastlane/metadata/android/en-US/{filename}")
            continue
        content = meta_path.read_text(encoding="utf-8").strip()
        if not content:
            failures.append(f"[5/5] FAIL: Empty fastlane/metadata/android/en-US/{filename}")
        elif len(content) > max_chars:
            failures.append(
                f"[5/5] FAIL: fastlane/metadata/android/en-US/{filename} exceeds {max_chars} chars ({len(content)})"
            )

    version_code = props.get("VERSION_CODE", "").strip()
    if version_code.isdigit() and int(version_code) > 0:
        changelog_path = en_us_dir / "changelogs" / f"{version_code}.txt"
        if not changelog_path.is_file():
            failures.append(
                f"[5/5] FAIL: Missing or empty fastlane/metadata/android/en-US/changelogs/{version_code}.txt"
            )
        else:
            changelog_text = changelog_path.read_text(encoding="utf-8").strip()
            if not changelog_text:
                failures.append(
                    f"[5/5] FAIL: Missing or empty fastlane/metadata/android/en-US/changelogs/{version_code}.txt"
                )
            elif len(changelog_text) > 500:
                failures.append(
                    f"[5/5] FAIL: fastlane/metadata/android/en-US/changelogs/{version_code}.txt exceeds 500 chars ({len(changelog_text)})"
                )

    return failures


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Verify F-Droid compliance for Madhumangal.")
    parser.add_argument(
        "--repo-root",
        type=Path,
        default=Path(__file__).resolve().parent.parent,
        help="Repository root directory",
    )
    args = parser.parse_args(argv)
    failures = check_fdroid_compliance(args.repo_root.resolve())
    if failures:
        for item in failures:
            print(item, file=sys.stderr)
        print(f"F-DROID COMPLIANCE FAILED ({len(failures)} violation(s))", file=sys.stderr)
        return 1
    print("ALL 5/5 F-DROID COMPLIANCE CHECKS PASSED")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
