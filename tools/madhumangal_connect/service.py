"""Core companion service wrapping tools/pc_pair_client.py for HTTP/Web UI use."""

from __future__ import annotations

import concurrent.futures
import json
import secrets
import socket
import sys
import time
import urllib.error
import urllib.parse
from pathlib import Path
from typing import Any

TOOLS_DIR = Path(__file__).resolve().parent.parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import pc_pair_client  # noqa: E402
from madhumangal_connect.qr_svg import render_svg_qr  # noqa: E402


def format_human_error(exc: BaseException | str) -> str:
    """Convert low-level network/pairing exceptions into clear, user-friendly messages."""
    raw = str(exc).strip()
    low = raw.lower()

    if isinstance(exc, TimeoutError) or "timed out" in low or "timeout" in low:
        return (
            "Timed out waiting for your phone. Make sure 'Pair with PC' is open on "
            "Madhumangal and both devices are on the same Wi-Fi or hotspot."
        )
    if "invalid short code" in low or "unsupported short code" in low:
        return (
            "Invalid pairing code format. Enter the 6-digit code (e.g. 482-915) "
            "or LAN code (e.g. 104-4829) shown on your phone."
        )
    if "403" in low or "rejected" in low or "invalid proof" in low:
        return (
            "Pairing was rejected or the code/QR did not match. Refresh the code on "
            "your phone and try again."
        )
    if "could not resolve phone ip" in low or "no madhumangal pairing server" in low:
        return (
            "Could not find a Madhumangal phone on your LAN. Open Settings -> Pair with PC "
            "on your phone, or enter the phone IP address manually."
        )
    if (
        isinstance(exc, ConnectionRefusedError)
        or "10061" in low
        or "connection refused" in low
        or "actively refused" in low
    ):
        return (
            "Phone pairing server is not reachable (connection refused). Open "
            "Madhumangal -> Settings -> Pair with PC on your phone and retry."
        )
    if "name or service not known" in low or "getaddrinfo failed" in low:
        return "Invalid or unreachable phone IP address. Check the IP and try again."
    if isinstance(exc, urllib.error.HTTPError):
        return f"Phone returned HTTP {exc.code}. Check that Pair with PC is active on your phone."
    if isinstance(exc, (urllib.error.URLError, OSError)):
        return (
            "Network error while contacting the phone. Verify both devices share the "
            "same Wi-Fi or hotspot."
        )
    if not raw:
        return "Unexpected error while communicating with the phone."
    return raw.splitlines()[0][:240]


def _read_store(store_path: Path) -> dict[str, Any]:
    if not store_path.is_file():
        return {}
    try:
        data = json.loads(store_path.read_text(encoding="utf-8"))
        return data if isinstance(data, dict) else {}
    except (OSError, json.JSONDecodeError):
        return {}


def _write_store(store_path: Path, payload: dict[str, Any]) -> None:
    store_path.parent.mkdir(parents=True, exist_ok=True)
    store_path.write_text(json.dumps(payload, indent=2), encoding="utf-8")


def _update_device_host(store_path: Path, phone_id: str, host: str, port: int) -> None:
    if not phone_id or not host:
        return
    data = _read_store(store_path)
    devices = data.get("devices")
    if isinstance(devices, dict) and phone_id in devices and isinstance(devices[phone_id], dict):
        devices[phone_id]["last_host"] = host
        devices[phone_id]["last_port"] = port
        _write_store(store_path, data)


def get_status(store_path: Path = pc_pair_client.DEFAULT_STORE) -> dict[str, Any]:
    """Return local PC identity, active LAN candidates, and gateway info."""
    return {
        "ok": True,
        "app": "Madhumangal Connect",
        "pc_id": pc_pair_client.load_or_create_pc_id(store_path),
        "pc_name": socket.gethostname(),
        "lan_candidates": pc_pair_client.detect_lan_ipv4_candidates(),
        "gateway": pc_pair_client.detect_default_gateway(),
        "default_port": pc_pair_client.DEFAULT_PORT,
        "store_path": str(store_path),
    }


def generate_qr_session(
    store_path: Path = pc_pair_client.DEFAULT_STORE,
    pc_name: str | None = None,
    qr_secret: str | None = None,
    pc_nonce: str | None = None,
) -> dict[str, Any]:
    """Generate a fresh pairing URI and crisp SVG QR code."""
    pc_id = pc_pair_client.load_or_create_pc_id(store_path)
    resolved_name = pc_name or socket.gethostname()
    secret = qr_secret or secrets.token_hex(16)
    nonce = pc_nonce or secrets.token_hex(8)
    uri = (
        f"madhu-pair://v1?id={urllib.parse.quote(pc_id)}"
        f"&name={urllib.parse.quote(resolved_name)}"
        f"&sec={secret}&n={nonce}"
    )
    svg = render_svg_qr(uri)
    return {
        "ok": True,
        "uri": uri,
        "svg": svg,
        "pc_id": pc_id,
        "pc_name": resolved_name,
        "qr_secret": secret,
        "pc_nonce": nonce,
        "created_at": int(time.time()),
    }


def _probe_phone(host: str, port: int, timeout: float) -> dict[str, Any] | None:
    started = time.monotonic()
    try:
        code, data = pc_pair_client._http_json(f"http://{host}:{port}", "/v1/pair/hello", timeout=timeout)
        if code == 200 and data.get("protocol") == "madhu-pair-v1":
            latency_ms = max(1, int((time.monotonic() - started) * 1000))
            return {
                "host": host,
                "port": port,
                "phone_id": data.get("phone_id") or host,
                "phone_name": data.get("phone_name") or "Madhumangal Phone",
                "protocol": data.get("protocol"),
                "latency_ms": latency_ms,
                "healthy": True,
            }
    except Exception:
        return None
    return None


def scan_phones(
    port: int = pc_pair_client.DEFAULT_PORT,
    timeout: float = 0.35,
    prefixes: list[str] | None = None,
) -> dict[str, Any]:
    """Concurrently scan active LAN /24 subnets (and gateway) for Madhumangal phones."""
    if prefixes is None:
        seen: set[str] = set()
        prefixes = []
        for ip in pc_pair_client.detect_lan_ipv4_candidates():
            pref = ip.rsplit(".", 1)[0]
            if pref not in seen:
                seen.add(pref)
                prefixes.append(pref)

    targets: list[str] = []
    seen_hosts: set[str] = set()
    gateway = pc_pair_client.detect_default_gateway()
    if gateway and gateway not in seen_hosts:
        seen_hosts.add(gateway)
        targets.append(gateway)

    for pref in prefixes:
        for last in range(1, 255):
            host = f"{pref}.{last}"
            if host not in seen_hosts:
                seen_hosts.add(host)
                targets.append(host)

    phones: list[dict[str, Any]] = []
    if targets:
        with concurrent.futures.ThreadPoolExecutor(max_workers=64) as pool:
            futures = [pool.submit(_probe_phone, host, port, timeout) for host in targets]
            for fut in concurrent.futures.as_completed(futures):
                found = fut.result()
                if found:
                    phones.append(found)

    phones.sort(key=lambda item: (item["latency_ms"], item["host"]))
    return {
        "ok": True,
        "port": port,
        "prefixes": prefixes,
        "phones": phones,
        "scanned_at": int(time.time()),
    }


def ping_phone(
    host: str,
    port: int = pc_pair_client.DEFAULT_PORT,
    timeout: float = 1.5,
) -> dict[str, Any]:
    """Check live reachability of a phone pairing endpoint."""
    clean_host = host.strip()
    if not clean_host:
        return {"ok": False, "healthy": False, "error": "Phone IP address is required."}
    started = time.monotonic()
    try:
        code, data = pc_pair_client._http_json(
            f"http://{clean_host}:{port}", "/v1/pair/hello", timeout=timeout
        )
        latency_ms = max(1, int((time.monotonic() - started) * 1000))
        if code == 200 and data.get("ok"):
            return {
                "ok": True,
                "healthy": True,
                "host": clean_host,
                "port": port,
                "latency_ms": latency_ms,
                "phone_id": data.get("phone_id"),
                "phone_name": data.get("phone_name", "Madhumangal Phone"),
                "message": f"Online ({latency_ms} ms)",
            }
        return {
            "ok": True,
            "healthy": False,
            "host": clean_host,
            "port": port,
            "message": f"Phone responded with HTTP {code}.",
        }
    except Exception as exc:
        return {
            "ok": True,
            "healthy": False,
            "host": clean_host,
            "port": port,
            "message": format_human_error(exc),
        }


def list_devices(
    store_path: Path = pc_pair_client.DEFAULT_STORE,
    check_health: bool = False,
) -> dict[str, Any]:
    """Return paired devices from trusted_devices.json with optional live health check."""
    data = _read_store(store_path)
    raw_devices = data.get("devices") if isinstance(data.get("devices"), dict) else {}
    active_id = data.get("active_phone_id")
    devices: list[dict[str, Any]] = []

    for phone_id, entry in raw_devices.items():
        if not isinstance(entry, dict):
            continue
        host = entry.get("last_host")
        port = int(entry.get("last_port") or pc_pair_client.DEFAULT_PORT)
        health: dict[str, Any] | None = None
        if check_health and host:
            health = ping_phone(str(host), port=port, timeout=1.0)
        devices.append(
            {
                "phone_id": entry.get("phone_id", phone_id),
                "phone_name": entry.get("phone_name", "Madhumangal-Phone"),
                "whitelisted": bool(entry.get("whitelisted", False)),
                "paired_at": entry.get("paired_at"),
                "active": phone_id == active_id,
                "last_host": host,
                "last_port": port,
                "healthy": health.get("healthy") if health else None,
                "health_message": health.get("message") if health else None,
            }
        )

    devices.sort(key=lambda d: (not d["active"], -(d["paired_at"] or 0)))
    return {
        "ok": True,
        "active_phone_id": active_id,
        "devices": devices,
    }


def manage_device_action(
    payload: dict[str, Any],
    store_path: Path = pc_pair_client.DEFAULT_STORE,
) -> tuple[int, dict[str, Any]]:
    """Handle ping, set_active, or remove actions on paired devices."""
    action = str(payload.get("action") or "").strip().lower()
    if action == "ping":
        host = str(payload.get("host") or "").strip()
        port = int(payload.get("port") or pc_pair_client.DEFAULT_PORT)
        if not host:
            phone_id = str(payload.get("phone_id") or "").strip()
            data = _read_store(store_path)
            entry = (data.get("devices") or {}).get(phone_id, {})
            host = str(entry.get("last_host") or "").strip()
        if not host:
            return 400, {"ok": False, "error": "Enter or scan a phone IP address to ping."}
        result = ping_phone(host, port=port)
        return (200 if result.get("ok") else 400), result

    phone_id = str(payload.get("phone_id") or "").strip()
    if not phone_id:
        return 400, {"ok": False, "error": "phone_id is required."}

    data = _read_store(store_path)
    devices = data.get("devices") if isinstance(data.get("devices"), dict) else {}
    if phone_id not in devices:
        return 404, {"ok": False, "error": f"Device '{phone_id}' not found."}

    if action == "set_active":
        data["active_phone_id"] = phone_id
        _write_store(store_path, data)
        return 200, {"ok": True, "active_phone_id": phone_id}
    if action == "remove":
        devices.pop(phone_id, None)
        if data.get("active_phone_id") == phone_id:
            data["active_phone_id"] = next(iter(devices), None)
        _write_store(store_path, data)
        return 200, {"ok": True, "removed": phone_id}

    return 400, {"ok": False, "error": f"Unsupported device action: {action}"}


def pair_device(
    payload: dict[str, Any],
    store_path: Path = pc_pair_client.DEFAULT_STORE,
) -> tuple[int, dict[str, Any]]:
    """Execute manual short-code or QR pairing via tools/pc_pair_client.py."""
    mode = str(payload.get("mode") or "").strip().lower()
    code_val = str(payload.get("code") or "").strip()
    host = str(payload.get("host") or "").strip() or None
    port = int(payload.get("port") or pc_pair_client.DEFAULT_PORT)
    timeout_s = float(payload.get("timeout_s") or 30.0)

    if not mode:
        mode = "code" if code_val else "qr"

    try:
        if mode == "code":
            if not code_val:
                return 400, {"ok": False, "error": "Please enter the 6-digit pairing code."}
            claim = pc_pair_client.pair_with_code(
                code_val, host=host, port=port, store_path=store_path, timeout_s=timeout_s
            )
        elif mode == "qr":
            if not host:
                host = pc_pair_client.scan_lan_for_phone(port=port) or pc_pair_client.detect_default_gateway()
            if not host:
                return 400, {
                    "ok": False,
                    "error": "Could not find a phone on your LAN. Scan first or enter the phone IP.",
                }
            claim = pc_pair_client.pair_with_qr(
                host=host,
                port=port,
                store_path=store_path,
                timeout_s=timeout_s,
                show_gui=False,
                qr_secret=payload.get("qr_secret"),
                pc_nonce=payload.get("pc_nonce"),
            )
        else:
            return 400, {"ok": False, "error": f"Unsupported pairing mode: {mode}"}

        phone_id = str(claim.get("phone_id") or "")
        if host and phone_id:
            _update_device_host(store_path, phone_id, host, port)

        return 200, {
            "ok": True,
            "message": f"Paired with {claim.get('phone_name', 'Madhumangal Phone')}.",
            "device": {
                "phone_id": phone_id,
                "phone_name": claim.get("phone_name", "Madhumangal Phone"),
                "whitelisted": bool(claim.get("whitelisted", False)),
                "last_host": host,
                "last_port": port,
            },
        }
    except TimeoutError as exc:
        return 504, {"ok": False, "error": format_human_error(exc)}
    except ValueError as exc:
        return 400, {"ok": False, "error": format_human_error(exc)}
    except (RuntimeError, urllib.error.URLError, OSError) as exc:
        return 502, {"ok": False, "error": format_human_error(exc)}
