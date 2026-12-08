#!/usr/bin/env python3
"""Shared HTTP/TLS client helpers with Windows SSL context fallback."""

from __future__ import annotations

import io
import json
import os
import shutil
import ssl
import subprocess
import tempfile
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any


def _env_allows_insecure_fallback() -> bool:
    raw = os.environ.get("AG_ALLOW_INSECURE_TLS", "").strip().lower()
    if raw in ("0", "false", "no", "off"):
        return False
    return True


def build_ssl_contexts(allow_unverified_fallback: bool | None = None) -> list[ssl.SSLContext]:
    """Build ordered SSL contexts: default -> relaxed VERIFY_X509_STRICT -> unverified."""
    contexts: list[ssl.SSLContext] = [ssl.create_default_context()]

    ctx_relaxed = ssl.create_default_context()
    if hasattr(ssl, "VERIFY_X509_STRICT"):
        ctx_relaxed.verify_flags &= ~ssl.VERIFY_X509_STRICT
    contexts.append(ctx_relaxed)

    use_fallback = (
        _env_allows_insecure_fallback()
        if allow_unverified_fallback is None
        else allow_unverified_fallback
    )
    if use_fallback:
        contexts.append(ssl._create_unverified_context())

    return contexts


class CrossHostAuthStripRedirectHandler(urllib.request.HTTPRedirectHandler):
    """Strip Authorization headers whenever a 3xx redirect changes hostname."""

    def redirect_request(
        self,
        req: urllib.request.Request,
        fp: Any,
        code: int,
        msg: str,
        headers: Any,
        newurl: str,
    ) -> urllib.request.Request | None:
        new_req = super().redirect_request(req, fp, code, msg, headers, newurl)
        if new_req is None:
            return None
        old_host = (urllib.parse.urlparse(req.full_url).hostname or "").lower()
        new_host = (urllib.parse.urlparse(new_req.full_url).hostname or "").lower()
        if old_host != new_host:
            for hdr_map in (new_req.headers, new_req.unredirected_hdrs):
                for key in [k for k in hdr_map if k.lower() == "authorization"]:
                    del hdr_map[key]
        return new_req


def _curl_escape(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"').replace("\r", "").replace("\n", "")


def _find_curl_bin() -> str | None:
    return shutil.which("curl.exe") or shutil.which("curl")


def _curl_fallback(
    req: urllib.request.Request,
    timeout: int | float = 30,
    last_exc: Exception | None = None,
) -> bytes:
    """Fallback to UTF-8 `curl -K -` when Python urllib hits Windows SSL/URLError."""
    curl_bin = _find_curl_bin()
    if not curl_bin:
        if last_exc is not None:
            raise last_exc
        raise urllib.error.URLError("curl executable not found for TLS fallback")

    max_time = max(1, int(timeout))
    connect_time = min(15, max_time)
    method = (req.get_method() or "GET").upper()
    config_lines = [
        f'url = "{_curl_escape(req.full_url)}"',
        f'request = "{_curl_escape(method)}"',
        "silent",
        "show-error",
        "fail",
        "location",
        f"connect-timeout = {connect_time}",
        f"max-time = {max_time}",
    ]
    for k, v in req.header_items():
        config_lines.append(f'header = "{_curl_escape(f"{k}: {v}")}"')

    tmp_body: Path | None = None
    try:
        if req.data is not None:
            fd, tmp_name = tempfile.mkstemp(prefix="ag_curl_", suffix=".bin")
            os.close(fd)
            tmp_body = Path(tmp_name)
            raw_data = req.data if isinstance(req.data, (bytes, bytearray)) else str(req.data).encode("utf-8")
            tmp_body.write_bytes(bytes(raw_data))
            config_lines.append(f'data-binary = "@{_curl_escape(str(tmp_body))}"')

        attempts = [False]
        if _env_allows_insecure_fallback():
            attempts.append(True)

        last_err = ""
        for idx, insecure in enumerate(attempts):
            lines = list(config_lines)
            if insecure:
                lines.append("insecure")
            cfg_bytes = ("\n".join(lines) + "\n").encode("utf-8")
            proc = subprocess.run(
                [curl_bin, "-K", "-"],
                input=cfg_bytes,
                capture_output=True,
                timeout=max_time + 5,
                check=False,
            )
            if proc.returncode == 0:
                return proc.stdout
            last_err = (proc.stderr or b"").decode("utf-8", errors="replace").strip()
            if proc.returncode == 22:
                raise urllib.error.HTTPError(
                    req.full_url,
                    502,
                    last_err or "curl HTTP error (22)",
                    {},
                    io.BytesIO(proc.stdout or b""),
                )
            # Only retry with insecure on TLS/cert curl exit codes (35, 51, 60, 77)
            if idx == 0 and proc.returncode not in (35, 51, 60, 77):
                break

        raise urllib.error.URLError(last_err or "curl fallback failed")
    finally:
        if tmp_body is not None:
            tmp_body.unlink(missing_ok=True)


def urlopen_with_tls_fallback(
    req: urllib.request.Request,
    timeout: int | float = 30,
    contexts: list[ssl.SSLContext] | None = None,
) -> bytes:
    """Open URL with ordered TLS contexts, falling back to UTF-8 curl -K - on transport/SSL errors."""
    ctx_list = contexts if contexts is not None else build_ssl_contexts()
    last_exc: Exception | None = None
    for ctx in ctx_list:
        try:
            opener = urllib.request.build_opener(
                urllib.request.HTTPSHandler(context=ctx),
                CrossHostAuthStripRedirectHandler(),
            )
            with opener.open(req, timeout=timeout) as resp:
                return resp.read()
        except urllib.error.HTTPError:
            raise
        except (urllib.error.URLError, ssl.SSLError) as exc:
            last_exc = exc
            continue
    if last_exc is not None:
        return _curl_fallback(req, timeout=timeout, last_exc=last_exc)
    raise RuntimeError("No SSL contexts available for urlopen_with_tls_fallback")


def request_bytes(
    url: str,
    *,
    method: str = "GET",
    headers: dict[str, str] | None = None,
    data: bytes | None = None,
    timeout: int | float = 30,
    contexts: list[ssl.SSLContext] | None = None,
) -> bytes:
    req = urllib.request.Request(url, data=data, headers=headers or {}, method=method)
    return urlopen_with_tls_fallback(req, timeout=timeout, contexts=contexts)


def request_text(
    url: str,
    *,
    method: str = "GET",
    headers: dict[str, str] | None = None,
    data: bytes | None = None,
    timeout: int | float = 30,
    encoding: str = "utf-8",
    contexts: list[ssl.SSLContext] | None = None,
) -> str:
    raw = request_bytes(
        url,
        method=method,
        headers=headers,
        data=data,
        timeout=timeout,
        contexts=contexts,
    )
    return raw.decode(encoding, errors="replace")


def request_json(
    url: str,
    *,
    method: str = "GET",
    headers: dict[str, str] | None = None,
    payload: Any = None,
    timeout: int | float = 30,
    contexts: list[ssl.SSLContext] | None = None,
) -> Any:
    req_headers = dict(headers or {})
    data: bytes | None = None
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
        req_headers.setdefault("Content-Type", "application/json")
    text = request_text(
        url,
        method=method,
        headers=req_headers,
        data=data,
        timeout=timeout,
        contexts=contexts,
    )
    return json.loads(text)
