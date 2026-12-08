#!/usr/bin/env python3
"""Shared HTTP/TLS client helpers with Windows SSL context fallback."""

from __future__ import annotations

import json
import os
import ssl
import urllib.error
import urllib.parse
import urllib.request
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


def urlopen_with_tls_fallback(
    req: urllib.request.Request,
    timeout: int | float = 30,
    contexts: list[ssl.SSLContext] | None = None,
) -> bytes:
    """Open URL with ordered TLS contexts, retrying only on transport/SSL errors."""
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
        raise last_exc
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
