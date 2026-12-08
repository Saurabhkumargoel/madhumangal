#!/usr/bin/env python3
"""Canonical agy CLI command builder and runner."""

from __future__ import annotations

import subprocess
from pathlib import Path

CANONICAL_AGY_EFFORT = "low"
CANONICAL_AGY_OUTPUT_FORMAT = "text"


def build_agy_command(
    prompt: str,
    *,
    agy_bin: str = "agy",
    effort: str = CANONICAL_AGY_EFFORT,
    output_format: str = CANONICAL_AGY_OUTPUT_FORMAT,
    dangerously_skip_permissions: bool = True,
) -> list[str]:
    """Build canonical agy CLI argv matching ag_drive_bridge.py."""
    cmd = [
        agy_bin,
        "-p",
        prompt,
        "--effort",
        effort,
        "--output-format",
        output_format,
    ]
    if dangerously_skip_permissions:
        cmd.append("--dangerously-skip-permissions")
    return cmd


def is_agy_locked(repo_root: Path) -> bool:
    """Return True if agy.lock or master_ops.lock is present in .shared."""
    shared = repo_root / ".shared"
    return (shared / "agy.lock").exists() or (shared / "master_ops.lock").exists()


def run_agy(
    repo_dir: Path,
    prompt: str,
    *,
    agy_bin: str = "agy",
    effort: str = CANONICAL_AGY_EFFORT,
    timeout: int = 900,
    dry_run: bool = False,
    respect_lock: bool = False,
) -> subprocess.CompletedProcess[str]:
    """Execute agy with canonical flags, optional dry-run, and optional lock guard."""
    cmd = build_agy_command(prompt, agy_bin=agy_bin, effort=effort)
    if respect_lock and is_agy_locked(repo_dir):
        return subprocess.CompletedProcess(cmd, returncode=2, stdout="", stderr="agy_locked")
    if dry_run:
        return subprocess.CompletedProcess(cmd, returncode=0, stdout="", stderr="")
    return subprocess.run(
        cmd,
        cwd=str(repo_dir),
        capture_output=True,
        text=True,
        timeout=timeout,
        check=False,
    )
