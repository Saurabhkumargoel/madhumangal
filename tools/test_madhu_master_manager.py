#!/usr/bin/env python3
"""Unit tests for host-level MadhuMasterManager dispatch and BADJSON reporting."""

from __future__ import annotations

import importlib.util
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

MANAGER_PATH = Path(r"C:\Users\saura\.madhu_master\madhu_master_manager.py")


def _load_manager():
    spec = importlib.util.spec_from_file_location("madhu_master_manager", str(MANAGER_PATH))
    assert spec is not None and spec.loader is not None
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@unittest.skipUnless(MANAGER_PATH.is_file(), "madhu_master_manager.py not present on host")
class MadhuMasterManagerTest(unittest.TestCase):
    def test_argv_and_python_code_dispatch(self) -> None:
        mgr = _load_manager()
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            inbox = root / "inbox"
            processed = root / "processed"
            master_home = root / "master_home"
            work_cwd = root / "subcwd"
            work_cwd.mkdir(parents=True, exist_ok=True)

            op_file = root / "sample.op.json"
            op_file.write_text(
                json.dumps(
                    {
                        "op_id": "op-test-dispatch",
                        "cwd": str(root),
                        "commands": [
                            {
                                "argv": [sys.executable, "-c", "import os; print(os.getcwd()); print(os.environ['PYTHONUTF8'])"],
                                "cwd": str(work_cwd),
                            },
                            {
                                "python_code": "import os\nprint('PYCODE_OK', os.environ.get('MADHU_MASTER_PID'))\n",
                            },
                        ],
                    }
                ),
                encoding="utf-8",
            )

            with (
                mock.patch.object(mgr, "INBOX_DIR", inbox),
                mock.patch.object(mgr, "PROCESSED_DIR", processed),
                mock.patch.object(mgr, "MASTER_HOME", master_home),
                mock.patch.object(mgr, "is_colibri_online", return_value=False),
                mock.patch.object(mgr, "send_telegram_short", return_value=True),
            ):
                mgr.handle_op_spec(op_file, "session_test.md")

            reports = list(inbox.glob("master_report_*_op-test-dispatch.md"))
            self.assertEqual(len(reports), 1)
            report_text = reports[0].read_text(encoding="utf-8")
            self.assertIn("`PASS`", report_text)
            self.assertIn(str(work_cwd), report_text)
            self.assertIn("PYCODE_OK", report_text)
            self.assertFalse(op_file.exists())
            self.assertEqual(list(master_home.glob("op_py_*.py")), [])

    def test_badjson_writes_inbox_report_before_quarantine(self) -> None:
        mgr = _load_manager()
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            inbox = root / "inbox"
            master_home = root / "master_home"
            bad_op = root / "broken_payload.op.json"
            bad_op.write_text('{\n  "op_id": "x",\n  "commands": [\n', encoding="utf-8")

            with (
                mock.patch.object(mgr, "INBOX_DIR", inbox),
                mock.patch.object(mgr, "MASTER_HOME", master_home),
            ):
                mgr.handle_op_spec(bad_op, "session_test.md")

            reports = list(inbox.glob("master_report_*_BADJSON_broken_payload.op.md"))
            self.assertEqual(len(reports), 1)
            text = reports[0].read_text(encoding="utf-8")
            self.assertIn("Line", text)
            self.assertIn("Column", text)
            self.assertIn("Expecting value", text)
            self.assertFalse(bad_op.exists())
            quarantined = list((master_home / "quarantine").glob("malformed_*_broken_payload.op.json"))
            self.assertEqual(len(quarantined), 1)

    def test_ram_guard_blocks_argv_gradle_when_colibri_online(self) -> None:
        mgr = _load_manager()
        self.assertTrue(mgr._is_blocked_command({"argv": ["./gradlew", "assembleDebug"]}))
        self.assertFalse(mgr._is_blocked_command({"argv": [sys.executable, "-V"]}))


if __name__ == "__main__":
    unittest.main()
