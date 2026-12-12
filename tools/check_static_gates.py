#!/usr/bin/env python3
"""Cross-platform static quality gates for Madhumangal v2.0.

Enforces the exact 7 gates from .agents/skills/android-verify/SKILL.md and
.github/workflows/android_ci.yml identically on Windows and Linux, ensuring
blank lines are always counted toward the 400-line Kotlin ceiling.
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

MAX_KOTLIN_LINES = 400

RE_RUN_BLOCKING = re.compile(r"\brunBlocking\b")
RE_FALLBACK_MIGRATION = re.compile(r"fallbackToDestructiveMigration")
RE_RETIRED_GEMINI = re.compile(r"gemini-1\.5-flash")
RE_LEGACY_BRAND = re.compile(r"GoodEcho|com\.echo")
RE_HARDCODED_MADHU = re.compile(r"(^|[^a-zA-Z])madhu([^a-zA-Z]|$)|मधु", re.IGNORECASE)
RE_DEPRECATED_QUADRATIC_TO = re.compile(r"\bquadraticTo\s*\(")
RE_HARDCODED_AUTHORITY = re.compile(
    r'"(?:com\.madhumangal|io\.github\.fossrevive\.madhumangal)\.(?:fileprovider|shizuku\.shizuku)"'
)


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

    failures.extend(_check_voice_interaction_gate(repo_root))
    failures.extend(_check_authorities_gate(repo_root, main_kt))
    failures.extend(_check_secret_leak_gate(repo_root))
    failures.extend(_check_beta_track_gate(repo_root))

    return failures


def _check_voice_interaction_gate(repo_root: Path) -> list[str]:
    android_ns = "{http://schemas.android.com/apk/res/android}"
    manifest_path = repo_root / "app" / "src" / "main" / "AndroidManifest.xml"
    voice_xml_path = repo_root / "app" / "src" / "main" / "res" / "xml" / "voice_interaction_service.xml"
    if not manifest_path.is_file() and not voice_xml_path.is_file():
        return []

    failures: list[str] = []
    if voice_xml_path.is_file():
        try:
            root = ET.fromstring(voice_xml_path.read_text(encoding="utf-8"))
        except ET.ParseError as exc:
            failures.append(f"[10/10] FAIL (invalid voice_interaction_service.xml): {exc}")
            root = None
        if root is not None:
            for attr in ("sessionService", "recognitionService"):
                val = root.attrib.get(f"{android_ns}{attr}", "")
                if not val.startswith("com.madhumangal."):
                    failures.append(
                        f"[10/10] FAIL (voice_interaction_service.xml missing full FQN android:{attr}): '{val}'"
                    )
            if root.attrib.get(f"{android_ns}supportsAssist") != "true":
                failures.append("[10/10] FAIL (voice_interaction_service.xml must set android:supportsAssist='true')")

    if manifest_path.is_file():
        try:
            manifest = ET.fromstring(manifest_path.read_text(encoding="utf-8"))
        except ET.ParseError as exc:
            failures.append(f"[10/10] FAIL (invalid AndroidManifest.xml): {exc}")
            return failures

        services = manifest.findall("./application/service")
        has_voice_interaction = False
        has_recognition = False
        has_session_perm = False
        for svc in services:
            name = svc.attrib.get(f"{android_ns}name", "")
            perm = svc.attrib.get(f"{android_ns}permission", "")
            exported = svc.attrib.get(f"{android_ns}exported", "")
            actions = {
                a.attrib.get(f"{android_ns}name", "")
                for a in svc.findall("./intent-filter/action")
            }
            metas = {
                m.attrib.get(f"{android_ns}name", ""): m.attrib.get(f"{android_ns}resource", "")
                for m in svc.findall("./meta-data")
            }
            if (
                name.startswith("com.madhumangal.")
                and perm == "android.permission.BIND_VOICE_INTERACTION"
                and exported == "true"
                and "android.service.voice.VoiceInteractionService" in actions
                and metas.get("android.voice_interaction") == "@xml/voice_interaction_service"
            ):
                has_voice_interaction = True
            if (
                name.startswith("com.madhumangal.")
                and exported == "true"
                and "android.speech.RecognitionService" in actions
            ):
                has_recognition = True
            if (
                name.startswith("com.madhumangal.")
                and "VoiceInteractionSessionService" in name
                and perm == "android.permission.BIND_VOICE_INTERACTION"
            ):
                has_session_perm = True

        if not has_voice_interaction:
            failures.append(
                "[10/10] FAIL (AndroidManifest.xml missing full-FQN VoiceInteractionService with BIND_VOICE_INTERACTION)"
            )
        if not has_recognition:
            failures.append(
                "[10/10] FAIL (AndroidManifest.xml missing full-FQN exported RecognitionService)"
            )
        if not has_session_perm:
            failures.append(
                "[10/10] FAIL (AndroidManifest.xml missing full-FQN VoiceInteractionSessionService with BIND_VOICE_INTERACTION)"
            )

    return failures


def _check_authorities_gate(repo_root: Path, main_kt: list[Path]) -> list[str]:
    """Verify all AndroidManifest.xml and Kotlin authorities use ${applicationId} / BuildConfig.APPLICATION_ID."""
    android_ns = "{http://schemas.android.com/apk/res/android}"
    failures: list[str] = []

    for manifest_path in sorted(repo_root.rglob("AndroidManifest.xml")):
        parts = manifest_path.relative_to(repo_root).parts
        if "build" in parts or ".git" in parts or "src" not in parts:
            continue
        rel = manifest_path.relative_to(repo_root).as_posix()
        try:
            root = ET.fromstring(manifest_path.read_text(encoding="utf-8"))
        except ET.ParseError as exc:
            failures.append(f"[11/11] FAIL (invalid {rel}): {exc}")
            continue
        for provider in root.findall(".//provider"):
            auth = provider.attrib.get(f"{android_ns}authorities", "")
            if auth and "${applicationId}" not in auth:
                failures.append(
                    f"[11/11] FAIL ({rel} provider android:authorities must use ${{applicationId}}): '{auth}'"
                )

    for hit in _find_matches(main_kt, repo_root, lambda l: bool(RE_HARDCODED_AUTHORITY.search(l))):
        failures.append(f"[11/11] FAIL (hardcoded authority in src/main; use BuildConfig.APPLICATION_ID): {hit}")

    for kt_path in main_kt:
        rel = kt_path.relative_to(repo_root).as_posix()
        text = kt_path.read_text(encoding="utf-8", errors="replace")
        for idx, line in enumerate(text.splitlines(), 1):
            if ".fileprovider" in line and "BuildConfig.APPLICATION_ID" not in line and "authority" not in line:
                failures.append(
                    f"[11/11] FAIL (Kotlin .fileprovider authority must use BuildConfig.APPLICATION_ID): {rel}:{idx}: {line.strip()}"
                )

    return failures


def _iter_tracked_or_repo_files(repo_root: Path) -> list[Path]:
    if (repo_root / ".git").exists():
        try:
            proc = subprocess.run(
                ["git", "ls-files", "-z"],
                cwd=str(repo_root),
                capture_output=True,
                timeout=15,
                check=True,
            )
            files: list[Path] = []
            for raw in proc.stdout.split(b"\x00"):
                if not raw:
                    continue
                p = repo_root / raw.decode("utf-8", errors="replace")
                if p.is_file():
                    files.append(p)
            return files
        except (OSError, subprocess.SubprocessError):
            pass
    return [
        p
        for p in sorted(repo_root.rglob("*"))
        if p.is_file() and ".git" not in p.relative_to(repo_root).parts and "build" not in p.relative_to(repo_root).parts
    ]


def _check_secret_leak_gate(repo_root: Path) -> list[str]:
    failures: list[str] = []
    banned_exts = {".jks", ".keystore", ".p12"}
    pk_marker = "BEGIN " + "PRIVATE KEY"
    beta_ks_marker = "BETA_KEYSTORE_" + "BASE64="

    for path in _iter_tracked_or_repo_files(repo_root):
        rel = path.relative_to(repo_root).as_posix()
        if path.suffix.lower() in banned_exts:
            failures.append(f"[12/13] FAIL (tracked keystore/cert file forbidden): {rel}")
            continue
        if rel in ("tools/check_static_gates.py", "tools/test_static_gates.py"):
            continue
        try:
            raw = path.read_bytes()
        except OSError:
            continue
        if b"\x00" in raw[:4096]:
            continue
        text = raw.decode("utf-8", errors="replace")
        for idx, line in enumerate(text.splitlines(), 1):
            if pk_marker in line or beta_ks_marker in line:
                failures.append(f"[12/13] FAIL (secret/keystore literal in tracked file): {rel}:{idx}")
    return failures


def _check_beta_track_gate(repo_root: Path) -> list[str]:
    failures: list[str] = []
    app_gradle = repo_root / "app" / "build.gradle.kts"
    if app_gradle.is_file():
        gradle_text = app_gradle.read_text(encoding="utf-8", errors="replace")
        beta_block = re.search(
            r'create\("beta"\)\s*\{\s*dimension\s*=\s*"channel"(.*?)\n\s{8}\}',
            gradle_text,
            flags=re.DOTALL,
        )
        if not beta_block or not re.search(r'applicationIdSuffix\s*=\s*"\.beta"', beta_block.group(1)):
            failures.append('[13/13] FAIL (app/build.gradle.kts beta flavor must use fixed applicationIdSuffix = ".beta")')
        if not re.search(r'applicationId\s*=\s*"io\.github\.fossrevive\.madhumangal"', gradle_text):
            failures.append('[13/13] FAIL (app/build.gradle.kts defaultConfig.applicationId must be "io.github.fossrevive.madhumangal")')
        if not re.search(r'namespace\s*=\s*"com\.madhumangal"', gradle_text):
            failures.append('[13/13] FAIL (app/build.gradle.kts namespace must remain "com.madhumangal")')

    shizuku_gradle = repo_root / "shizuku-addon" / "build.gradle.kts"
    if shizuku_gradle.is_file():
        shizuku_text = shizuku_gradle.read_text(encoding="utf-8", errors="replace")
        if not re.search(r'applicationId\s*=\s*"io\.github\.fossrevive\.madhumangal\.shizuku"', shizuku_text):
            failures.append('[13/13] FAIL (shizuku-addon/build.gradle.kts applicationId must be "io.github.fossrevive.madhumangal.shizuku")')

    manifest_path = repo_root / "app" / "src" / "main" / "AndroidManifest.xml"
    if manifest_path.is_file():
        try:
            manifest = ET.fromstring(manifest_path.read_text(encoding="utf-8"))
            android_ns = "{http://schemas.android.com/apk/res/android}"
            metas = [
                m.attrib.get(f"{android_ns}name", "")
                for m in manifest.findall("./application/meta-data")
            ]
            if "com.madhumangal.BUILD_CREATED_AT" not in metas:
                failures.append("[13/13] FAIL (AndroidManifest.xml missing com.madhumangal.BUILD_CREATED_AT meta-data)")
        except ET.ParseError:
            pass

    fdroid_wf = repo_root / ".github" / "workflows" / "fdroid_repo.yml"
    if fdroid_wf.is_file():
        fdroid_text = fdroid_wf.read_text(encoding="utf-8", errors="replace")
        if "!contains(github.event.release.tag_name, '-beta')" not in fdroid_text and '!contains(github.event.release.tag_name, "-beta")' not in fdroid_text:
            failures.append("[13/13] FAIL (fdroid_repo.yml must exclude -beta tags)")

    release_wf = repo_root / ".github" / "workflows" / "release_apk.yml"
    if release_wf.is_file():
        release_text = release_wf.read_text(encoding="utf-8", errors="replace")
        if "!v0.*-beta*" not in release_text or ("!contains(github.ref_name, '-beta')" not in release_text and '!contains(github.ref_name, "-beta")' not in release_text):
            failures.append("[13/13] FAIL (release_apk.yml must exclude -beta tags)")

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
    print("ALL 13/13 STATIC GATES PASSED")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
