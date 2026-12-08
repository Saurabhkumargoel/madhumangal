from __future__ import annotations

import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
import agy_op_runner as mod  # noqa: E402


class AgyOpRunnerTests(unittest.TestCase):
    def test_build_utf8_env_forces_utf8_vars(self) -> None:
        env = mod.build_utf8_env({"PATH": "x"})
        self.assertEqual(env["PYTHONUTF8"], "1")
        self.assertEqual(env["PYTHONIOENCODING"], "utf-8")
        self.assertEqual(env["PATH"], "x")

    def test_acquire_master_ops_lock_creates_and_cleans_up_lock(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            lock_path = root / ".shared" / "master_ops.lock"
            with mod.acquire_master_ops_lock(root, timeout_sec=1) as acquired:
                self.assertEqual(acquired, lock_path)
                self.assertTrue(lock_path.exists())
                with self.assertRaises(TimeoutError):
                    with mod.acquire_master_ops_lock(root, timeout_sec=0):
                        pass
            self.assertFalse(lock_path.exists())

    def test_run_op_retries_on_fail_and_watches_ci(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            prompt_file = root / "op.txt"
            prompt_file.write_text("Execute op cleanly", encoding="utf-8")

            class _FailProc:
                returncode = 1
                stdout = ""
                stderr = "transient error"

            class _OkProc:
                returncode = 0
                stdout = "done"
                stderr = ""

            run_calls: list[dict[str, object]] = []

            def fake_run(cmd, **kwargs):
                run_calls.append({"cmd": cmd, "env": kwargs["env"]})
                return _FailProc() if len(run_calls) == 1 else _OkProc()

            with (
                patch.object(mod.subprocess, "run", side_effect=fake_run),
                patch.object(mod, "get_head_sha", return_value="abcdef1234567890"),
                patch.object(mod, "watch_and_notify", return_value=0) as mock_watch,
            ):
                rc = mod.main(
                    [
                        "--prompt-file",
                        str(prompt_file),
                        "--effort",
                        "medium",
                        "--retry-on-fail",
                        "--watch-ci",
                        "--repo-root",
                        str(root),
                    ]
                )

            self.assertEqual(rc, 0)
            self.assertEqual(len(run_calls), 2)
            self.assertEqual(run_calls[0]["env"]["PYTHONUTF8"], "1")
            self.assertEqual(run_calls[0]["env"]["PYTHONIOENCODING"], "utf-8")
            self.assertIn("medium", run_calls[0]["cmd"])
            mock_watch.assert_called_once()
            self.assertFalse((root / ".shared" / "master_ops.lock").exists())


if __name__ == "__main__":
    unittest.main()
