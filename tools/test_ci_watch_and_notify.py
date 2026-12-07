from __future__ import annotations

import json
import sys
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
import ci_watch_and_notify as mod


def test_get_tg_creds_prefers_env_dict_then_os_environ(monkeypatch) -> None:
    monkeypatch.setenv("AG_TG_BOT_TOKEN", "os-token")
    monkeypatch.setenv("AG_TG_CHAT_ID", "os-chat")
    assert mod.get_tg_creds({"AG_TG_BOT_TOKEN": "file-token", "AG_TG_CHAT_ID": "file-chat"}) == (
        "file-token",
        "file-chat",
    )
    assert mod.get_tg_creds({}) == ("os-token", "os-chat")


def test_watch_and_notify_success_sends_dev_latest_apks(tmp_path: Path, monkeypatch) -> None:
    shared = tmp_path / ".shared"
    shared.mkdir()
    (shared / "notify.env").write_text(
        "AG_TG_BOT_TOKEN=12345:secret_tg_token\nAG_TG_CHAT_ID=99999\n",
        encoding="utf-8",
    )
    monkeypatch.setenv("GITHUB_TOKEN", "ghp_secret1234567890")

    sent_messages: list[tuple[str, str, str]] = []

    def fake_get_json(url: str, token: str = "") -> dict:
        if "/actions/runs?" in url:
            return {
                "workflow_runs": [
                    {
                        "id": 101,
                        "status": "completed",
                        "conclusion": "success",
                        "html_url": "https://github.com/Saurabhkumargoel/madhumangal/actions/runs/101",
                    }
                ]
            }
        if "/releases/tags/dev-latest" in url:
            return {
                "assets": [
                    {
                        "name": "madhumangal-dev-arm64-v8a.apk",
                        "browser_download_url": "https://github.com/Saurabhkumargoel/madhumangal/releases/download/dev-latest/madhumangal-dev-arm64-v8a.apk",
                    },
                    {
                        "name": "madhumangal-dev-universal.apk",
                        "browser_download_url": "https://github.com/Saurabhkumargoel/madhumangal/releases/download/dev-latest/madhumangal-dev-universal.apk",
                    },
                ]
            }
        raise AssertionError(f"Unexpected URL: {url}")

    def fake_send_tg(token: str, chat_id: str, text: str) -> dict:
        sent_messages.append((token, chat_id, text))
        return {"ok": True}

    with patch.object(mod, "github_get_json", side_effect=fake_get_json), patch.object(
        mod, "send_telegram_message", side_effect=fake_send_tg
    ):
        rc = mod.watch_and_notify(
            repo="Saurabhkumargoel/madhumangal",
            sha="abcdef1234567890",
            poll_sec=1,
            timeout_sec=10,
            once=False,
            dry_run=False,
            repo_root=tmp_path,
        )

    assert rc == 0
    assert len(sent_messages) == 1
    token, chat_id, text = sent_messages[0]
    assert token == "12345:secret_tg_token"
    assert chat_id == "99999"
    assert "abcdef1" in text
    assert "SUCCESS" in text
    assert "madhumangal-dev-arm64-v8a.apk" in text
    assert "madhumangal-dev-universal.apk" in text


def test_watch_and_notify_failure_redacts_tokens(tmp_path: Path, monkeypatch) -> None:
    shared = tmp_path / ".shared"
    shared.mkdir()
    (shared / "notify.env").write_text(
        "TELEGRAM_BOT_TOKEN=11111:tg_secret_tok\nTELEGRAM_CHAT_ID=22222\n",
        encoding="utf-8",
    )
    monkeypatch.setenv("GITHUB_TOKEN", "ghp_supersecret987654321")

    sent_messages: list[str] = []

    def fake_get_json(url: str, token: str = "") -> dict:
        if "/actions/runs?" in url:
            return {
                "workflow_runs": [
                    {
                        "id": 202,
                        "status": "completed",
                        "conclusion": "failure",
                        "html_url": "https://github.com/Saurabhkumargoel/madhumangal/actions/runs/202",
                    }
                ]
            }
        if "/actions/runs/202/jobs" in url:
            return {
                "jobs": [
                    {
                        "id": 303,
                        "name": "build-apk",
                        "conclusion": "failure",
                        "steps": [{"name": "Run Gradle", "conclusion": "failure"}],
                    }
                ]
            }
        raise AssertionError(f"Unexpected URL: {url}")

    def fake_get_text(url: str, token: str = "") -> str:
        assert url.endswith("/actions/jobs/303/logs")
        return "Error: auth failed with ghp_supersecret987654321\nTask :app:assembleDebug FAILED\n"

    def fake_send_tg(token: str, chat_id: str, text: str) -> dict:
        sent_messages.append(text)
        return {"ok": True}

    with patch.object(mod, "github_get_json", side_effect=fake_get_json), patch.object(
        mod, "github_get_text", side_effect=fake_get_text
    ), patch.object(mod, "send_telegram_message", side_effect=fake_send_tg):
        rc = mod.watch_and_notify(
            repo="Saurabhkumargoel/madhumangal",
            sha="deadbeef1234",
            poll_sec=1,
            timeout_sec=10,
            once=False,
            dry_run=False,
            repo_root=tmp_path,
        )

    assert rc == 0
    assert len(sent_messages) == 1
    msg = sent_messages[0]
    assert "FAILURE" in msg
    assert "build-apk: Run Gradle" in msg
    assert "ghp_supersecret987654321" not in msg
    assert "[REDACTED]" in msg


def test_once_in_progress_exits_without_sending(tmp_path: Path, capsys) -> None:
    def fake_get_json(url: str, token: str = "") -> dict:
        return {"workflow_runs": [{"id": 404, "status": "in_progress", "conclusion": None}]}

    with patch.object(mod, "github_get_json", side_effect=fake_get_json), patch.object(
        mod, "send_telegram_message"
    ) as mock_tg:
        rc = mod.watch_and_notify(
            repo="Saurabhkumargoel/madhumangal",
            sha="1234567890",
            poll_sec=1,
            timeout_sec=10,
            once=True,
            dry_run=True,
            repo_root=tmp_path,
        )

    assert rc == 0
    mock_tg.assert_not_called()
    assert "in_progress" in capsys.readouterr().out


def test_main_resolves_head_sha_when_passed_head() -> None:
    with patch.object(mod, "get_head_sha", return_value="deadbeef12345678") as mock_head, patch.object(
        mod, "watch_and_notify", return_value=0
    ) as mock_watch:
        rc = mod.main(["--sha", "HEAD", "--once"])

    assert rc == 0
    mock_head.assert_called_once()
    assert mock_watch.call_args.kwargs["sha"] == "deadbeef12345678"


def test_watch_and_notify_short_sha_prefix_matches_completed_run(tmp_path: Path, monkeypatch) -> None:
    shared = tmp_path / ".shared"
    shared.mkdir()
    (shared / "notify.env").write_text(
        "AG_TG_BOT_TOKEN=12345:secret_tg_token\nAG_TG_CHAT_ID=99999\n",
        encoding="utf-8",
    )
    monkeypatch.setenv("GITHUB_TOKEN", "ghp_secret1234567890")

    sent_messages: list[tuple[str, str, str]] = []

    def fake_get_json(url: str, token: str = "") -> dict:
        if "/actions/runs?per_page=30" in url:
            return {
                "workflow_runs": [
                    {
                        "id": 500,
                        "head_sha": "0000000000000000000000000000000000000000",
                        "status": "completed",
                        "conclusion": "failure",
                        "html_url": "https://github.com/Saurabhkumargoel/madhumangal/actions/runs/500",
                    },
                    {
                        "id": 501,
                        "head_sha": "167ea3a13d8670b4e1e0ba322090e1ac24029d04",
                        "status": "completed",
                        "conclusion": "success",
                        "html_url": "https://github.com/Saurabhkumargoel/madhumangal/actions/runs/501",
                    },
                ]
            }
        if "/releases/tags/dev-latest" in url:
            return {"assets": []}
        raise AssertionError(f"Unexpected URL: {url}")

    def fake_send_tg(token: str, chat_id: str, text: str) -> dict:
        sent_messages.append((token, chat_id, text))
        return {"ok": True}

    with patch.object(mod, "github_get_json", side_effect=fake_get_json), patch.object(
        mod, "send_telegram_message", side_effect=fake_send_tg
    ):
        rc = mod.watch_and_notify(
            repo="Saurabhkumargoel/madhumangal",
            sha="167ea3a",
            poll_sec=1,
            timeout_sec=10,
            once=False,
            dry_run=False,
            repo_root=tmp_path,
        )

    assert rc == 0
    assert len(sent_messages) == 1
    assert "167ea3a" in sent_messages[0][2]
    assert "SUCCESS" in sent_messages[0][2]
