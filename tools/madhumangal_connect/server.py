"""Lightweight Python stdlib HTTP server for Madhumangal Connect."""

from __future__ import annotations

import argparse
import json
import sys
import threading
import urllib.parse
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

TOOLS_DIR = Path(__file__).resolve().parent.parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import pc_pair_client  # noqa: E402
from madhumangal_connect import service  # noqa: E402
from madhumangal_connect.web_ui import HTML_TEMPLATE  # noqa: E402


class ConnectHTTPServer(ThreadingHTTPServer):
    """ThreadingHTTPServer carrying configuration for Madhumangal Connect."""

    daemon_threads = True

    def __init__(
        self,
        server_address: tuple[str, int],
        store_path: Path = pc_pair_client.DEFAULT_STORE,
        default_port: int = pc_pair_client.DEFAULT_PORT,
        quiet: bool = True,
    ) -> None:
        self.store_path = store_path
        self.default_port = default_port
        self.quiet = quiet
        self._qr_lock = threading.Lock()
        self._cached_qr: dict[str, Any] | None = None
        super().__init__(server_address, ConnectRequestHandler)

    def get_qr_session(self, refresh: bool = False) -> dict[str, Any]:
        with self._qr_lock:
            if refresh or self._cached_qr is None:
                self._cached_qr = service.generate_qr_session(store_path=self.store_path)
            return dict(self._cached_qr)


class ConnectRequestHandler(BaseHTTPRequestHandler):
    """HTTP request handler serving the AnyDesk-style UI and JSON APIs."""

    server: ConnectHTTPServer

    def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
        if not self.server.quiet:
            super().log_message(format, *args)

    def _send_json(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def _send_html(self, status: int, html: str) -> None:
        body = html.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def _read_json_body(self) -> dict[str, Any]:
        length_hdr = self.headers.get("Content-Length", "0").strip()
        length = int(length_hdr) if length_hdr.isdigit() else 0
        if length <= 0:
            return {}
        raw = self.rfile.read(min(length, 65536)).decode("utf-8", errors="replace")
        parsed = json.loads(raw)
        if not isinstance(parsed, dict):
            raise ValueError("JSON body must be an object.")
        return parsed

    def do_GET(self) -> None:  # noqa: N802
        parsed = urllib.parse.urlparse(self.path)
        query = urllib.parse.parse_qs(parsed.query)
        try:
            if parsed.path in ("/", "/index.html"):
                self._send_html(200, HTML_TEMPLATE)
                return
            if parsed.path == "/api/status":
                self._send_json(200, service.get_status(store_path=self.server.store_path))
                return
            if parsed.path == "/api/qr":
                refresh = query.get("refresh", ["0"])[0] in ("1", "true", "yes")
                self._send_json(200, self.server.get_qr_session(refresh=refresh))
                return
            if parsed.path == "/api/scan":
                port_raw = query.get("port", [str(self.server.default_port)])[0]
                port = int(port_raw) if port_raw.isdigit() else self.server.default_port
                self._send_json(200, service.scan_phones(port=port))
                return
            if parsed.path == "/api/devices":
                check = query.get("check", ["0"])[0] in ("1", "true", "yes")
                self._send_json(
                    200,
                    service.list_devices(store_path=self.server.store_path, check_health=check),
                )
                return
            self._send_json(404, {"ok": False, "error": f"Unknown endpoint: {parsed.path}"})
        except Exception as exc:
            self._send_json(500, {"ok": False, "error": service.format_human_error(exc)})

    def do_POST(self) -> None:  # noqa: N802
        parsed = urllib.parse.urlparse(self.path)
        try:
            payload = self._read_json_body()
        except (ValueError, json.JSONDecodeError):
            self._send_json(400, {"ok": False, "error": "Invalid JSON request body."})
            return

        try:
            if parsed.path == "/api/scan":
                port = int(payload.get("port") or self.server.default_port)
                self._send_json(200, service.scan_phones(port=port))
                return
            if parsed.path == "/api/pair":
                status, data = service.pair_device(payload, store_path=self.server.store_path)
                self._send_json(status, data)
                return
            if parsed.path == "/api/devices":
                status, data = service.manage_device_action(payload, store_path=self.server.store_path)
                self._send_json(status, data)
                return
            self._send_json(404, {"ok": False, "error": f"Unknown endpoint: {parsed.path}"})
        except Exception as exc:
            self._send_json(500, {"ok": False, "error": service.format_human_error(exc)})


def create_server(
    host: str = "127.0.0.1",
    port: int = 0,
    store_path: Path = pc_pair_client.DEFAULT_STORE,
    default_port: int = pc_pair_client.DEFAULT_PORT,
    quiet: bool = True,
) -> ConnectHTTPServer:
    """Create a configured Madhumangal Connect HTTP server."""
    return ConnectHTTPServer(
        (host, port),
        store_path=store_path,
        default_port=default_port,
        quiet=quiet,
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Madhumangal Connect Desktop Companion UI")
    parser.add_argument("--host", default="127.0.0.1", help="Bind host (default 127.0.0.1)")
    parser.add_argument("--port", type=int, default=0, help="Bind port (default 0 = ephemeral)")
    parser.add_argument(
        "--store",
        type=Path,
        default=pc_pair_client.DEFAULT_STORE,
        help="Trusted devices JSON store path",
    )
    parser.add_argument("--no-browser", action="store_true", help="Do not auto-open browser")
    parser.add_argument("--verbose", action="store_true", help="Print HTTP access logs")
    args = parser.parse_args(argv)

    server = create_server(
        host=args.host,
        port=args.port,
        store_path=args.store,
        quiet=not args.verbose,
    )
    actual_port = server.server_address[1]
    url = f"http://{args.host}:{actual_port}/"
    print(f"Madhumangal Connect running at {url}")
    print("Press Ctrl+C to stop.")

    if not args.no_browser:
        threading.Timer(0.25, lambda: webbrowser.open(url)).start()

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down Madhumangal Connect.")
    finally:
        server.server_close()
    return 0
