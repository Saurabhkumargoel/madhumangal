from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
import agy_runner as mod  # noqa: E402


class AgyRunnerTests(unittest.TestCase):
    def test_build_agy_command_matches_canonical_flags(self) -> None:
        cmd = mod.build_agy_command("fix ci", agy_bin="agy.cmd")
        self.assertEqual(
            cmd,
            [
                "agy.cmd",
                "-p",
                "fix ci",
                "--effort",
                "low",
                "--output-format",
                "text",
                "--dangerously-skip-permissions",
            ],
        )

    def test_run_agy_dry_run_skips_subprocess(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            with patch.object(mod.subprocess, "run") as mock_run:
                res = mod.run_agy(Path(tmp), "hello", dry_run=True)
            self.assertEqual(res.returncode, 0)
            mock_run.assert_not_called()

    def test_run_agy_respects_lock(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = Path(tmp)
            shared = tmp_path / ".shared"
            shared.mkdir(parents=True)
            (shared / "agy.lock").write_text("1234\n", encoding="utf-8")

            with patch.object(mod.subprocess, "run") as mock_run:
                res = mod.run_agy(tmp_path, "hello", respect_lock=True)
            self.assertEqual(res.returncode, 2)
            self.assertEqual(res.stderr, "agy_locked")
            mock_run.assert_not_called()


if __name__ == "__main__":
    unittest.main()
