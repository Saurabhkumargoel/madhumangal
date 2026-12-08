#!/usr/bin/env python3
"""Unit tests for mini_qr.py and Zero-Firewall outbound pc_pair_client.py."""

from __future__ import annotations

import hashlib
import hmac
import json
import secrets
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from unittest import mock

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import mini_qr  # noqa: E402
import pc_pair_client  # noqa: E402


class _MockPhoneState:
    def __init__(self, pin6: str = "482915", pin4: str = "4829") -> None:
        self.phone_id = "phone-mock-1"
        self.phone_name = "MockPhone"
        self.phone_nonce = "pnonce123456"
        self.pin6 = pin6
        self.pin4 = pin4
        self.knocks: dict[str, dict] = {}
        self.expected_qr_secret: str | None = None
        self.auto_approve_qr = True
        self.auto_approve_code = True


def _make_handler(state: _MockPhoneState):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *args) -> None:  # noqa: A002
            return

        def _send(self, code: int, obj: dict) -> None:
            raw = json.dumps(obj).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def do_GET(self) -> None:  # noqa: N802
            if self.path == "/v1/pair/hello":
                self._send(200, {
                    "ok": True,
                    "protocol": "madhu-pair-v1",
                    "phone_id": state.phone_id,
                    "phone_name": state.phone_name,
                    "phone_nonce": state.phone_nonce,
                    "mode": "qr|code",
                })
                return
            if self.path.startswith("/v1/pair/claim/"):
                kid = self.path.split("/v1/pair/claim/", 1)[1]
                k = state.knocks.get(kid)
                if not k:
                    self._send(404, {"error": "unknown"})
                    return
                if k["status"] == "approved":
                    proof = self.headers.get("X-Pair-Proof", "")
                    exp = pc_pair_client.hmac_sha256_hex(k["proof_key"], kid + k["pc_nonce"])
                    if not hmac.compare_digest(proof, exp):
                        self._send(403, {"error": "bad_proof"})
                        return
                    tok = k.pop("token")
                    k["status"] = "claimed"
                    self._send(200, {
                        "status": "approved",
                        "token": tok,
                        "whitelisted": True,
                        "phone_id": state.phone_id,
                        "phone_name": state.phone_name,
                    })
                    return
                self._send(202, {"status": "pending"})
                return
            self._send(404, {"error": "not_found"})

        def do_POST(self) -> None:  # noqa: N802
            length = int(self.headers.get("Content-Length", "0"))
            body = json.loads(self.rfile.read(length).decode("utf-8"))
            if self.path == "/v1/pair/knock":
                kid = "k_" + secrets.token_hex(6)
                entry = {
                    "pc_id": body["pc_id"],
                    "pc_nonce": body["pc_nonce"],
                    "sec_hash": body.get("sec_hash", ""),
                    "challenge": "chal_" + secrets.token_hex(8),
                    "salt": "salt_" + secrets.token_hex(8),
                    "status": "pending",
                }
                if state.auto_approve_qr and state.expected_qr_secret and entry["sec_hash"] == pc_pair_client.sha256_hex(state.expected_qr_secret):
                    entry["proof_key"] = state.expected_qr_secret.encode("utf-8")
                    entry["token"] = secrets.token_hex(32)
                    entry["status"] = "approved"
                state.knocks[kid] = entry
                self._send(200, {
                    "ok": True,
                    "knock_id": kid,
                    "challenge": entry["challenge"],
                    "salt": entry["salt"],
                    "sas_code": "123456",
                })
                return
            if self.path == "/v1/pair/verify-code":
                k = state.knocks[body["knock_id"]]
                for p in (state.pin6, state.pin4):
                    key = pc_pair_client.derive_pin_key(p, k["salt"])
                    exp = pc_pair_client.hmac_sha256_hex(key, k["challenge"] + k["pc_id"])
                    if hmac.compare_digest(body["proof"], exp):
                        k["proof_key"] = key
                        if state.auto_approve_code:
                            k["token"] = secrets.token_hex(32)
                            k["status"] = "approved"
                        self._send(200, {"ok": True, "status": k["status"]})
                        return
                self._send(403, {"ok": False, "error": "invalid_proof"})
                return
            self._send(404, {"error": "not_found"})

    return Handler


class ZeroFirewallPairingClientTest(unittest.TestCase):
    def test_gateway_and_short_code_parsing(self) -> None:
        route_sample = """
IPv4 Route Table
===========================================================================
Active Routes:
Network Destination        Netmask          Gateway       Interface  Metric
          0.0.0.0          0.0.0.0    192.168.43.1   192.168.43.88     35
"""
        self.assertEqual(pc_pair_client.parse_windows_route_gateway(route_sample), "192.168.43.1")
        ipconfig_sample = """
Wireless LAN adapter Wi-Fi:
   IPv4 Address. . . . . . . . . . . : 192.168.1.42
   Default Gateway . . . . . . . . . : 192.168.1.1
"""
        self.assertEqual(pc_pair_client.parse_windows_ipconfig(ipconfig_sample), ("192.168.1.1", "192.168.1.42"))
        proc_route = "Iface\tDestination\tGateway\tFlags\nwlan0\t00000000\t0101A8C0\t0003\n"
        self.assertEqual(pc_pair_client.parse_linux_proc_route(proc_route), "192.168.1.1")

        self.assertEqual(pc_pair_client.parse_short_code("482-915"), ("hotspot", None, "482915"))
        self.assertEqual(pc_pair_client.parse_short_code("104-4829"), ("lan", 104, "4829"))
        with self.assertRaises(ValueError):
            pc_pair_client.parse_short_code("999-4829")

    def test_mini_qr_structure_and_bch(self) -> None:
        self.assertEqual(mini_qr.bch_format_bits(0), 0x77C4)
        self.assertEqual(mini_qr.bch_version_bits(7), 0x07C94)
        uri = "madhu-pair://v1?id=pc-123456&name=MYPC&sec=0123456789abcdef0123456789abcdef&n=0123456789abcdef"
        matrix = mini_qr.encode_qr_matrix(uri)
        n = len(matrix)
        self.assertGreaterEqual(n, 37)
        self.assertTrue(all(len(row) == n for row in matrix))
        # Verify 7x7 finder outer borders & centers
        for top, left in ((0, 0), (0, n - 7), (n - 7, 0)):
            for i in range(7):
                self.assertTrue(matrix[top][left + i])
                self.assertTrue(matrix[top + 6][left + i])
                self.assertTrue(matrix[top + i][left])
                self.assertTrue(matrix[top + i][left + 6])
            self.assertTrue(matrix[top + 3][left + 3])
        self.assertTrue(matrix[n - 8][8])
        text_qr = mini_qr.render_unicode_qr(matrix)
        self.assertGreater(len(text_qr.splitlines()), 15)

    def test_client_source_opens_zero_inbound_sockets(self) -> None:
        src = (TOOLS_DIR / "pc_pair_client.py").read_text(encoding="utf-8")
        for forbidden in (".bind(", ".listen(", "HTTPServer", "ThreadingHTTPServer"):
            self.assertNotIn(forbidden, src)

    def test_qr_and_manual_code_loopback_end_to_end(self) -> None:
        state = _MockPhoneState(pin6="482915", pin4="4829")
        qr_secret = "abcdef0123456789abcdef0123456789"
        state.expected_qr_secret = qr_secret
        httpd = ThreadingHTTPServer(("127.0.0.1", 0), _make_handler(state))
        port = httpd.server_address[1]
        t = threading.Thread(target=httpd.serve_forever, daemon=True)
        t.start()
        try:
            with tempfile.TemporaryDirectory() as tmp:
                store = Path(tmp) / "trusted_devices.json"
                qr_res = pc_pair_client.pair_with_qr(
                    host="127.0.0.1",
                    port=port,
                    store_path=store,
                    timeout_s=5.0,
                    show_gui=False,
                    qr_secret=qr_secret,
                )
                self.assertEqual(qr_res["status"], "approved")
                saved = json.loads(store.read_text(encoding="utf-8"))
                self.assertEqual(saved["devices"]["phone-mock-1"]["token"], qr_res["token"])

                code_res = pc_pair_client.pair_with_code(
                    short_code="482-915",
                    host="127.0.0.1",
                    port=port,
                    store_path=store,
                    timeout_s=5.0,
                )
                self.assertEqual(code_res["status"], "approved")
                saved2 = json.loads(store.read_text(encoding="utf-8"))
                self.assertEqual(saved2["devices"]["phone-mock-1"]["token"], code_res["token"])
        finally:
            httpd.shutdown()
            httpd.server_close()

    def test_retry_recovery_after_connection_refused(self) -> None:
        calls = {"n": 0}

        def fake_http(base_url: str, path: str, **kwargs):
            calls["n"] += 1
            if calls["n"] < 3:
                raise urllib.error.URLError(ConnectionRefusedError(10061, "Connection refused"))
            return 200, {"ok": True, "protocol": "madhu-pair-v1", "phone_name": "Pixel-8"}

        with (
            mock.patch.object(pc_pair_client, "_http_json", side_effect=fake_http),
            mock.patch.object(pc_pair_client.time, "sleep"),
        ):
            hello = pc_pair_client._wait_for_phone_hello("http://10.245.201.195:9933", timeout_s=5.0, poll_interval_s=0.01)
        self.assertEqual(calls["n"], 3)
        self.assertEqual(hello["phone_name"], "Pixel-8")

        # Exhausted timeout returns clean exit code 1 from main() without raw traceback
        with (
            mock.patch.object(pc_pair_client, "_http_json", side_effect=urllib.error.URLError(ConnectionRefusedError(10061, "refused"))),
            mock.patch.object(pc_pair_client.time, "sleep"),
        ):
            rc = pc_pair_client.main(["--host", "10.245.201.195", "--timeout", "0.05", "--no-gui"])
        self.assertEqual(rc, 1)

    def test_scan_skips_wsl_vethernet_and_discovers_phone(self) -> None:
        ipconfig_multi = """
Ethernet adapter vEthernet (WSL (Hyper-V firewall)):
   IPv4 Address. . . . . . . . . . . : 172.24.160.1
   Subnet Mask . . . . . . . . . . . : 255.255.240.0

Wireless LAN adapter Wi-Fi:
   IPv4 Address. . . . . . . . . . . : 10.245.201.42
   Subnet Mask . . . . . . . . . . . : 255.255.255.0
   Default Gateway . . . . . . . . . : 10.245.201.1
"""
        cands = pc_pair_client.parse_windows_ipconfig_lan_candidates(ipconfig_multi)
        self.assertEqual(cands[0], "10.245.201.42")
        self.assertNotIn("172.24.160.1", cands)

        def fake_http(base_url: str, path: str, **kwargs):
            if base_url == "http://10.245.201.195:9933" and path == "/v1/pair/hello":
                return 200, {"ok": True, "protocol": "madhu-pair-v1"}
            raise urllib.error.URLError("refused")

        with (
            mock.patch.object(pc_pair_client, "detect_lan_ipv4_candidates", return_value=["10.245.201.42"]),
            mock.patch.object(pc_pair_client, "_http_json", side_effect=fake_http),
        ):
            found = pc_pair_client.scan_lan_for_phone(port=9933, timeout=0.05)
        self.assertEqual(found, "10.245.201.195")

    def test_code_without_host_autodiscovers_via_lan_scan(self) -> None:
        state = _MockPhoneState(pin6="012254", pin4="4829")
        httpd = ThreadingHTTPServer(("127.0.0.1", 0), _make_handler(state))
        port = httpd.server_address[1]
        t = threading.Thread(target=httpd.serve_forever, daemon=True)
        t.start()
        try:
            with tempfile.TemporaryDirectory() as tmp:
                store = Path(tmp) / "trusted_devices.json"
                with (
                    mock.patch.object(pc_pair_client, "scan_lan_for_phone", return_value="127.0.0.1") as scan_mock,
                    mock.patch.object(pc_pair_client, "detect_default_gateway", return_value="10.245.201.1"),
                ):
                    res = pc_pair_client.pair_with_code(
                        short_code="012254",
                        host=None,
                        port=port,
                        store_path=store,
                        timeout_s=5.0,
                    )
                scan_mock.assert_called_once_with(port=port)
                self.assertEqual(res["status"], "approved")
        finally:
            httpd.shutdown()
            httpd.server_close()


if __name__ == "__main__":
    unittest.main()
