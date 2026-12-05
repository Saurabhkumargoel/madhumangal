#!/usr/bin/env python3
"""Zero-Firewall Inverted-LAN pairing client for Windows / Linux / macOS.

Strictly opens OUTBOUND HTTP connections to the phone's temporary pairing server
(port 9933), triggering ZERO Windows Defender Firewall prompts.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import hashlib
import hmac
import json
import os
import platform
import re
import secrets
import socket
import struct
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

from mini_qr import encode_qr_matrix, render_unicode_qr  # noqa: E402

DEFAULT_PORT = 9933
DEFAULT_STORE = TOOLS_DIR.parent / ".shared" / "trusted_devices.json"
PBKDF2_ITERATIONS = 10_000


def sha256_hex(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def hmac_sha256_hex(key: bytes, msg: str) -> str:
    return hmac.new(key, msg.encode("utf-8"), hashlib.sha256).hexdigest()


def derive_pin_key(pin: str, salt: str) -> bytes:
    digits = "".join(ch for ch in pin if ch.isdigit())
    return hashlib.pbkdf2_hmac("sha256", digits.encode("utf-8"), salt.encode("utf-8"), PBKDF2_ITERATIONS, 32)


def parse_short_code(raw: str) -> tuple[str, int | None, str]:
    cleaned = raw.strip().replace(" ", "")
    if "-" in cleaned:
        parts = cleaned.split("-")
        if len(parts) != 2:
            raise ValueError(f"Invalid short code format: {raw}")
        left, right = parts
        if len(left) == 3 and len(right) == 3 and left.isdigit() and right.isdigit():
            return ("hotspot", None, left + right)
        if left.isdigit() and right.isdigit() and len(right) == 4 and 1 <= int(left) <= 254:
            return ("lan", int(left), right)
        raise ValueError(f"Invalid short code: {raw}")
    if len(cleaned) == 6 and cleaned.isdigit():
        return ("hotspot", None, cleaned)
    raise ValueError(f"Unsupported short code: {raw}")


def parse_windows_route_gateway(text: str) -> str | None:
    best: tuple[int, str] | None = None
    pat = re.compile(r"^\s*0\.0\.0\.0\s+0\.0\.0\.0\s+(\d+\.\d+\.\d+\.\d+)\s+\d+\.\d+\.\d+\.\d+\s+(\d+)")
    for line in text.splitlines():
        m = pat.match(line)
        if m and m.group(1) != "0.0.0.0":
            metric = int(m.group(2))
            if best is None or metric < best[0]:
                best = (metric, m.group(1))
    return best[1] if best else None


def parse_windows_ipconfig(text: str) -> tuple[str | None, str | None]:
    gw, ip = None, None
    for line in text.splitlines():
        low = line.lower()
        m = re.search(r"(\d+\.\d+\.\d+\.\d+)", line)
        if not m:
            continue
        if "ipv4 address" in low and ip is None and not m.group(1).startswith("127."):
            ip = m.group(1)
        elif "default gateway" in low and gw is None and m.group(1) != "0.0.0.0":
            gw = m.group(1)
    return gw, ip


def parse_linux_proc_route(text: str) -> str | None:
    for line in text.splitlines()[1:]:
        cols = line.strip().split()
        if len(cols) >= 3 and cols[1] == "00000000":
            return socket.inet_ntoa(struct.pack("<I", int(cols[2], 16)))
    return None


def detect_default_gateway() -> str | None:
    if platform.system().lower().startswith("win"):
        for cmd, parser in ((["route", "print", "0.0.0.0"], parse_windows_route_gateway), (["ipconfig"], lambda o: parse_windows_ipconfig(o)[0])):
            try:
                gw = parser(subprocess.run(cmd, capture_output=True, text=True, timeout=3, check=False).stdout)
                if gw:
                    return gw
            except OSError:
                pass
        return None
    proc = Path("/proc/net/route")
    return parse_linux_proc_route(proc.read_text(encoding="utf-8", errors="replace")) if proc.is_file() else None


def detect_local_ipv4() -> str | None:
    if platform.system().lower().startswith("win"):
        try:
            _, ip = parse_windows_ipconfig(subprocess.run(["ipconfig"], capture_output=True, text=True, timeout=3, check=False).stdout)
            if ip:
                return ip
        except OSError:
            pass
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
            sock.connect(("192.0.2.1", 80))
            ip = sock.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
    except OSError:
        pass
    return None


def _http_json(base_url: str, path: str, method: str = "GET", payload: dict | None = None, headers: dict[str, str] | None = None, timeout: float = 5.0) -> tuple[int, dict]:
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    req_headers = {"Accept": "application/json", **({"Content-Type": "application/json"} if data is not None else {}), **(headers or {})}
    req = urllib.request.Request(f"{base_url}{path}", data=data, headers=req_headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8")
            return resp.status, json.loads(raw) if raw else {}
    except urllib.error.HTTPError as err:
        raw = err.read().decode("utf-8", errors="replace")
        try:
            return err.code, json.loads(raw) if raw else {}
        except json.JSONDecodeError:
            return err.code, {"error": raw}


def scan_subnet_for_phone(subnet_prefix: str, port: int = DEFAULT_PORT) -> str | None:
    def probe(last: int) -> str | None:
        host = f"{subnet_prefix}.{last}"
        try:
            code, data = _http_json(f"http://{host}:{port}", "/v1/pair/hello", timeout=0.35)
            return host if code == 200 and data.get("protocol") == "madhu-pair-v1" else None
        except Exception:
            return None

    with concurrent.futures.ThreadPoolExecutor(max_workers=32) as pool:
        for res in pool.map(probe, range(1, 255)):
            if res:
                return res
    return None


def load_or_create_pc_id(store_path: Path) -> str:
    if store_path.is_file():
        try:
            existing = json.loads(store_path.read_text(encoding="utf-8")).get("self_pc_id", "").strip()
            if existing:
                return existing
        except (OSError, json.JSONDecodeError):
            pass
    return f"pc-{secrets.token_hex(6)}"


def save_trusted_device(store_path: Path, pc_id: str, pc_name: str, claim_resp: dict) -> Path:
    store_path.parent.mkdir(parents=True, exist_ok=True)
    existing = {}
    if store_path.is_file():
        try:
            existing = json.loads(store_path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            existing = {}
    devices = existing.get("devices") if isinstance(existing.get("devices"), dict) else {}
    phone_id = claim_resp.get("phone_id", "unknown")
    devices[phone_id] = {
        "phone_id": phone_id,
        "phone_name": claim_resp.get("phone_name", "Madhumangal-Phone"),
        "token": claim_resp["token"],
        "whitelisted": bool(claim_resp.get("whitelisted", False)),
        "paired_at": int(time.time()),
    }
    payload = {"self_pc_id": pc_id, "self_pc_name": pc_name, "active_phone_id": phone_id, "devices": devices}
    store_path.write_text(json.dumps(payload, indent=2), encoding="utf-8")
    return store_path


def _launch_tk_qr_window(uri: str, pc_name: str, stop_event: threading.Event) -> threading.Thread | None:
    try:
        import tkinter as tk
    except ImportError:
        return None

    def _run() -> None:
        try:
            root = tk.Tk()
            root.title("Madhumangal Zero-Firewall Pair")
            root.configure(bg="#0F141C")
            matrix = encode_qr_matrix(uri)
            cell, pad = 6, 4
            size = (len(matrix) + pad * 2) * cell
            tk.Label(root, text=f"Scan with Madhumangal ({pc_name})", fg="#E2E8F0", bg="#0F141C").pack(pady=8)
            canvas = tk.Canvas(root, width=size, height=size, bg="#FFFFFF", highlightthickness=0)
            canvas.pack(padx=14, pady=6)
            for r, row in enumerate(matrix):
                for c, dark in enumerate(row):
                    if dark:
                        canvas.create_rectangle((c + pad) * cell, (r + pad) * cell, (c + pad + 1) * cell, (r + pad + 1) * cell, fill="#000000", outline="")
            tk.Label(root, text="Zero Windows Firewall prompts (outbound only)", fg="#94A3B8", bg="#0F141C").pack(pady=6)
            def _poll() -> None:
                if stop_event.is_set():
                    root.destroy()
                else:
                    root.after(300, _poll)
            root.after(300, _poll)
            root.mainloop()
        except Exception:
            pass

    t = threading.Thread(target=_run, daemon=True)
    t.start()
    return t


def _poll_claim(base_url: str, knock_id: str, pc_nonce: str, proof_key: bytes, timeout_s: float) -> dict:
    proof = hmac_sha256_hex(proof_key, knock_id + pc_nonce)
    deadline = time.monotonic() + timeout_s
    while time.monotonic() < deadline:
        code, resp = _http_json(base_url, f"/v1/pair/claim/{knock_id}", headers={"X-Pair-Proof": proof}, timeout=5.0)
        if code == 200 and resp.get("status") == "approved" and resp.get("token"):
            return resp
        if code == 403 or resp.get("status") == "rejected":
            raise RuntimeError(f"Pairing rejected or invalid proof ({code}): {resp}")
        time.sleep(0.6)
    raise TimeoutError("Timed out waiting for phone approval")


def pair_with_qr(
    host: str, port: int = DEFAULT_PORT, store_path: Path = DEFAULT_STORE, timeout_s: float = 120.0,
    show_gui: bool = True, qr_secret: str | None = None, pc_nonce: str | None = None,
) -> dict:
    pc_id = load_or_create_pc_id(store_path)
    pc_name = socket.gethostname()
    secret = qr_secret or secrets.token_hex(16)
    nonce = pc_nonce or secrets.token_hex(8)
    uri = f"madhu-pair://v1?id={urllib.parse.quote(pc_id)}&name={urllib.parse.quote(pc_name)}&sec={secret}&n={nonce}"
    print("\nScan this QR code in Madhumangal -> Settings -> Pair with PC:")
    print(render_unicode_qr(encode_qr_matrix(uri)))
    print(f"\nFallback paste URI:\n{uri}\n")
    stop_gui = threading.Event()
    if show_gui and (platform.system().lower().startswith("win") or os.environ.get("DISPLAY")):
        _launch_tk_qr_window(uri, pc_name, stop_gui)
    try:
        base_url = f"http://{host}:{port}"
        code, hello = _http_json(base_url, "/v1/pair/hello")
        if code != 200 or not hello.get("ok"):
            raise RuntimeError(f"Phone hello failed ({code}): {hello}")
        code, knock = _http_json(base_url, "/v1/pair/knock", method="POST", payload={"pc_id": pc_id, "pc_name": pc_name, "pc_nonce": nonce, "sec_hash": sha256_hex(secret)})
        if code != 200 or not knock.get("ok"):
            raise RuntimeError(f"Phone knock failed ({code}): {knock}")
        print(f"Connected to {hello.get('phone_name')} • SAS: {knock.get('sas_code')} — waiting for phone scan/approval...")
        claim = _poll_claim(base_url, knock["knock_id"], nonce, secret.encode("utf-8"), timeout_s)
        save_trusted_device(store_path, pc_id, pc_name, claim)
        print(f"Paired & token saved to {store_path}")
        return claim
    finally:
        stop_gui.set()


def pair_with_code(
    short_code: str, host: str | None = None, port: int = DEFAULT_PORT,
    store_path: Path = DEFAULT_STORE, timeout_s: float = 120.0,
) -> dict:
    kind, last_octet, pin = parse_short_code(short_code)
    target_host = host
    if not target_host:
        if kind == "hotspot":
            target_host = detect_default_gateway()
        else:
            local_ip = detect_local_ipv4()
            if local_ip and last_octet is not None:
                target_host = f"{local_ip.rsplit('.', 1)[0]}.{last_octet}"
    if not target_host:
        raise RuntimeError("Could not resolve phone IP automatically; pass --host <phone_ip>")

    pc_id = load_or_create_pc_id(store_path)
    pc_name, nonce, base_url = socket.gethostname(), secrets.token_hex(8), f"http://{target_host}:{port}"
    code, hello = _http_json(base_url, "/v1/pair/hello")
    if code != 200 or not hello.get("ok"):
        raise RuntimeError(f"Phone hello failed ({code}): {hello}")
    code, knock = _http_json(base_url, "/v1/pair/knock", method="POST", payload={"pc_id": pc_id, "pc_name": pc_name, "pc_nonce": nonce, "mode": "code"})
    if code != 200 or not knock.get("ok"):
        raise RuntimeError(f"Phone knock failed ({code}): {knock}")
    pin_key = derive_pin_key(pin, knock["salt"])
    proof = hmac_sha256_hex(pin_key, knock["challenge"] + pc_id)
    code, vresp = _http_json(base_url, "/v1/pair/verify-code", method="POST", payload={"knock_id": knock["knock_id"], "proof": proof})
    if code != 200 or not vresp.get("ok"):
        raise RuntimeError(f"Code verification failed ({code}): {vresp}")
    print(f"Code verified with {hello.get('phone_name')} • SAS: {knock.get('sas_code')} — waiting for phone tap...")
    claim = _poll_claim(base_url, knock["knock_id"], nonce, pin_key, timeout_s)
    save_trusted_device(store_path, pc_id, pc_name, claim)
    print(f"Paired & token saved to {store_path}")
    return claim


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Madhumangal Zero-Firewall Outbound PC Pairing Client")
    parser.add_argument("--code", help="Manual short code shown on phone (e.g. 482-915 or 104-4829)")
    parser.add_argument("--manual", action="store_true", help="Prompt interactively for manual short code")
    parser.add_argument("--host", help="Explicit phone IPv4 address (auto-detected on hotspot by default)")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Phone pairing port (default 9933)")
    parser.add_argument("--scan", action="store_true", help="Quickly scan local /24 subnet for phone server")
    parser.add_argument("--no-gui", action="store_true", help="Terminal QR only (no Tkinter window)")
    parser.add_argument("--timeout", type=float, default=120.0, help="Seconds to wait for approval")
    parser.add_argument("--store", type=Path, default=DEFAULT_STORE, help="Trusted devices JSON output path")
    args = parser.parse_args(argv)
    code_val = args.code or (input("Enter phone pairing code (e.g. 482-915 or 104-4829): ").strip() if args.manual else None)
    if code_val:
        pair_with_code(code_val, host=args.host, port=args.port, store_path=args.store, timeout_s=args.timeout)
        return 0
    host = args.host or (scan_subnet_for_phone(detect_local_ipv4().rsplit(".", 1)[0], args.port) if args.scan and detect_local_ipv4() else None) or detect_default_gateway()
    if not host:
        print("Error: Could not auto-detect phone gateway. Pass --host <phone_ip>, --scan, or --code <short_code>.", file=sys.stderr)
        return 1
    pair_with_qr(host=host, port=args.port, store_path=args.store, timeout_s=args.timeout, show_gui=not args.no_gui)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
