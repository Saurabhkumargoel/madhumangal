#!/usr/bin/env python3
"""Reusable CLI runner for master_ops that executes agy safely under .shared/master_ops.lock."""

from __future__ import annotations

import argparse
import contextlib
import os
import subprocess
import sys
import time
import urllib.parse
from pathlib import Path
from typing import Iterator

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

from agy_runner import CANONICAL_AGY_EFFORT, build_agy_command  # noqa: E402
from ci_watch_and_notify import (  # noqa: E402
    DEFAULT_REPO,
    get_github_token,
    get_head_sha,
    github_get_json,
    load_env_file,
    watch_and_notify,
)


def discover_workspace_rules(repo_root: Path) -> list[Path]:
    """Discover workspace agrules, .agent/.agents rules, and AGENTS.md files."""
    found: list[Path] = []
    agents_md = repo_root / "AGENTS.md"
    if agents_md.is_file():
        found.append(agents_md)
    for candidate in (
        repo_root / ".agrules",
        repo_root / "agrules",
        repo_root / ".agent" / "rules",
        repo_root / ".agents" / "rules",
    ):
        if candidate.is_file():
            found.append(candidate)
        elif candidate.is_dir():
            for child in sorted(candidate.rglob("*")):
                if child.is_file():
                    found.append(child)
    return found


def check_head_ci_green(repo: str, sha: str, repo_root: Path) -> tuple[bool, str]:
    """Verify the latest GitHub Actions run on HEAD completed with conclusion == 'success'."""
    env = load_env_file(repo_root / ".shared" / "notify.env")
    gh_token = get_github_token(env)
    runs_url = (
        f"https://api.github.com/repos/{repo}/actions/runs"
        f"?head_sha={urllib.parse.quote(sha)}&per_page=10"
    )
    data = github_get_json(runs_url, gh_token)
    runs = data.get("workflow_runs") or []
    if not runs:
        return False, f"No CI workflow runs found for HEAD {sha[:7]}."
    latest = runs[0]
    status = latest.get("status") or "unknown"
    conclusion = latest.get("conclusion") or "none"
    if status == "completed" and conclusion == "success":
        return True, f"HEAD {sha[:7]} CI is green (run {latest.get('id', '?')})."
    return False, f"HEAD {sha[:7]} CI is not green (status={status}, conclusion={conclusion})."


def build_utf8_env(base_env: dict[str, str] | None = None) -> dict[str, str]:
    """Return a subprocess environment with PYTHONUTF8=1 and PYTHONIOENCODING=utf-8 forced."""
    env = dict(base_env if base_env is not None else os.environ)
    env["PYTHONUTF8"] = "1"
    env["PYTHONIOENCODING"] = "utf-8"
    return env


@contextlib.contextmanager
def acquire_master_ops_lock(repo_root: Path, timeout_sec: int = 30) -> Iterator[Path]:
    """Acquire .shared/master_ops.lock exclusively and release it on exit."""
    shared_dir = repo_root / ".shared"
    shared_dir.mkdir(parents=True, exist_ok=True)
    lock_path = shared_dir / "master_ops.lock"
    deadline = time.monotonic() + max(0, timeout_sec)

    while True:
        try:
            fd = os.open(str(lock_path), os.O_CREAT | os.O_EXCL | os.O_WRONLY)
            try:
                os.write(fd, f"pid={os.getpid()} ts={int(time.time())}\n".encode("utf-8"))
            finally:
                os.close(fd)
            break
        except FileExistsError:
            if time.monotonic() >= deadline:
                raise TimeoutError(f"Timed out waiting for lock: {lock_path}")
            time.sleep(0.5)

    try:
        yield lock_path
    finally:
        lock_path.unlink(missing_ok=True)


def run_op(
    repo_root: Path,
    prompt: str,
    *,
    effort: str = CANONICAL_AGY_EFFORT,
    agy_bin: str = "agy",
    timeout: int = 900,
    retry_on_fail: bool = False,
    max_retries: int = 1,
    watch_ci: bool = False,
    require_green_head: bool = False,
    sha_override: str | None = None,
    repo: str = DEFAULT_REPO,
    dry_run: bool = False,
    lock_timeout_sec: int = 30,
) -> int:
    """Execute agy under master_ops.lock with UTF-8 env, optional retry, and optional CI watch."""
    if require_green_head:
        sha = (sha_override or "").strip() or get_head_sha(repo_root)
        is_green, msg = check_head_ci_green(repo=repo, sha=sha, repo_root=repo_root)
        if not is_green:
            print(f"[agy_op_runner] --require-green-head blocked launch: {msg}", file=sys.stderr)
            return 1
        print(f"[agy_op_runner] {msg}")

    discovered_rules = discover_workspace_rules(repo_root)
    if discovered_rules:
        rel_paths = [
            str(p.relative_to(repo_root)) if p.is_relative_to(repo_root) else str(p)
            for p in discovered_rules
        ]
        print(f"[agy_op_runner] discovered rules ({len(rel_paths)}): {', '.join(rel_paths)}")

    env = build_utf8_env()
    cmd = build_agy_command(prompt, agy_bin=agy_bin, effort=effort)
    attempts = 1 + (max(0, max_retries) if retry_on_fail else 0)

    with acquire_master_ops_lock(repo_root, timeout_sec=lock_timeout_sec):
        last_rc = 1
        for attempt in range(1, attempts + 1):
            if dry_run:
                last_rc = 0
                break
            proc = subprocess.run(
                cmd,
                cwd=str(repo_root),
                env=env,
                capture_output=True,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=timeout,
                check=False,
            )
            if proc.stdout:
                print(proc.stdout, end="" if proc.stdout.endswith("\n") else "\n")
            if proc.stderr:
                print(proc.stderr, file=sys.stderr, end="" if proc.stderr.endswith("\n") else "\n")
            last_rc = proc.returncode
            if last_rc == 0:
                break
            if attempt < attempts:
                print(f"[agy_op_runner] attempt {attempt} failed (rc={last_rc}); retrying...", file=sys.stderr)

    if last_rc == 0 and watch_ci and not dry_run:
        sha = get_head_sha(repo_root)
        return watch_and_notify(
            repo=repo,
            sha=sha,
            poll_sec=20,
            timeout_sec=600,
            once=False,
            dry_run=False,
            repo_root=repo_root,
        )
    return last_rc


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Run agy safely for master_ops with UTF-8 env and lock.")
    group = parser.add_mutually_exclusive_group(required=False)
    group.add_argument("--prompt-file", type=Path, help="Path to UTF-8 prompt file")
    group.add_argument("--prompt", type=str, help="Inline prompt string")
    parser.add_argument("--effort", default=CANONICAL_AGY_EFFORT, help="agy effort level (default: low)")
    parser.add_argument("--watch-ci", action="store_true", help="Watch Android CI after successful op")
    parser.add_argument(
        "--require-green-head",
        action="store_true",
        help="Verify latest Android CI on HEAD is green before launching agy",
    )
    parser.add_argument(
        "--sha",
        type=str,
        default=None,
        help="Explicit commit SHA for --require-green-head check (defaults to git HEAD)",
    )
    parser.add_argument("--retry-on-fail", action="store_true", help="Retry once if agy exits non-zero")
    parser.add_argument("--max-retries", type=int, default=1, help="Max retries when --retry-on-fail is set")
    parser.add_argument("--timeout", type=int, default=900, help="Timeout per agy invocation in seconds")
    parser.add_argument("--repo", default=DEFAULT_REPO, help="GitHub owner/repo for --watch-ci")
    parser.add_argument("--repo-root", type=Path, default=TOOLS_DIR.parent, help="Repository root directory")
    parser.add_argument("--agy-bin", default="agy", help="agy executable name or path")
    parser.add_argument("--dry-run", action="store_true", help="Acquire lock and validate without invoking agy")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    os.environ["PYTHONUTF8"] = "1"
    os.environ["PYTHONIOENCODING"] = "utf-8"
    args = parse_args(argv)
    repo_root = args.repo_root.resolve()
    if args.prompt_file is None and args.prompt is None:
        if args.require_green_head:
            sha = (args.sha or "").strip() or get_head_sha(repo_root)
            is_green, msg = check_head_ci_green(repo=args.repo, sha=sha, repo_root=repo_root)
            if not is_green:
                print(f"[agy_op_runner] --require-green-head blocked launch: {msg}", file=sys.stderr)
                return 1
            print(f"[agy_op_runner] {msg}")
            return 0
        print("Either --prompt-file, --prompt, or --require-green-head is required.", file=sys.stderr)
        return 2
    if args.prompt_file is not None:
        prompt = args.prompt_file.read_text(encoding="utf-8-sig").strip()
    else:
        prompt = (args.prompt or "").strip()
    if not prompt:
        print("Prompt cannot be empty.", file=sys.stderr)
        return 2
    return run_op(
        repo_root=repo_root,
        prompt=prompt,
        effort=args.effort,
        agy_bin=args.agy_bin,
        timeout=args.timeout,
        retry_on_fail=args.retry_on_fail,
        max_retries=args.max_retries,
        watch_ci=args.watch_ci,
        require_green_head=args.require_green_head,
        sha_override=args.sha,
        repo=args.repo,
        dry_run=args.dry_run,
    )


if __name__ == "__main__":
    raise SystemExit(main())
