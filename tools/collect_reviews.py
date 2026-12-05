#!/usr/bin/env python3
"""Zero-token review & feedback intake grouper for Madhumangal.

Fetches open GitHub Issues via the public REST API and/or ingests offline JSON
exports and manual Reddit/Telegram text drops, deduplicates by normalized title,
ranks by +1 reactions, groups into actionable buckets, and writes
review_digest_YYYYMMDD.md. Pure Python 3 standard library only.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Iterable

GROUPS: tuple[str, ...] = (
    "Crashes & Data Bugs",
    "UX Friction",
    "Feature Asks",
    "Other",
)

_PREFIX_TAG_RE = re.compile(r"^\s*\[(?:bug|ux|feature|feedback|enhancement|crash)\]\s*:?\s*", re.IGNORECASE)
_NON_ALNUM_RE = re.compile(r"[^a-z0-9]+")

_CRASH_BUG_KEYWORDS = (
    "crash", "anr", "exception", "stacktrace", "fatal", "freeze", "hang",
    "data loss", "corrupt", "missing file", "eacces", "permission denied",
    "fail", "broken", "bug", "error", "won't start", "wont start",
)
_UX_KEYWORDS = (
    "ux", "ui", "friction", "confusing", "clutter", "slow", "hard to",
    "layout", "theme", "button", "dialog", "tab", "onboarding", "scroll",
    "font", "contrast", "dark mode", "accessibility",
)
_FEATURE_KEYWORDS = (
    "feature", "request", "proposal", "support for", "would be nice",
    "add ", "allow ", "integrate", "plugin", "export", "shortcut", "widget",
)


@dataclass
class ReviewItem:
    title: str
    body: str
    source: str
    url: str = ""
    labels: tuple[str, ...] = ()
    plus_one: int = 0
    comments: int = 0
    duplicate_count: int = 1
    duplicate_sources: list[str] = field(default_factory=list)


def normalize_title(title: str) -> str:
    stripped = _PREFIX_TAG_RE.sub("", title.strip())
    normalized = _NON_ALNUM_RE.sub(" ", stripped.lower()).strip()
    return normalized or _NON_ALNUM_RE.sub(" ", title.lower()).strip()


def classify_item(item: ReviewItem) -> str:
    lower_labels = {lbl.strip().lower() for lbl in item.labels if lbl.strip()}
    if lower_labels & {"bug", "crash", "data-loss", "data-bug", "regression"}:
        return "Crashes & Data Bugs"
    if lower_labels & {"ux", "ui", "ux-friction", "usability", "accessibility"}:
        return "UX Friction"
    if lower_labels & {"enhancement", "feature", "feature-request", "proposal"}:
        return "Feature Asks"

    haystack = f"{item.title}\n{item.body}".lower()
    if any(kw in haystack for kw in _CRASH_BUG_KEYWORDS):
        return "Crashes & Data Bugs"
    if any(kw in haystack for kw in _UX_KEYWORDS):
        return "UX Friction"
    if any(kw in haystack for kw in _FEATURE_KEYWORDS):
        return "Feature Asks"
    return "Other"


def _parse_github_issue(raw: dict) -> ReviewItem | None:
    if "pull_request" in raw:
        return None
    title = str(raw.get("title") or "").strip()
    if not title:
        return None
    body = str(raw.get("body") or "").strip()
    number = raw.get("number")
    source = f"GitHub #{number}" if number is not None else "GitHub"
    url = str(raw.get("html_url") or "").strip()

    raw_labels = raw.get("labels") or []
    labels: list[str] = []
    for lbl in raw_labels:
        if isinstance(lbl, dict) and lbl.get("name"):
            labels.append(str(lbl["name"]))
        elif isinstance(lbl, str) and lbl.strip():
            labels.append(lbl.strip())

    reactions = raw.get("reactions") or {}
    plus_one = 0
    if isinstance(reactions, dict):
        try:
            plus_one = max(0, int(reactions.get("+1") or 0))
        except (TypeError, ValueError):
            plus_one = 0

    try:
        comments = max(0, int(raw.get("comments") or 0))
    except (TypeError, ValueError):
        comments = 0

    return ReviewItem(
        title=title,
        body=body,
        source=source,
        url=url,
        labels=tuple(labels),
        plus_one=plus_one,
        comments=comments,
    )


def fetch_github_issues(
    repo: str,
    max_pages: int = 5,
    token: str | None = None,
    timeout: int = 15,
) -> list[ReviewItem]:
    items: list[ReviewItem] = []
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "madhumangal-review-collector/1.0",
    }
    if token:
        headers["Authorization"] = f"Bearer {token}"

    for page in range(1, max_pages + 1):
        url = f"https://api.github.com/repos/{repo}/issues?state=open&per_page=100&page={page}"
        req = urllib.request.Request(url, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                payload = json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as exc:
            raise RuntimeError(f"GitHub API HTTP {exc.code} for {url}") from exc
        except urllib.error.URLError as exc:
            raise RuntimeError(f"GitHub API connection error: {exc.reason}") from exc

        if not isinstance(payload, list) or not payload:
            break
        for raw in payload:
            if isinstance(raw, dict):
                parsed = _parse_github_issue(raw)
                if parsed is not None:
                    items.append(parsed)
        if len(payload) < 100:
            break
    return items


def load_offline_json(path: Path) -> list[ReviewItem]:
    files = [path] if path.is_file() else sorted(path.glob("*.json"))
    items: list[ReviewItem] = []
    for json_file in files:
        data = json.loads(json_file.read_text(encoding="utf-8"))
        entries = data if isinstance(data, list) else data.get("issues", [])
        for raw in entries:
            if isinstance(raw, dict):
                parsed = _parse_github_issue(raw)
                if parsed is not None:
                    items.append(parsed)
    return items


def _parse_manual_block(block: str, default_source: str) -> ReviewItem | None:
    lines = [line.rstrip() for line in block.strip().splitlines()]
    if not lines:
        return None

    title = ""
    source = default_source
    plus_one = 0
    labels: list[str] = []
    body_lines: list[str] = []
    in_header = True

    for line in lines:
        stripped = line.strip()
        if in_header and not stripped:
            in_header = False
            continue
        if in_header:
            lower = stripped.lower()
            if stripped.startswith("#") and not title:
                title = stripped.lstrip("#").strip()
                continue
            if lower.startswith("title:") and not title:
                title = stripped.split(":", 1)[1].strip()
                continue
            if lower.startswith("source:"):
                source = stripped.split(":", 1)[1].strip() or default_source
                continue
            if lower.startswith(("reactions:", "+1:", "votes:")):
                raw_val = stripped.split(":", 1)[1].strip()
                try:
                    plus_one = max(0, int(raw_val))
                except ValueError:
                    plus_one = 0
                continue
            if lower.startswith("labels:"):
                raw_lbls = stripped.split(":", 1)[1].strip()
                labels.extend(x.strip() for x in raw_lbls.split(",") if x.strip())
                continue
            if not title:
                title = stripped
                continue
            in_header = False
        body_lines.append(line)

    if not title:
        return None
    return ReviewItem(
        title=title,
        body="\n".join(body_lines).strip(),
        source=source,
        labels=tuple(labels),
        plus_one=plus_one,
    )


def load_manual_drops(drop_dir: Path) -> list[ReviewItem]:
    if not drop_dir.is_dir():
        raise FileNotFoundError(f"Manual drop directory not found: {drop_dir}")
    items: list[ReviewItem] = []
    for file_path in sorted(p for p in drop_dir.iterdir() if p.is_file() and p.suffix.lower() in {".txt", ".md"}):
        text = file_path.read_text(encoding="utf-8", errors="replace")
        blocks = re.split(r"(?m)^\s*---\s*$", text)
        for idx, block in enumerate(blocks, 1):
            default_src = f"Drop:{file_path.name}" if len(blocks) == 1 else f"Drop:{file_path.name}#{idx}"
            parsed = _parse_manual_block(block, default_src)
            if parsed is not None:
                items.append(parsed)
    return items


def deduplicate_and_group(items: Iterable[ReviewItem]) -> tuple[dict[str, list[ReviewItem]], int]:
    merged: dict[str, ReviewItem] = {}
    total_raw = 0

    for item in items:
        total_raw += 1
        key = normalize_title(item.title)
        if key not in merged:
            merged[key] = ReviewItem(
                title=item.title,
                body=item.body,
                source=item.source,
                url=item.url,
                labels=item.labels,
                plus_one=item.plus_one,
                comments=item.comments,
                duplicate_count=1,
                duplicate_sources=[],
            )
            continue

        existing = merged[key]
        existing.plus_one += item.plus_one
        existing.comments += item.comments
        existing.duplicate_count += 1
        existing.duplicate_sources.append(item.source)
        existing.labels = tuple(dict.fromkeys([*existing.labels, *item.labels]))
        if not existing.url and item.url:
            existing.url = item.url
        if len(item.body) > len(existing.body):
            existing.body = item.body

    grouped: dict[str, list[ReviewItem]] = {group: [] for group in GROUPS}
    for item in merged.values():
        grouped[classify_item(item)].append(item)

    for group in GROUPS:
        grouped[group].sort(key=lambda x: (-x.plus_one, -x.comments, x.title.lower()))

    duplicates_merged = total_raw - len(merged)
    return grouped, duplicates_merged


def render_digest_markdown(
    grouped: dict[str, list[ReviewItem]],
    duplicates_merged: int,
    date_str: str,
    repo: str,
) -> str:
    total_unique = sum(len(grouped[g]) for g in GROUPS)
    lines: list[str] = [
        f"# Madhumangal Review Digest ({date_str})",
        "",
        f"**Repository:** `{repo}` | **Unique Items:** `{total_unique}` | **Duplicates Merged:** `{duplicates_merged}`",
        "",
        "## Summary",
        "",
        "| Bucket | Count |",
        "|---|---|",
    ]
    for group in GROUPS:
        lines.append(f"| {group} | {len(grouped[group])} |")
    lines.append("")

    for group in GROUPS:
        lines.append(f"## {group}")
        lines.append("")
        bucket_items = grouped[group]
        if not bucket_items:
            lines.append("- _None_")
            lines.append("")
            continue
        for item in bucket_items:
            dup_note = f" | `{item.duplicate_count}x merged`" if item.duplicate_count > 1 else ""
            label_note = f" [{', '.join(item.labels)}]" if item.labels else ""
            src_note = f"[{item.source}]({item.url})" if item.url else item.source
            lines.append(f"- **(+{item.plus_one})** {item.title}{label_note} — {src_note}{dup_note}")
        lines.append("")

    return "\n".join(lines)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Collect and group Madhumangal feedback into a Markdown digest.")
    parser.add_argument("--repo", default="Saurabhkumargoel/madhumangal", help="GitHub owner/repo")
    parser.add_argument("--offline-input", type=Path, default=None, help="Offline GitHub issues JSON file or folder")
    parser.add_argument("--manual-drop-dir", type=Path, default=None, help="Folder of Reddit/Telegram .txt/.md drops")
    parser.add_argument("--out-dir", type=Path, default=Path("."), help="Output directory for review_digest_YYYYMMDD.md")
    parser.add_argument("--date", default="", help="Override YYYYMMDD date stamp")
    parser.add_argument("--max-pages", type=int, default=5, help="Max GitHub API pages to fetch")
    args = parser.parse_args(argv)

    date_str = args.date.strip() or datetime.now(timezone.utc).strftime("%Y%m%d")
    items: list[ReviewItem] = []

    if args.offline_input is not None:
        items.extend(load_offline_json(args.offline_input))
    elif args.manual_drop_dir is None:
        token = os.environ.get("GITHUB_TOKEN") or None
        items.extend(fetch_github_issues(args.repo, max_pages=args.max_pages, token=token))

    if args.manual_drop_dir is not None:
        items.extend(load_manual_drops(args.manual_drop_dir))

    grouped, duplicates_merged = deduplicate_and_group(items)
    md = render_digest_markdown(grouped, duplicates_merged, date_str=date_str, repo=args.repo)

    args.out_dir.mkdir(parents=True, exist_ok=True)
    out_file = args.out_dir / f"review_digest_{date_str}.md"
    out_file.write_text(md, encoding="utf-8")
    print(f"Wrote {out_file} ({sum(len(v) for v in grouped.values())} unique items, {duplicates_merged} merged)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
