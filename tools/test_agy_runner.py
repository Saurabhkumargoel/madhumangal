from __future__ import annotations

import sys
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
import agy_runner as mod


def test_build_agy_command_matches_canonical_flags() -> None:
    cmd = mod.build_agy_command("fix ci", agy_bin="agy.cmd")
    assert cmd == [
        "agy.cmd",
        "-p",
        "fix ci",
        "--effort",
        "low",
        "--output-format",
        "text",
        "--dangerously-skip-permissions",
    ]


def test_run_agy_dry_run_skips_subprocess(tmp_path: Path) -> None:
    with patch.object(mod.subprocess, "run") as mock_run:
        res = mod.run_agy(tmp_path, "hello", dry_run=True)
    assert res.returncode == 0
    mock_run.assert_not_called()


def test_run_agy_respects_lock(tmp_path: Path) -> None:
    shared = tmp_path / ".shared"
    shared.mkdir(parents=True)
    (shared / "agy.lock").write_text("1234\n", encoding="utf-8")

    with patch.object(mod.subprocess, "run") as mock_run:
        res = mod.run_agy(tmp_path, "hello", respect_lock=True)
    assert res.returncode == 2
    assert res.stderr == "agy_locked"
    mock_run.assert_not_called()
