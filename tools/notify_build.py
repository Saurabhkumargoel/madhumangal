#!/usr/bin/env python3
"""
Standalone desktop completion notifier for Madhumangal builds.
Reads optional channel credentials strictly from `.shared/notify.env`.
Strictly excluded from Android APK builds.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import os
import smtplib
import urllib.error
import urllib.parse
import urllib.request
from email.message import EmailMessage
from pathlib import Path
from typing import Any, Protocol

BOT_CREATOR_TAG = "antigravity-notifier"
REPO_TAG = "madhumangal"
DEFAULT_CALENDAR_NAME = "Antigravity Builds"


class CalendarClientProtocol(Protocol):
    def resolve_calendar_id(self, calendar_name_or_id: str) -> str: ...
    def get_event(self, calendar_id: str, event_id: str) -> dict[str, Any] | None: ...
    def delete_event(self, calendar_id: str, event_id: str) -> None: ...
    def insert_event(self, calendar_id: str, body: dict[str, Any]) -> dict[str, Any]: ...


def parse_env_file(env_path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    if not env_path.exists():
        return values
    for raw_line in env_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, val = line.split("=", 1)
        cleaned = val.strip().strip('"').strip("'")
        if cleaned:
            values[key.strip()] = cleaned
    return values


def load_config(env_path: Path) -> dict[str, str]:
    merged = parse_env_file(env_path)
    for k, v in os.environ.items():
        if k.startswith("AG_") and v:
            merged[k] = v
    return merged


def load_state(state_path: Path) -> dict[str, Any]:
    if not state_path.exists():
        return {}
    try:
        return json.loads(state_path.read_text(encoding="utf-8"))
    except Exception:
        return {}


def save_state(state_path: Path, state: dict[str, Any]) -> None:
    state_path.parent.mkdir(parents=True, exist_ok=True)
    state_path.write_text(json.dumps(state, indent=2), encoding="utf-8")


def build_summary_text(
    phase: str,
    branch: str,
    commit: str,
    tests: str,
    apk: str,
    status: str,
    title: str | None = None,
    message: str | None = None,
) -> str:
    header = f"{title} ({status})" if title else f"[Madhumangal Build] {status}"
    lines = [
        header,
        f"Phase: {phase}",
        f"Branch: {branch}",
        f"Commit: {commit}",
        f"Tests: {tests}",
        f"APK: {apk}",
    ]
    if message:
        lines.append(f"Message: {message}")
    return "\n".join(lines)


def send_telegram_notification(
    token: str,
    chat_id: str,
    text: str,
    previous_message_id: int | None = None,
    replace_previous: bool = True,
) -> int | None:
    if replace_previous and previous_message_id:
        delete_url = f"https://api.telegram.org/bot{token}/deleteMessage"
        payload = urllib.parse.urlencode({"chat_id": chat_id, "message_id": str(previous_message_id)}).encode("utf-8")
        req = urllib.request.Request(delete_url, data=payload, method="POST")
        try:
            with urllib.request.urlopen(req, timeout=10):
                pass
        except Exception:
            pass

    send_url = f"https://api.telegram.org/bot{token}/sendMessage"
    data = urllib.parse.urlencode({"chat_id": chat_id, "text": text}).encode("utf-8")
    req = urllib.request.Request(send_url, data=data, method="POST")
    with urllib.request.urlopen(req, timeout=15) as resp:
        parsed = json.loads(resp.read().decode("utf-8"))
        return parsed.get("result", {}).get("message_id")


def is_notifier_owned_event(event: dict[str, Any] | None) -> bool:
    if not isinstance(event, dict):
        return False
    ext = event.get("extendedProperties") or {}
    priv = ext.get("private") or {}
    return priv.get("createdBy") == BOT_CREATOR_TAG and priv.get("repo") in (None, REPO_TAG)


def safe_revoke_previous_calendar_event(
    client: CalendarClientProtocol,
    calendar_id: str,
    event_id: str | None,
) -> bool:
    """
    Fetches event_id first and deletes it ONLY if extendedProperties.private.createdBy
    strictly equals 'antigravity-notifier'. Never touches user-created calendar events.
    """
    if not event_id:
        return False
    event = client.get_event(calendar_id, event_id)
    if not is_notifier_owned_event(event):
        print(
            f"[GCAL] Refused to revoke event '{event_id}': missing "
            f"extendedProperties.private.createdBy == '{BOT_CREATOR_TAG}'."
        )
        return False
    client.delete_event(calendar_id, event_id)
    return True


def build_calendar_event_body(summary: str, description: str, now_utc: dt.datetime | None = None) -> dict[str, Any]:
    start = (now_utc or dt.datetime.now(dt.timezone.utc)) + dt.timedelta(minutes=1)
    end = start + dt.timedelta(minutes=5)
    return {
        "summary": summary,
        "description": description,
        "start": {"dateTime": start.isoformat()},
        "end": {"dateTime": end.isoformat()},
        "reminders": {"useDefault": False, "overrides": [{"method": "popup", "minutes": 0}]},
        "extendedProperties": {
            "private": {
                "createdBy": BOT_CREATOR_TAG,
                "repo": REPO_TAG,
            }
        },
    }


def notify_google_calendar(
    client: CalendarClientProtocol,
    calendar_name_or_id: str,
    summary: str,
    description: str,
    state: dict[str, Any],
) -> str:
    target_cal_id = client.resolve_calendar_id(calendar_name_or_id or DEFAULT_CALENDAR_NAME)
    prev_event_id = state.get("last_gcal_event_id")
    prev_cal_id = state.get("last_gcal_calendar_id") or target_cal_id
    if prev_event_id:
        safe_revoke_previous_calendar_event(client, prev_cal_id, prev_event_id)

    body = build_calendar_event_body(summary=summary, description=description)
    created = client.insert_event(target_cal_id, body)
    new_id = str(created.get("id", ""))
    state["last_gcal_event_id"] = new_id
    state["last_gcal_calendar_id"] = target_cal_id
    return new_id


class GoogleApiCalendarClient:
    """Google Calendar API adapter loaded lazily only when AG_GCAL_CREDENTIALS_JSON is configured."""

    def __init__(self, credentials_json_path: str) -> None:
        from google.oauth2 import service_account  # type: ignore
        from googleapiclient.discovery import build  # type: ignore

        creds = service_account.Credentials.from_service_account_file(
            credentials_json_path,
            scopes=["https://www.googleapis.com/auth/calendar"],
        )
        self._service = build("calendar", "v3", credentials=creds, cache_discovery=False)

    def resolve_calendar_id(self, calendar_name_or_id: str) -> str:
        items = self._service.calendarList().list().execute().get("items", [])
        for cal in items:
            if cal.get("id") == calendar_name_or_id or cal.get("summary") == calendar_name_or_id:
                return str(cal["id"])
        created = self._service.calendars().insert(body={"summary": calendar_name_or_id}).execute()
        return str(created["id"])

    def get_event(self, calendar_id: str, event_id: str) -> dict[str, Any] | None:
        try:
            return self._service.events().get(calendarId=calendar_id, eventId=event_id).execute()
        except Exception:
            return None

    def delete_event(self, calendar_id: str, event_id: str) -> None:
        self._service.events().delete(calendarId=calendar_id, eventId=event_id).execute()

    def insert_event(self, calendar_id: str, body: dict[str, Any]) -> dict[str, Any]:
        return self._service.events().insert(calendarId=calendar_id, body=body).execute()


def send_smtp_email(
    host: str,
    port: int,
    user: str,
    password: str,
    recipient: str,
    subject: str,
    body: str,
) -> None:
    msg = EmailMessage()
    msg["Subject"] = subject
    msg["From"] = user
    msg["To"] = recipient
    msg.set_content(body)
    with smtplib.SMTP(host, port, timeout=15) as smtp:
        smtp.starttls()
        smtp.login(user, password)
        smtp.send_message(msg)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Send Madhumangal build completion alerts.")
    parser.add_argument("--phase", default="Phase 3")
    parser.add_argument("--branch", default="unknown")
    parser.add_argument("--commit", default="HEAD")
    parser.add_argument("--tests", default="all passed")
    parser.add_argument("--apk", default="unknown")
    parser.add_argument("--status", default="GREEN")
    parser.add_argument("--title", default=None)
    parser.add_argument("--message", default=None)
    parser.add_argument("--env-file", default=".shared/notify.env")
    parser.add_argument("--state-file", default=".shared/last_notify_state.json")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)

    cfg = load_config(Path(args.env_file))
    state_path = Path(args.state_file)
    state = load_state(state_path)
    summary_text = build_summary_text(
        args.phase, args.branch, args.commit, args.tests, args.apk, args.status,
        title=args.title, message=args.message,
    )

    if args.dry_run:
        print(summary_text)
        return 0

    sent_channels: list[str] = []
    tg_token = cfg.get("AG_TG_BOT_TOKEN")
    tg_chat = cfg.get("AG_TG_CHAT_ID")
    if tg_token and tg_chat:
        replace_prev = cfg.get("AG_TG_REPLACE_PREVIOUS", "true").lower() == "true"
        msg_id = send_telegram_notification(
            token=tg_token,
            chat_id=tg_chat,
            text=summary_text,
            previous_message_id=state.get("last_message_id"),
            replace_previous=replace_prev,
        )
        if msg_id is not None:
            state["last_message_id"] = msg_id
        sent_channels.append("telegram")

    gcal_creds = cfg.get("AG_GCAL_CREDENTIALS_JSON")
    if gcal_creds:
        client = GoogleApiCalendarClient(gcal_creds)
        notify_google_calendar(
            client=client,
            calendar_name_or_id=cfg.get("AG_GCAL_CALENDAR_ID", DEFAULT_CALENDAR_NAME),
            summary=args.title or f"Madhumangal {args.phase}: {args.status}",
            description=summary_text,
            state=state,
        )
        sent_channels.append("gcal")

    smtp_host = cfg.get("AG_SMTP_HOST")
    smtp_user = cfg.get("AG_SMTP_USER")
    smtp_pass = cfg.get("AG_SMTP_PASS")
    smtp_to = cfg.get("AG_SMTP_TO")
    if smtp_host and smtp_user and smtp_pass and smtp_to:
        send_smtp_email(
            host=smtp_host,
            port=int(cfg.get("AG_SMTP_PORT", "587")),
            user=smtp_user,
            password=smtp_pass,
            recipient=smtp_to,
            subject=f"{args.title} ({args.status})" if args.title else f"Madhumangal {args.phase} ({args.status})",
            body=summary_text,
        )
        sent_channels.append("smtp")

    if sent_channels:
        save_state(state_path, state)
        print(f"Notifications dispatched via: {', '.join(sent_channels)}")
    else:
        print("No opt-in notification channels configured in .shared/notify.env; skipped cleanly.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
