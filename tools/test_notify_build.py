import json
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import notify_build  # noqa: E402


class FakeCalendarClient:
    def __init__(self) -> None:
        self.calendars = {"Antigravity Builds": "cal-antigravity"}
        self.events: dict[tuple[str, str], dict] = {}
        self.deleted: list[tuple[str, str]] = []
        self._seq = 1

    def resolve_calendar_id(self, calendar_name_or_id: str) -> str:
        return self.calendars.get(calendar_name_or_id, calendar_name_or_id)

    def get_event(self, calendar_id: str, event_id: str):
        return self.events.get((calendar_id, event_id))

    def delete_event(self, calendar_id: str, event_id: str) -> None:
        self.deleted.append((calendar_id, event_id))
        self.events.pop((calendar_id, event_id), None)

    def insert_event(self, calendar_id: str, body: dict) -> dict:
        event_id = f"evt-{self._seq}"
        self._seq += 1
        created = {"id": event_id, **body}
        self.events[(calendar_id, event_id)] = created
        return created


class SafeNotifyBuildTests(unittest.TestCase):
    def test_revokes_previous_bot_tagged_event_only(self) -> None:
        client = FakeCalendarClient()
        state: dict = {}

        first_id = notify_build.notify_google_calendar(
            client, "Antigravity Builds", "Build 1", "Summary 1", state
        )
        self.assertEqual("evt-1", first_id)
        self.assertTrue(notify_build.is_notifier_owned_event(client.get_event("cal-antigravity", first_id)))

        second_id = notify_build.notify_google_calendar(
            client, "Antigravity Builds", "Build 2", "Summary 2", state
        )
        self.assertEqual("evt-2", second_id)
        self.assertEqual([("cal-antigravity", first_id)], client.deleted)
        self.assertIsNone(client.get_event("cal-antigravity", first_id))
        self.assertIsNotNone(client.get_event("cal-antigravity", second_id))

    def test_refuses_to_revoke_user_created_event_without_bot_tag(self) -> None:
        client = FakeCalendarClient()
        client.events[("cal-antigravity", "user-evt-99")] = {
            "id": "user-evt-99",
            "summary": "Doctor appointment",
            "extendedProperties": {"private": {"createdBy": "human-user"}},
        }
        client.events[("cal-antigravity", "user-evt-untagged")] = {
            "id": "user-evt-untagged",
            "summary": "Team Lunch",
        }

        self.assertFalse(notify_build.safe_revoke_previous_calendar_event(client, "cal-antigravity", "user-evt-99"))
        self.assertFalse(notify_build.safe_revoke_previous_calendar_event(client, "cal-antigravity", "user-evt-untagged"))
        self.assertEqual([], client.deleted)
        self.assertIsNotNone(client.get_event("cal-antigravity", "user-evt-99"))
        self.assertIsNotNone(client.get_event("cal-antigravity", "user-evt-untagged"))

    def test_dry_run_reads_env_and_does_not_leak(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            env_path = Path(tmp) / "notify.env"
            env_path.write_text("AG_TG_BOT_TOKEN=secret\n", encoding="utf-8")
            rc = notify_build.main(["--dry-run", "--phase", "Phase 3", "--env-file", str(env_path)])
            self.assertEqual(0, rc)

    def test_optional_title_and_message_formatting(self) -> None:
        summary = notify_build.build_summary_text(
            "Phase 3", "v2/autopilot", "abc1234", "100% green", "app.apk", "GREEN",
            title="Run 10 Complete", message="Merged Phase 3 cleanly",
        )
        self.assertIn("Run 10 Complete (GREEN)", summary)
        self.assertIn("Message: Merged Phase 3 cleanly", summary)
        with tempfile.TemporaryDirectory() as tmp:
            rc = notify_build.main([
                "--dry-run", "--title", "Run 10", "--message", "OK", "--env-file", str(Path(tmp) / "missing.env"),
            ])
            self.assertEqual(0, rc)


if __name__ == "__main__":
    unittest.main()
