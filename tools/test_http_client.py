from __future__ import annotations

import io
import ssl
import sys
import urllib.error
import urllib.request
from pathlib import Path
from unittest.mock import patch

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parent))
import http_client as mod


class _FakeResp:
    def __init__(self, body: bytes) -> None:
        self._body = body

    def read(self) -> bytes:
        return self._body

    def __enter__(self) -> _FakeResp:
        return self

    def __exit__(self, *args: object) -> None:
        return None


def test_build_ssl_contexts_order_and_env_override(monkeypatch) -> None:
    monkeypatch.delenv("AG_ALLOW_INSECURE_TLS", raising=False)
    ctxs = mod.build_ssl_contexts()
    assert len(ctxs) == 3
    if hasattr(ssl, "VERIFY_X509_STRICT"):
        assert (ctxs[1].verify_flags & ssl.VERIFY_X509_STRICT) == 0
    assert ctxs[2].verify_mode == ssl.CERT_NONE

    monkeypatch.setenv("AG_ALLOW_INSECURE_TLS", "0")
    strict_only = mod.build_ssl_contexts()
    assert len(strict_only) == 2


def test_urlopen_with_tls_fallback_retries_on_ssl_error() -> None:
    seen_contexts: list[ssl.SSLContext] = []
    c1, c2, c3 = mod.build_ssl_contexts(allow_unverified_fallback=True)

    def fake_urlopen(req, timeout=30, context=None):
        seen_contexts.append(context)
        if context is c1:
            raise urllib.error.URLError(ssl.SSLCertVerificationError("cert failed"))
        if context is c2:
            raise ssl.SSLError("strict failed")
        return _FakeResp(b'{"ok": true}')

    req = urllib.request.Request("https://api.telegram.org/bot123/sendMessage", method="POST")
    with patch.object(urllib.request, "urlopen", side_effect=fake_urlopen):
        data = mod.request_json(
            "https://api.telegram.org/bot123/sendMessage",
            method="POST",
            payload={"chat_id": "1", "text": "hi"},
            contexts=[c1, c2, c3],
        )

    assert data == {"ok": True}
    assert seen_contexts == [c1, c2, c3]


def test_urlopen_with_tls_fallback_does_not_retry_http_error() -> None:
    c1, c2, c3 = mod.build_ssl_contexts(allow_unverified_fallback=True)
    calls = 0

    def fake_urlopen(req, timeout=30, context=None):
        nonlocal calls
        calls += 1
        raise urllib.error.HTTPError(req.full_url, 404, "Not Found", {}, io.BytesIO(b""))

    req = urllib.request.Request("https://api.github.com/repos/x/y", method="GET")
    with patch.object(urllib.request, "urlopen", side_effect=fake_urlopen):
        with pytest.raises(urllib.error.HTTPError):
            mod.urlopen_with_tls_fallback(req, contexts=[c1, c2, c3])

    assert calls == 1
