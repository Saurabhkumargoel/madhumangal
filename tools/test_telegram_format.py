#!/usr/bin/env python3
"""Unit tests for tools/telegram_format.py and wired ops formatters."""

from __future__ import annotations

import io
import json
import sys
import tempfile
import unittest
import urllib.error
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
try:
    import ag_drive_bridge as bridge  # noqa: E402
except ImportError:
    bridge = None  # type: ignore[assignment]
import ci_watch_and_notify as ci_watch  # noqa: E402
import telegram_format as fmt  # noqa: E402


class TelegramFormatTests(unittest.TestCase):
    def test_html_escaping_on_dynamic_strings(self) -> None:
        card = fmt.format_status_card(
            "FAIL",
            "Build <dev> & Test",
            fields=[("Repo", "org/repo<1>"), ("Commit", "abc&123")],
            error_lines=["Error: <Tag> & 'quote'"],
            links=[("View Run", "https://example.com/run?a=1&b=2")],
            next_action='Check <logs> & "retry"',
        )
        self.assertIn("Build &lt;dev&gt; &amp; Test", card)
        self.assertIn("<code>org/repo&lt;1&gt;</code>", card)
        self.assertIn("<code>abc&amp;123</code>", card)
        self.assertIn("<pre>Error: &lt;Tag&gt; &amp; &#x27;quote&#x27;</pre>", card)
        self.assertIn('<a href="https://example.com/run?a=1&amp;b=2">View Run</a>', card)
        self.assertIn("Check &lt;logs&gt; &amp; &quot;retry&quot;", card)

    def test_ansi_and_runner_timestamp_stripping(self) -> None:
        raw = (
            "2026-12-11T10:22:33.1234567Z \x1b[31mERROR:\x1b[0m compileDebugKotlin failed\r\n"
            "2026-12-11T10:22:34.000Z \x1b]0;title\x07plain line"
        )
        cleaned = [fmt.clean_log_line(line) for line in raw.splitlines()]
        self.assertEqual(cleaned[0], "ERROR: compileDebugKotlin failed")
        self.assertEqual(cleaned[1], "plain line")

    def test_extract_key_error_lines_filters_noise_and_limits(self) -> None:
        raw_log = "\n".join(
            [
                "2026-12-11T01:00:00.1Z ##[group]Run Gradle",
                "2026-12-11T01:00:01.1Z Downloading https://repo.maven.apache.org/foo.jar",
                "2026-12-11T01:00:02.1Z > Task :core:plugin-api:compileKotlin UP-TO-DATE",
                "2026-12-11T01:00:03.1Z \x1b[31me: file:///Foo.kt:12:5 Unresolved reference: bar\x1b[0m",
                "2026-12-11T01:00:03.2Z \x1b[31me: file:///Foo.kt:12:5 Unresolved reference: bar\x1b[0m",
                "2026-12-11T01:00:04.1Z FAILURE: Build failed with an exception.",
                "2026-12-11T01:00:05.1Z * What went wrong:",
                "2026-12-11T01:00:06.1Z Execution failed for task ':app:compileDebugKotlin'.",
                "2026-12-11T01:00:07.1Z > Process 'command' finished with non-zero exit value 1",
                "2026-12-11T01:00:08.1Z ##[endgroup]",
            ]
        )
        lines = fmt.extract_key_error_lines(raw_log, max_lines=4)
        self.assertEqual(len(lines), 4)
        self.assertTrue(any("Unresolved reference: bar" in ln for ln in lines))
        self.assertTrue(any("FAILURE: Build failed" in ln for ln in lines))
        self.assertFalse(any("##[group]" in ln or "UP-TO-DATE" in ln or "Downloading" in ln for ln in lines))

    def test_truncate_html_preserves_tag_safety_and_length(self) -> None:
        long_body = "<b>Header</b>\n\n<pre>" + ("x &amp; y\n" * 600) + "</pre>"
        truncated = fmt.truncate_html(long_body, max_len=350)
        self.assertLessEqual(len(truncated), 350)
        self.assertTrue(truncated.endswith("</pre>"))
        self.assertNotIn("&amp", truncated.replace("&amp;", ""))
        self.assertEqual(truncated.count("<pre>"), truncated.count("</pre>"))

    def test_chunk_html_splits_under_limit(self) -> None:
        text = "\n".join(f"<code>line-{i}</code>" for i in range(120))
        chunks = fmt.chunk_html(text, max_len=400)
        self.assertGreater(len(chunks), 1)
        for chunk in chunks:
            self.assertLessEqual(len(chunk), 400)
            self.assertEqual(chunk.count("<code>"), chunk.count("</code>"))

    def test_ci_watch_html_pass_and_fail_formatting(self) -> None:
        run = {
            "id": 99,
            "conclusion": "success",
            "head_branch": "main",
            "name": "Android CI",
            "html_url": "https://github.com/org/repo/actions/runs/99",
        }
        release = {
            "assets": [
                {
                    "name": "madhumangal-dev-arm64-v8a.apk",
                    "browser_download_url": "https://github.com/org/repo/releases/download/dev-latest/madhumangal-dev-arm64-v8a.apk",
                }
            ]
        }
        ok_msg = ci_watch.format_success_message("org/repo", "1234567890", run, release)
        self.assertTrue(ok_msg.startswith("✅ <b>PASS — CI SUCCESS</b>"))
        self.assertIn("<b>Repo:</b> <code>org/repo</code>", ok_msg)
        self.assertIn("<b>Branch:</b> <code>main</code>", ok_msg)
        self.assertIn('<a href="https://github.com/org/repo/actions/runs/99">View Run</a>', ok_msg)
        self.assertIn("madhumangal-dev-arm64-v8a.apk</a>", ok_msg)

        fail_run = {**run, "conclusion": "failure"}
        jobs = [{"name": "build", "conclusion": "failure", "steps": [{"name": "Gradle", "conclusion": "failure"}]}]
        fail_msg = ci_watch.format_failure_message(
            "org/repo",
            "1234567890",
            fail_run,
            jobs,
            "2026-12-11T10:00:00Z \x1b[31mERROR: compile failed\x1b[0m\n",
        )
        self.assertTrue(fail_msg.startswith("❌ <b>FAIL — CI FAILURE</b>"))
        self.assertIn("<b>Key Error:</b>", fail_msg)
        self.assertIn("<pre>ERROR: compile failed</pre>", fail_msg)
        self.assertIn("<b>Next:</b>", fail_msg)

    def test_send_telegram_message_falls_back_to_plain_text_on_400(self) -> None:
        calls: list[dict] = []

        def fake_request_json(url: str, method: str = "GET", payload: dict | None = None, timeout: int = 20) -> dict:
            calls.append(payload or {})
            if len(calls) == 1:
                raise urllib.error.HTTPError(url, 400, "Bad Request", {}, io.BytesIO(b'{"ok":false}'))
            return {"ok": True}

        with patch.object(ci_watch, "request_json", side_effect=fake_request_json):
            res = ci_watch.send_telegram_message("tok", "123", "<b>FAIL</b> &amp; <code>err</code>")

        self.assertTrue(res["ok"])
        self.assertEqual(len(calls), 2)
        self.assertEqual(calls[0]["parse_mode"], "HTML")
        self.assertNotIn("parse_mode", calls[1])
        self.assertEqual(calls[1]["text"], "FAIL & err")

    @unittest.skipIf(bridge is None, "ag_drive_bridge.py is local-only")
    def test_bridge_status_batch_and_tail_log_modes(self) -> None:
        if not hasattr(bridge, "format_status_card"):
            self.skipTest("ag_drive_bridge.py was hot-swapped externally by running daemon")
        with tempfile.TemporaryDirectory() as tmp:
            repo = Path(tmp)
            bridge_dir = repo / "bridge"
            (bridge_dir / "outbox").mkdir(parents=True)
            state = bridge.BridgeState(
                repo=repo,
                bridge_dir=bridge_dir,
                notify_mode="summary",
                heartbeat_min=30,
                effort_mode="adaptive",
                max_workers=1,
            )
            state.last_tail.extend(
                [
                    "2026-12-11T10:00:00Z ##[group]Build",
                    "2026-12-11T10:00:01Z \x1b[32mStep 1 ok\x1b[0m",
                    "2026-12-11T10:00:02Z > Task :app:compile UP-TO-DATE",
                ]
            )

            with patch.object(bridge, "run_git", return_value="main"):
                status_html = bridge.format_status_html(state)
            self.assertTrue(status_html.startswith("📊 <b>STATUS — Bridge"))
            self.assertIn("<b>Stage:</b>", status_html)
            self.assertIn("<b>Branch:</b> <code>main</code>", status_html)

            state.set_log_mode("READABLE")
            readable_tail = bridge.handle_command(state, {}, "/tail", as_html=True)
            self.assertIn("READABLE", readable_tail)
            self.assertIn("Step 1 ok", readable_tail)
            self.assertNotIn("##[group]", readable_tail)
            self.assertNotIn("\x1b[32m", readable_tail)

            state.set_log_mode("DETAILED")
            detailed_tail = bridge.handle_command(state, {}, "/tail", as_html=True)
            self.assertIn("DETAILED", detailed_tail)
            self.assertIn("##[group]Build", detailed_tail)

            batch = bridge.format_batch_html(
                "✅",
                "Task Done",
                [{"task_id": "t1", "code": 0, "mins": 2, "branch": "main", "last_commit": "abc1234 feat: ok", "apk": "app.apk"}],
                footer="📂 <code>inbox/report.md</code>",
            )
            self.assertTrue(batch.startswith("✅ <b>PASS — Task Done</b>"))
            self.assertIn("<code>t1</code>", batch)


if __name__ == "__main__":
    unittest.main()
