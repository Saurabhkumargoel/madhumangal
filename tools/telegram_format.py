#!/usr/bin/env python3
"""Pure-stdlib readable HTML formatter for Telegram Ops & Bridge messages."""

from __future__ import annotations

import html
import re
from typing import Any

TELEGRAM_MAX_LEN = 3850

_ANSI_CSI_RE = re.compile(r"\x1b\[[0-9;?]*[ -/]*[@-~]")
_ANSI_OSC_RE = re.compile(r"\x1b\][^\x07\x1b]*(?:\x07|\x1b\\)")
_ANSI_ESC_RE = re.compile(r"\x1b[@-Z\\-_]")
_GH_TIMESTAMP_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z\s*")
_TAG_TOKEN_RE = re.compile(r"(</?[a-zA-Z][a-zA-Z0-9]*(?:\s[^>]*)?>|&[a-zA-Z0-9#]+;|[^<&]+|<|&)")
_OPEN_TAG_RE = re.compile(r"^<([a-zA-Z][a-zA-Z0-9]*)(?:\s[^>]*)?>$")
_CLOSE_TAG_RE = re.compile(r"^</([a-zA-Z][a-zA-Z0-9]*)\s*>$")
_VOID_TAGS = frozenset({"br", "hr", "img"})

_NOISE_PATTERNS = (
    re.compile(r"^##\[(?:group|endgroup|command|debug)\]", re.IGNORECASE),
    re.compile(r"^>\s*Task\s+:[^\s]+\s+(?:UP-TO-DATE|FROM-CACHE|NO-SOURCE|SKIPPED)\s*$"),
    re.compile(r"^Download(?:ing)?\s+https?://", re.IGNORECASE),
    re.compile(r"^[-=─━]{4,}$"),
)

_ERROR_SIGNAL_RE = re.compile(
    r"(?:"
    r"\berror\b|exception|failed|failure|fatal|traceback|assertionerror|"
    r"syntaxerror|what went wrong|execution failed for task|"
    r"^\s*e:\s+|exit code\s+[1-9]|^\s*fail\b"
    r")",
    re.IGNORECASE,
)

_STATUS_EMOJI = {
    "PASS": "✅",
    "FAIL": "❌",
    "RUNNING": "⚙️",
    "STATUS": "📊",
    "STOP": "🛑",
    "HALT": "🛑",
    "WARN": "⚠️",
}


def esc(value: Any) -> str:
    """HTML-escape dynamic text for Telegram HTML parse mode."""
    return html.escape(str(value if value is not None else ""), quote=True)


def strip_ansi(text: str) -> str:
    """Remove ANSI escape sequences (CSI, OSC, and 2-byte ESC)."""
    cleaned = _ANSI_OSC_RE.sub("", text or "")
    cleaned = _ANSI_CSI_RE.sub("", cleaned)
    cleaned = _ANSI_ESC_RE.sub("", cleaned)
    return cleaned.replace("\r", "")


def strip_runner_timestamps(text: str) -> str:
    """Remove leading GitHub Actions ISO-8601 UTC timestamps from log lines."""
    return "\n".join(_GH_TIMESTAMP_RE.sub("", line) for line in (text or "").splitlines())


def clean_log_line(line: str) -> str:
    """Strip ANSI escapes, runner timestamps, and trailing whitespace from one log line."""
    cleaned = strip_ansi(line)
    cleaned = _GH_TIMESTAMP_RE.sub("", cleaned)
    return cleaned.rstrip()


def _is_noise_line(line: str) -> bool:
    stripped = line.strip()
    if not stripped:
        return True
    return any(pat.search(stripped) for pat in _NOISE_PATTERNS)


def extract_key_error_lines(log_text: str, max_lines: int = 6) -> list[str]:
    """Extract top high-signal error lines from raw CI/worker logs without noise."""
    if not log_text or max_lines <= 0:
        return []
    cleaned_lines: list[str] = []
    seen: set[str] = set()
    for raw in log_text.splitlines():
        line = clean_log_line(raw).strip()
        if _is_noise_line(line):
            continue
        if line in seen:
            continue
        seen.add(line)
        cleaned_lines.append(line)

    if not cleaned_lines:
        return []

    signal_lines = [ln for ln in cleaned_lines if _ERROR_SIGNAL_RE.search(ln)]
    if signal_lines:
        return signal_lines[:max_lines]
    return cleaned_lines[-max_lines:]


def format_log_excerpt_html(
    log_text: str,
    max_lines: int = 20,
    max_chars: int = 2400,
    mode: str = "readable",
) -> str:
    """Clean log text for Telegram <pre> display in readable or detailed mode."""
    if not log_text:
        return ""
    lines: list[str] = []
    prev = None
    for raw in log_text.splitlines():
        line = clean_log_line(raw)
        if mode != "detailed" and _is_noise_line(line):
            continue
        if not line.strip():
            continue
        if line == prev:
            continue
        prev = line
        lines.append(line)

    if not lines:
        return ""
    tail = lines[-max_lines:]
    joined = "\n".join(tail)
    if len(joined) > max_chars:
        joined = joined[-max_chars:]
        if "\n" in joined:
            joined = joined.split("\n", 1)[1]
    return f"<pre>{esc(joined)}</pre>"


def strip_html_tags(text: str) -> str:
    """Convert Telegram HTML into readable plain text for safe fallback."""
    no_tags = re.sub(r"<[^>]+>", "", text or "")
    return html.unescape(no_tags)


def truncate_html(text: str, max_len: int = TELEGRAM_MAX_LEN) -> str:
    """Truncate Telegram HTML strictly below max_len without breaking tags or entities."""
    if len(text) <= max_len:
        return text
    if max_len <= 0:
        return ""

    suffix = "..."
    tokens = _TAG_TOKEN_RE.findall(text)
    out: list[str] = []
    stack: list[str] = []
    current_len = 0

    def _closing_len(tag_stack: list[str]) -> int:
        return sum(len(f"</{t}>") for t in tag_stack)

    for tok in tokens:
        open_m = _OPEN_TAG_RE.match(tok)
        close_m = _CLOSE_TAG_RE.match(tok)
        if open_m:
            tag_name = open_m.group(1).lower()
            needed = len(tok) + (0 if tag_name in _VOID_TAGS else len(f"</{tag_name}>")) + _closing_len(stack) + len(suffix)
            if current_len + needed > max_len:
                break
            out.append(tok)
            current_len += len(tok)
            if tag_name not in _VOID_TAGS:
                stack.append(tag_name)
        elif close_m:
            tag_name = close_m.group(1).lower()
            if stack and stack[-1] == tag_name:
                if current_len + len(tok) > max_len:
                    break
                out.append(tok)
                current_len += len(tok)
                stack.pop()
        elif tok.startswith("&") and tok.endswith(";"):
            needed = len(tok) + _closing_len(stack) + len(suffix)
            if current_len + needed > max_len:
                break
            out.append(tok)
            current_len += len(tok)
        else:
            budget = max_len - current_len - _closing_len(stack) - len(suffix)
            if budget <= 0:
                break
            if len(tok) <= budget:
                out.append(tok)
                current_len += len(tok)
            else:
                out.append(tok[:budget])
                current_len += budget
                break

    closing = "".join(f"</{t}>" for t in reversed(stack))
    result = "".join(out).rstrip() + suffix + closing
    if len(result) > max_len:
        allowed = max(0, max_len - len(suffix) - len(closing))
        body = "".join(out)[:allowed].rstrip()
        result = body + suffix + closing
    return result


def chunk_html(text: str, max_len: int = TELEGRAM_MAX_LEN) -> list[str]:
    """Split a long HTML string into tag-safe chunks under max_len."""
    if len(text) <= max_len:
        return [text]
    chunks: list[str] = []
    remaining = text
    while remaining:
        if len(remaining) <= max_len:
            chunks.append(remaining)
            break
        split_at = remaining.rfind("\n", 0, max_len - 64)
        if split_at <= 0:
            chunks.append(truncate_html(remaining, max_len=max_len))
            break
        candidate = truncate_html(remaining[:split_at], max_len=max_len)
        chunks.append(candidate)
        remaining = remaining[split_at + 1 :].lstrip("\n")
    return chunks


def format_link(url: str, label: str = "View Run") -> str:
    """Format a clickable Telegram HTML link."""
    clean_url = (url or "").strip()
    if not clean_url:
        return esc(label)
    return f'<a href="{esc(clean_url)}">{esc(label)}</a>'


def format_kv_line(label: str, value: str, *, as_code: bool = True) -> str:
    """Format a compact key-value line with a bold label."""
    val_html = f"<code>{esc(value)}</code>" if as_code else esc(value)
    return f"<b>{esc(label)}:</b> {val_html}"


def format_status_card(
    status: str,
    title: str,
    *,
    fields: list[tuple[str, str]] | None = None,
    sections: list[str] | None = None,
    error_lines: list[str] | None = None,
    next_action: str = "",
    links: list[tuple[str, str]] | None = None,
    max_len: int = TELEGRAM_MAX_LEN,
) -> str:
    """Build a scannable Telegram HTML card with clear visual hierarchy."""
    status_key = (status or "STATUS").strip().upper()
    emoji = _STATUS_EMOJI.get(status_key, "📌")
    blocks: list[str] = [f"{emoji} <b>{esc(status_key)} — {esc(title)}</b>"]

    if fields:
        kv_lines = [format_kv_line(k, v) for k, v in fields if v]
        if kv_lines:
            blocks.append("\n".join(kv_lines))

    for sec in sections or []:
        if sec and sec.strip():
            blocks.append(sec.strip())

    if error_lines:
        excerpt = "\n".join(error_lines[:6])
        blocks.append(f"<b>Key Error:</b>\n<pre>{esc(excerpt)}</pre>")

    if links:
        link_parts = [format_link(url, label) for label, url in links if url]
        if link_parts:
            blocks.append("🔗 " + " • ".join(link_parts))

    if next_action:
        blocks.append(f"<b>Next:</b> {esc(next_action)}")

    return truncate_html("\n\n".join(blocks), max_len=max_len)
