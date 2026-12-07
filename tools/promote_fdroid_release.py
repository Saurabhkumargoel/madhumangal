#!/usr/bin/env python3
"""Promote version.properties to the next clean F-Droid 0.x.y release."""

from __future__ import annotations

import argparse
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION_PROPS = ROOT / "version.properties"


def load_props(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        props[k.strip()] = v.strip()
    return props


def format_props(major: int, minor: int, patch: int, version_code: int, pre_release: str) -> str:
    version_name = f"{major}.{minor}.{patch}-{pre_release}" if pre_release else f"{major}.{minor}.{patch}"
    return (
        f"MAJOR={major}\n"
        f"MINOR={minor}\n"
        f"PATCH={patch}\n"
        f"VERSION_CODE={version_code}\n"
        f"PRE_RELEASE={pre_release}\n"
        f"VERSION_NAME={version_name}\n"
    )


def main() -> int:
    parser = argparse.ArgumentParser(description="Promote version.properties to next clean v0.x.y tag.")
    parser.add_argument("--dry-run", action="store_true", help="Print next version without writing.")
    parser.add_argument("--minor", action="store_true", help="Bump MINOR and reset PATCH to 0.")
    args = parser.parse_args()

    props = load_props(VERSION_PROPS)
    major = 0  # Locked to 0.x
    minor = int(props.get("MINOR", "1"))
    patch = int(props.get("PATCH", "0"))
    version_code = int(props.get("VERSION_CODE", "100")) + 1

    if args.minor:
        minor += 1
        patch = 0
    else:
        patch += 1

    tag = f"v{major}.{minor}.{patch}"
    new_content = format_props(major, minor, patch, version_code, "")

    if args.dry_run:
        print(f"[DRY-RUN] Next tag: {tag} (VERSION_CODE={version_code})")
    else:
        VERSION_PROPS.write_text(new_content, encoding="utf-8")
        print(tag)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
