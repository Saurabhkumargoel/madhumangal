#!/usr/bin/env python3
"""Unit & HTTP integration tests for Madhumangal Connect (tools/madhumangal_connect)."""

from __future__ import annotations

import json
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from unittest import mock

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

from madhumangal_connect import qr_svg, server, service  # noqa: E402


class _MockPhoneHandler(BaseHTTPRequestHandler):
    """Minimal mock of the phone's port-9933 pairing server."""

    last_mode: str = "code"

    def log_message(self, format: str, *args) -> None:  # noqa: A002
        return

    def _send(self, code: int, body: dict) -> None:
        raw = json.dumps(body).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self) -> None:  # noqa: N802
        if self.path == "/v1/pair/hello":
            self._send(
                200,
                {
                    "ok": True,
                    "protocol": "madhu-pair-v1",
                    "phone_id": "phone-test-01",
                    "phone_name": "MockPixel",
                },
            )
            return
        if self.path.startswith("/v1/pair/claim/"):
            self._send(
                200,
                {
                    "ok": True,
                    "status": "approved",
                    "phone_id": "phone-test-01",
                    "phone_name": "MockPixel",
                    "token": "tok_test_abc123",
                    "whitelisted": True,
                },
            )
            return
        self._send(404, {"ok": False})

    def do_POST(self) -> None:  # noqa: N802
        length = int(self.headers.get("Content-Length", "0"))
        _ = self.rfile.read(length) if length else b""
        if self.path == "/v1/pair/knock":
            self._send(
                200,
                {
                    "ok": True,
                    "knock_id": "knock-99",
                    "sas_code": "654321",
                    "salt": "testsalt",
                    "challenge": "testchallenge",
                },
            )
            return
        if self.path == "/v1/pair/verify-code":
            self._send(200, {"ok": True})
            return
        self._send(404, {"ok": False})


class TestMadhumangalConnect(unittest.TestCase):
    def setUp(self) -> None:
        self.tmpdir = tempfile.TemporaryDirectory()
        self.store_path = Path(self.tmpdir.name) / "trusted_devices.json"
        self.srv = server.create_server(
            host="127.0.0.1",
            port=0,
            store_path=self.store_path,
            quiet=True,
        )
        self.port = self.srv.server_address[1]
        self.base_url = f"http://127.0.0.1:{self.port}"
        self.thread = threading.Thread(target=self.srv.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self) -> None:
        self.srv.shutdown()
        self.srv.server_close()
        self.thread.join(timeout=2)
        self.tmpdir.cleanup()

    def _req(self, path: str, method: str = "GET", payload: dict | None = None) -> tuple[int, dict | str]:
        data = json.dumps(payload).encode("utf-8") if payload is not None else None
        headers = {"Content-Type": "application/json"} if data is not None else {}
        req = urllib.request.Request(f"{self.base_url}{path}", data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                raw = resp.read().decode("utf-8")
                ctype = resp.headers.get("Content-Type", "")
                if "application/json" in ctype:
                    return resp.status, json.loads(raw)
                return resp.status, raw
        except urllib.error.HTTPError as err:
            raw = err.read().decode("utf-8")
            return err.code, json.loads(raw)

    def test_html_ui_served(self) -> None:
        code, body = self._req("/")
        self.assertEqual(code, 200)
        self.assertIsInstance(body, str)
        self.assertIn("Madhumangal Connect", body)
        self.assertIn("/api/pair", body)

    def test_status_endpoint(self) -> None:
        with mock.patch("pc_pair_client.detect_lan_ipv4_candidates", return_value=["192.168.1.50"]), \
             mock.patch("pc_pair_client.detect_default_gateway", return_value="192.168.1.1"):
            code, data = self._req("/api/status")
        self.assertEqual(code, 200)
        self.assertTrue(data["ok"])
        self.assertTrue(data["pc_id"].startswith("pc-"))
        self.assertEqual(data["lan_candidates"], ["192.168.1.50"])
        self.assertEqual(data["gateway"], "192.168.1.1")
        self.assertEqual(data["default_port"], 9933)

    def test_qr_endpoint_and_svg_rendering(self) -> None:
        code, data = self._req("/api/qr")
        self.assertEqual(code, 200)
        self.assertTrue(data["ok"])
        self.assertTrue(data["uri"].startswith("madhu-pair://v1?"))

        svg_text = data["svg"]
        root = ET.fromstring(svg_text)
        self.assertTrue(root.tag.endswith("svg"))
        self.assertIn("viewBox", root.attrib)
        children = list(root)
        self.assertEqual(len(children), 2)
        self.assertTrue(children[0].tag.endswith("rect"))
        self.assertTrue(children[1].tag.endswith("path"))
        self.assertIn("M", children[1].attrib["d"])

        # Calling with refresh=1 rotates secret
        _, refreshed = self._req("/api/qr?refresh=1")
        self.assertNotEqual(refreshed["qr_secret"], data["qr_secret"])

    def test_render_svg_qr_direct(self) -> None:
        svg = qr_svg.render_svg_qr("madhu-pair://v1?id=pc-1&name=Test&sec=abc&n=123", cell_size=6, quiet_zone=2)
        root = ET.fromstring(svg)
        self.assertEqual(root.attrib["shape-rendering"], "crispEdges")

    def test_scan_endpoint_discovers_mock_phone(self) -> None:
        phone_srv = HTTPServer(("127.0.0.1", 0), _MockPhoneHandler)
        phone_port = phone_srv.server_address[1]
        t = threading.Thread(target=phone_srv.serve_forever, daemon=True)
        t.start()
        try:
            with mock.patch("pc_pair_client.detect_lan_ipv4_candidates", return_value=[]), \
                 mock.patch("pc_pair_client.detect_default_gateway", return_value="127.0.0.1"):
                code, data = self._req(f"/api/scan?port={phone_port}")
            self.assertEqual(code, 200)
            self.assertTrue(data["ok"])
            self.assertEqual(len(data["phones"]), 1)
            self.assertEqual(data["phones"][0]["host"], "127.0.0.1")
            self.assertEqual(data["phones"][0]["phone_name"], "MockPixel")
            self.assertTrue(data["phones"][0]["healthy"])
        finally:
            phone_srv.shutdown()
            phone_srv.server_close()
            t.join(timeout=2)

    def test_pair_code_and_devices_endpoints(self) -> None:
        phone_srv = HTTPServer(("127.0.0.1", 0), _MockPhoneHandler)
        phone_port = phone_srv.server_address[1]
        t = threading.Thread(target=phone_srv.serve_forever, daemon=True)
        t.start()
        try:
            code, res = self._req(
                "/api/pair",
                method="POST",
                payload={"mode": "code", "code": "482-915", "host": "127.0.0.1", "port": phone_port},
            )
            self.assertEqual(code, 200)
            self.assertTrue(res["ok"])
            self.assertEqual(res["device"]["phone_id"], "phone-test-01")
            self.assertEqual(res["device"]["last_host"], "127.0.0.1")

            # Verify /api/devices lists it and can ping it
            d_code, d_res = self._req("/api/devices?check=1")
            self.assertEqual(d_code, 200)
            self.assertEqual(len(d_res["devices"]), 1)
            self.assertTrue(d_res["devices"][0]["active"])
            self.assertTrue(d_res["devices"][0]["healthy"])

            # Ping via POST /api/devices
            p_code, p_res = self._req(
                "/api/devices",
                method="POST",
                payload={"action": "ping", "phone_id": "phone-test-01", "port": phone_port},
            )
            self.assertEqual(p_code, 200)
            self.assertTrue(p_res["healthy"])

            # Remove device via POST /api/devices
            r_code, r_res = self._req(
                "/api/devices",
                method="POST",
                payload={"action": "remove", "phone_id": "phone-test-01"},
            )
            self.assertEqual(r_code, 200)
            self.assertEqual(r_res["removed"], "phone-test-01")
        finally:
            phone_srv.shutdown()
            phone_srv.server_close()
            t.join(timeout=2)

    def test_pair_invalid_code_returns_clean_error(self) -> None:
        code, res = self._req("/api/pair", method="POST", payload={"mode": "code", "code": "abc"})
        self.assertEqual(code, 400)
        self.assertFalse(res["ok"])
        self.assertIn("Invalid pairing code", res["error"])
        self.assertNotIn("Traceback", res["error"])

    def test_error_formatting_is_human_readable(self) -> None:
        self.assertIn("Timed out", service.format_human_error(TimeoutError("timed out")))
        self.assertIn("not reachable", service.format_human_error(ConnectionRefusedError("[Errno 10061] refused")))
        self.assertIn("rejected", service.format_human_error(RuntimeError("Pairing rejected (403)")))
        self.assertNotIn("Traceback", service.format_human_error(OSError("Network is unreachable")))


if __name__ == "__main__":
    unittest.main()
