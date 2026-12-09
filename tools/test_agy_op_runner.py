from __future__ import annotations

import contextlib
import io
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

    def test_require_green_head_blocks_when_head_not_green(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            prompt_file = root / "op.txt"
            prompt_file.write_text("Execute op cleanly", encoding="utf-8")
            stderr = io.StringIO()

            with (
                patch.object(mod, "get_head_sha", return_value="deadbeef12345678"),
                patch.object(mod, "get_github_token", return_value=""),
                patch.object(
                    mod,
                    "github_get_json",
                    return_value={"workflow_runs": [{"id": 99, "status": "completed", "conclusion": "failure"}]},
                ),
                patch.object(mod.subprocess, "run") as mock_subproc,
                contextlib.redirect_stderr(stderr),
            ):
                rc = mod.main(
                    [
                        "--prompt-file",
                        str(prompt_file),
                        "--require-green-head",
                        "--repo-root",
                        str(root),
                    ]
                )

            self.assertEqual(rc, 1)
            mock_subproc.assert_not_called()
            self.assertIn("--require-green-head", stderr.getvalue())

    def test_require_green_head_allows_green_head_and_logs_discovered_rules(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "AGENTS.md").write_text("# agents", encoding="utf-8")
            rules_dir = root / ".agents" / "rules"
            rules_dir.mkdir(parents=True)
            (rules_dir / "01_rule.md").write_text("# rule", encoding="utf-8")
            prompt_file = root / "op.txt"
            prompt_file.write_text("Execute op cleanly", encoding="utf-8")
            stdout = io.StringIO()

            class _OkProc:
                returncode = 0
                stdout = "ok\n"
                stderr = ""

            with (
                patch.object(mod, "get_head_sha", return_value="abcdef1234567890"),
                patch.object(mod, "get_github_token", return_value=""),
                patch.object(
                    mod,
                    "github_get_json",
                    return_value={"workflow_runs": [{"id": 100, "status": "completed", "conclusion": "success"}]},
                ),
                patch.object(mod.subprocess, "run", return_value=_OkProc()) as mock_subproc,
                contextlib.redirect_stdout(stdout),
            ):
                rc = mod.main(
                    [
                        "--prompt-file",
                        str(prompt_file),
                        "--require-green-head",
                        "--repo-root",
                        str(root),
                    ]
                )

            self.assertEqual(rc, 0)
            mock_subproc.assert_called_once()
            out = stdout.getvalue()
            self.assertIn("discovered rules", out)
            self.assertIn("AGENTS.md", out)
            self.assertIn("01_rule.md", out)

    def test_require_green_head_with_sha_standalone_returns_zero_when_green(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            stdout = io.StringIO()
            with (
                patch.object(mod, "get_github_token", return_value=""),
                patch.object(
                    mod,
                    "github_get_json",
                    return_value={"workflow_runs": [{"id": 101, "status": "completed", "conclusion": "success"}]},
                ) as mock_get,
                patch.object(mod.subprocess, "run") as mock_subproc,
                contextlib.redirect_stdout(stdout),
            ):
                rc = mod.main(
                    [
                        "--require-green-head",
                        "--sha",
                        "ae49f32000000000",
                        "--repo-root",
                        str(root),
                    ]
                )

            self.assertEqual(rc, 0)
            mock_subproc.assert_not_called()
            self.assertIn("ae49f32", mock_get.call_args[0][0])
            self.assertIn("CI is green", stdout.getvalue())

    def test_require_green_head_with_sha_standalone_returns_one_when_failed(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            stderr = io.StringIO()
            with (
                patch.object(mod, "get_github_token", return_value=""),
                patch.object(
                    mod,
                    "github_get_json",
                    return_value={"workflow_runs": [{"id": 102, "status": "completed", "conclusion": "failure"}]},
                ),
                patch.object(mod.subprocess, "run") as mock_subproc,
                contextlib.redirect_stderr(stderr),
            ):
                rc = mod.main(
                    [
                        "--require-green-head",
                        "--sha",
                        "badc0de000000000",
                        "--repo-root",
                        str(root),
                    ]
                )

            self.assertEqual(rc, 1)
            mock_subproc.assert_not_called()
            self.assertIn("--require-green-head", stderr.getvalue())


if __name__ == "__main__":
    unittest.main()
