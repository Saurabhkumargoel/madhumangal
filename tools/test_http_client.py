from __future__ import annotations

import io
import os
import ssl
import sys
import unittest
import urllib.error
import urllib.request
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
import http_client as mod  # noqa: E402


class _FakeResp:
    def __init__(self, body: bytes) -> None:
        self._body = body

    def read(self) -> bytes:
        return self._body

    def __enter__(self) -> _FakeResp:
        return self

    def __exit__(self, *args: object) -> None:
        return None


class HttpClientTests(unittest.TestCase):
    def test_build_ssl_contexts_order_and_env_override(self) -> None:
        with patch.dict(os.environ, {}, clear=False):
            os.environ.pop("AG_ALLOW_INSECURE_TLS", None)
            ctxs = mod.build_ssl_contexts()
            self.assertEqual(len(ctxs), 3)
            if hasattr(ssl, "VERIFY_X509_STRICT"):
                self.assertEqual(ctxs[1].verify_flags & ssl.VERIFY_X509_STRICT, 0)
            self.assertEqual(ctxs[2].verify_mode, ssl.CERT_NONE)

        with patch.dict(os.environ, {"AG_ALLOW_INSECURE_TLS": "0"}):
            strict_only = mod.build_ssl_contexts()
            self.assertEqual(len(strict_only), 2)

    def test_urlopen_with_tls_fallback_retries_on_ssl_error(self) -> None:
        seen_contexts: list[ssl.SSLContext] = []
        seen_handlers: list[object] = []
        c1, c2, c3 = mod.build_ssl_contexts(allow_unverified_fallback=True)

        def fake_build_opener(*handlers):
            seen_handlers.extend(handlers)
            ctx = next(h._context for h in handlers if isinstance(h, urllib.request.HTTPSHandler))

            class _FakeOpener:
                def open(self, req, timeout=30):
                    seen_contexts.append(ctx)
                    if ctx is c1:
                        raise urllib.error.URLError(ssl.SSLCertVerificationError("cert failed"))
                    if ctx is c2:
                        raise ssl.SSLError("strict failed")
                    return _FakeResp(b'{"ok": true}')

            return _FakeOpener()

        with patch.object(urllib.request, "build_opener", side_effect=fake_build_opener):
            data = mod.request_json(
                "https://api.telegram.org/bot123/sendMessage",
                method="POST",
                payload={"chat_id": "1", "text": "hi"},
                contexts=[c1, c2, c3],
            )

        self.assertEqual(data, {"ok": True})
        self.assertEqual(seen_contexts, [c1, c2, c3])
        self.assertTrue(any(isinstance(h, mod.CrossHostAuthStripRedirectHandler) for h in seen_handlers))

    def test_urlopen_with_tls_fallback_does_not_retry_http_error(self) -> None:
        c1, c2, c3 = mod.build_ssl_contexts(allow_unverified_fallback=True)
        calls = 0

        def fake_build_opener(*handlers):
            class _FakeOpener:
                def open(self, req, timeout=30):
                    nonlocal calls
                    calls += 1
                    raise urllib.error.HTTPError(req.full_url, 404, "Not Found", {}, io.BytesIO(b""))

            return _FakeOpener()

        req = urllib.request.Request("https://api.github.com/repos/x/y", method="GET")
        with patch.object(urllib.request, "build_opener", side_effect=fake_build_opener):
            with self.assertRaises(urllib.error.HTTPError):
                mod.urlopen_with_tls_fallback(req, contexts=[c1, c2, c3])

        self.assertEqual(calls, 1)

    def test_cross_host_redirect_strips_authorization_header(self) -> None:
        handler = mod.CrossHostAuthStripRedirectHandler()
        req = urllib.request.Request(
            "https://api.github.com/repos/Saurabhkumargoel/madhumangal/actions/jobs/1/logs",
            headers={
                "Authorization": "Bearer ghp_secret123",
                "Accept": "application/vnd.github+json",
                "User-Agent": "madhumangal-ci-watch",
            },
        )
        req.add_unredirected_header("Authorization", "Bearer ghp_secret123")
        new_req = handler.redirect_request(
            req,
            io.BytesIO(b""),
            302,
            "Found",
            {},
            "https://pipelinesghubeus23.actions.githubusercontent.com/logs?sig=abc",
        )
        self.assertIsNotNone(new_req)
        assert new_req is not None
        self.assertNotIn("Authorization", new_req.headers)
        self.assertNotIn("authorization", {k.lower() for k in new_req.headers})
        self.assertNotIn("authorization", {k.lower() for k in new_req.unredirected_hdrs})
        self.assertEqual(new_req.headers.get("User-agent"), "madhumangal-ci-watch")

    def test_same_host_redirect_preserves_authorization_header(self) -> None:
        handler = mod.CrossHostAuthStripRedirectHandler()
        req = urllib.request.Request(
            "https://api.github.com/repos/old/name",
            headers={"Authorization": "Bearer ghp_secret123"},
        )
        new_req = handler.redirect_request(
            req,
            io.BytesIO(b""),
            301,
            "Moved Permanently",
            {},
            "https://api.github.com/repos/new/name",
        )
        self.assertIsNotNone(new_req)
        assert new_req is not None
        self.assertEqual(new_req.headers.get("Authorization"), "Bearer ghp_secret123")

    def test_curl_fallback_runs_on_all_urllib_ssl_failures(self) -> None:
        c1, c2 = mod.build_ssl_contexts(allow_unverified_fallback=False)

        def fail_opener(*handlers):
            class _FailOpener:
                def open(self, req, timeout=30):
                    raise urllib.error.URLError(ssl.SSLError("schannel failed"))

            return _FailOpener()

        captured: dict[str, object] = {}

        class _FakeProc:
            returncode = 0
            stdout = b'{"ok": true, "via": "curl"}'
            stderr = b""

        def fake_run(argv, **kwargs):
            captured["argv"] = argv
            captured["input"] = kwargs.get("input")
            return _FakeProc()

        with (
            patch.object(urllib.request, "build_opener", side_effect=fail_opener),
            patch.object(mod, "_find_curl_bin", return_value="curl.exe"),
            patch.object(mod.subprocess, "run", side_effect=fake_run),
        ):
            data = mod.request_json(
                "https://api.github.com/repos/Saurabhkumargoel/madhumangal/actions/runs",
                headers={"Authorization": "Bearer ghp_secret"},
                contexts=[c1, c2],
            )

        self.assertEqual(data, {"ok": True, "via": "curl"})
        self.assertEqual(captured["argv"], ["curl.exe", "-K", "-"])
        cfg = captured["input"].decode("utf-8")
        self.assertIn('url = "https://api.github.com/repos/Saurabhkumargoel/madhumangal/actions/runs"', cfg)
        self.assertIn('header = "Authorization: Bearer ghp_secret"', cfg)

    def test_curl_fallback_retries_insecure_on_tls_exit_code(self) -> None:
        c1 = mod.build_ssl_contexts(allow_unverified_fallback=False)[0]

        def fail_opener(*handlers):
            class _FailOpener:
                def open(self, req, timeout=30):
                    raise urllib.error.URLError("tls error")

            return _FailOpener()

        calls: list[str] = []

        class _FailTls:
            returncode = 60
            stdout = b""
            stderr = b"SSL certificate problem"

        class _Ok:
            returncode = 0
            stdout = b"ok-body"
            stderr = b""

        def fake_run(argv, **kwargs):
            calls.append(kwargs["input"].decode("utf-8"))
            return _FailTls() if len(calls) == 1 else _Ok()

        with (
            patch.dict(os.environ, {"AG_ALLOW_INSECURE_TLS": "1"}),
            patch.object(urllib.request, "build_opener", side_effect=fail_opener),
            patch.object(mod, "_find_curl_bin", return_value="curl.exe"),
            patch.object(mod.subprocess, "run", side_effect=fake_run),
        ):
            text = mod.request_text("https://example.com/test", contexts=[c1])

        self.assertEqual(text, "ok-body")
        self.assertEqual(len(calls), 2)
        self.assertNotIn("insecure", calls[0])
        self.assertIn("insecure", calls[1])


if __name__ == "__main__":
    unittest.main()
