#!/usr/bin/env python3
"""Cross-platform static quality gates for Madhumangal v2.0.

Enforces the exact 7 gates from .agents/skills/android-verify/SKILL.md and
.github/workflows/android_ci.yml identically on Windows and Linux, ensuring
blank lines are always counted toward the 400-line Kotlin ceiling.
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

MAX_KOTLIN_LINES = 400

RE_RUN_BLOCKING = re.compile(r"\brunBlocking\b")
RE_FALLBACK_MIGRATION = re.compile(r"fallbackToDestructiveMigration")
RE_RETIRED_GEMINI = re.compile(r"gemini-1\.5-flash")
RE_LEGACY_BRAND = re.compile(r"GoodEcho|com\.echo")
RE_HARDCODED_MADHU = re.compile(r"(^|[^a-zA-Z])madhu([^a-zA-Z]|$)|मधु", re.IGNORECASE)
RE_DEPRECATED_QUADRATIC_TO = re.compile(r"\bquadraticTo\s*\(")


def count_lines_exact(path: Path) -> int:
    """Count total physical lines (including blank lines), matching `wc -l` / editors."""
    raw = path.read_bytes()
    if not raw:
        return 0
    return len(raw.splitlines())


def iter_src_kt_files(repo_root: Path) -> list[Path]:
    results: list[Path] = []
    for path in sorted(repo_root.rglob("*.kt")):
        parts = path.relative_to(repo_root).parts
        if "build" in parts or ".git" in parts:
            continue
        if "src" in parts:
            results.append(path)
    return results


def iter_build_and_manifest_files(repo_root: Path) -> list[Path]:
    results: list[Path] = []
    for path in sorted(repo_root.rglob("*")):
        if not path.is_file():
            continue
        parts = path.relative_to(repo_root).parts
        if "build" in parts or ".git" in parts:
            continue
        if path.name.endswith(".gradle.kts") or (path.suffix == ".kt" and "src" in parts) or (
            path.name == "AndroidManifest.xml" and "src" in parts
        ):
            results.append(path)
    return results


def _find_matches(paths: list[Path], repo_root: Path, predicate) -> list[str]:
    hits: list[str] = []
    for path in paths:
        rel = path.relative_to(repo_root).as_posix()
        text = path.read_text(encoding="utf-8", errors="replace")
        for idx, line in enumerate(text.splitlines(), 1):
            if predicate(line):
                hits.append(f"{rel}:{idx}: {line.strip()}")
    return hits


def run_static_gates(repo_root: Path) -> list[str]:
    """Run all 7 static quality gates and return a list of failure descriptions."""
    failures: list[str] = []
    all_kt = iter_src_kt_files(repo_root)
    main_kt = [p for p in all_kt if "main" in p.relative_to(repo_root).parts]

    for kt_file in all_kt:
        line_count = count_lines_exact(kt_file)
        if line_count > MAX_KOTLIN_LINES:
            rel = kt_file.relative_to(repo_root).as_posix()
            failures.append(f"[1/9] FAIL (>{MAX_KOTLIN_LINES} lines): {rel} ({line_count} lines)")

    for hit in _find_matches(main_kt, repo_root, lambda l: bool(RE_RUN_BLOCKING.search(l))):
        failures.append(f"[2/9] FAIL (runBlocking in src/main): {hit}")

    for hit in _find_matches(all_kt, repo_root, lambda l: bool(RE_FALLBACK_MIGRATION.search(l))):
        failures.append(f"[3/9] FAIL (fallbackToDestructiveMigration): {hit}")

    for hit in _find_matches(all_kt, repo_root, lambda l: bool(RE_RETIRED_GEMINI.search(l))):
        failures.append(f"[4/9] FAIL (gemini-1.5-flash): {hit}")

    for hit in _find_matches(all_kt, repo_root, lambda l: "?key=" in l):
        failures.append(f"[5/9] FAIL (?key= query param): {hit}")

    build_and_src = iter_build_and_manifest_files(repo_root)
    for hit in _find_matches(build_and_src, repo_root, lambda l: bool(RE_LEGACY_BRAND.search(l))):
        failures.append(f"[6/9] FAIL (legacy GoodEcho/com.echo): {hit}")

    interrupter_main = repo_root / "plugins" / "voice-interrupter" / "src" / "main"
    if interrupter_main.is_dir():
        interrupter_kt = [p for p in sorted(interrupter_main.rglob("*.kt")) if "build" not in p.parts]
        for hit in _find_matches(interrupter_kt, repo_root, lambda l: bool(RE_HARDCODED_MADHU.search(l))):
            failures.append(f"[7/9] FAIL (hardcoded wake literal): {hit}")

    for hit in _find_matches(all_kt, repo_root, lambda l: bool(RE_DEPRECATED_QUADRATIC_TO.search(l))):
        failures.append(f"[8/9] FAIL (deprecated Compose Path.quadraticTo): {hit}")

    settings_dir = repo_root / "app" / "src" / "main" / "java" / "com" / "madhumangal" / "ui" / "settings"
    settings_tab_file = settings_dir / "SettingsTab.kt"
    if settings_dir.is_dir() and settings_tab_file.is_file():
        settings_tab_text = settings_tab_file.read_text(encoding="utf-8", errors="replace")
        for hub_file in sorted(settings_dir.glob("*HubScreen.kt")):
            if hub_file.stem not in settings_tab_text:
                rel = hub_file.relative_to(repo_root).as_posix()
                failures.append(f"[9/9] FAIL (orphaned Settings hub screen): {rel} is not wired in SettingsTab.kt")

    return failures


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Run Madhumangal static quality gates.")
    parser.add_argument(
        "--repo-root",
        type=Path,
        default=Path(__file__).resolve().parent.parent,
        help="Repository root directory",
    )
    args = parser.parse_args(argv)
    failures = run_static_gates(args.repo_root.resolve())
    if failures:
        for item in failures:
            print(item, file=sys.stderr)
        print(f"STATIC GATES FAILED ({len(failures)} violation(s))", file=sys.stderr)
        return 1
    print("ALL 9/9 STATIC GATES PASSED")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
