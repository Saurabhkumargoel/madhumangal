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


_VIRTUAL_ADAPTER_KEYWORDS = (
    "wsl", "vethernet", "hyper-v", "virtual", "vmware", "vbox",
    "docker", "loopback", "bluetooth", "tailscale", "zerotier",
    "tunnel", "teredo", "isatap",
)


def parse_windows_ipconfig_lan_candidates(text: str) -> list[str]:
    sections: list[tuple[str, list[str]]] = []
    cur_header = ""
    cur_lines: list[str] = []
    for line in text.splitlines():
        if line and not line[0].isspace() and line.rstrip().endswith(":"):
            if cur_header or cur_lines:
                sections.append((cur_header, cur_lines))
            cur_header = line.strip()
            cur_lines = []
        else:
            cur_lines.append(line)
    if cur_header or cur_lines:
        sections.append((cur_header, cur_lines))

    physical_gw: list[str] = []
    physical_no_gw: list[str] = []
    virtual_ips: list[str] = []
    for header, lines in sections:
        hdr_low = header.lower()
        is_virtual = any(k in hdr_low for k in _VIRTUAL_ADAPTER_KEYWORDS)
        sec_ips: list[str] = []
        has_gw = False
        for line in lines:
            low = line.lower()
            m = re.search(r"(\d+\.\d+\.\d+\.\d+)", line)
            if not m:
                continue
            addr = m.group(1)
            if "ipv4 address" in low and not addr.startswith(("127.", "169.254.")):
                sec_ips.append(addr)
            elif "default gateway" in low and addr != "0.0.0.0":
                has_gw = True
        if not sec_ips:
            continue
        if is_virtual:
            virtual_ips.extend(sec_ips)
        elif has_gw:
            if "wi-fi" in hdr_low or "wlan" in hdr_low or "wireless" in hdr_low:
                physical_gw = sec_ips + physical_gw
            else:
                physical_gw.extend(sec_ips)
        else:
            physical_no_gw.extend(sec_ips)

    ordered = physical_gw + physical_no_gw if (physical_gw or physical_no_gw) else virtual_ips
    seen: set[str] = set()
    return [ip for ip in ordered if not (ip in seen or seen.add(ip))]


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


def detect_lan_ipv4_candidates() -> list[str]:
    candidates: list[str] = []
    if platform.system().lower().startswith("win"):
        try:
            out = subprocess.run(["ipconfig"], capture_output=True, text=True, timeout=3, check=False).stdout
            candidates.extend(parse_windows_ipconfig_lan_candidates(out))
        except OSError:
            pass
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
            sock.connect(("192.0.2.1", 80))
            ip = sock.getsockname()[0]
            if ip and not ip.startswith(("127.", "169.254.")) and ip not in candidates:
                candidates.append(ip)
    except OSError:
        pass
    return candidates


def detect_local_ipv4() -> str | None:
    cands = detect_lan_ipv4_candidates()
    return cands[0] if cands else None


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


def scan_subnet_for_phone(subnet_prefix: str, port: int = DEFAULT_PORT, timeout: float = 0.35) -> str | None:
    def probe(last: int) -> str | None:
        host = f"{subnet_prefix}.{last}"
        try:
            code, data = _http_json(f"http://{host}:{port}", "/v1/pair/hello", timeout=timeout)
            return host if code == 200 and data.get("protocol") == "madhu-pair-v1" else None
        except Exception:
            return None

    with concurrent.futures.ThreadPoolExecutor(max_workers=64) as pool:
        futures = [pool.submit(probe, last) for last in range(1, 255)]
        for fut in concurrent.futures.as_completed(futures):
            res = fut.result()
            if res:
                return res
    return None


def scan_lan_for_phone(port: int = DEFAULT_PORT, prefixes: list[str] | None = None, timeout: float = 0.35) -> str | None:
    if prefixes is None:
        seen: set[str] = set()
        prefixes = []
        for ip in detect_lan_ipv4_candidates():
            pref = ip.rsplit(".", 1)[0]
            if pref not in seen:
                seen.add(pref)
                prefixes.append(pref)
    for pref in prefixes:
        print(f"Scanning {pref}.1-254 on port {port}...")
        found = scan_subnet_for_phone(pref, port=port, timeout=timeout)
        if found:
            return found
    return None


def _wait_for_phone_hello(base_url: str, timeout_s: float, poll_interval_s: float = 1.0) -> dict:
    print(f"Connecting to {base_url}...")
    deadline = time.monotonic() + max(0.5, timeout_s)
    last_err = "no response"
    printed_wait = False
    while True:
        try:
            code, hello = _http_json(base_url, "/v1/pair/hello", timeout=2.0)
            if code == 200 and hello.get("ok"):
                return hello
            last_err = f"HTTP {code}: {hello}"
        except (urllib.error.URLError, ConnectionError, TimeoutError, OSError) as exc:
            last_err = str(getattr(exc, "reason", exc))
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            raise TimeoutError(
                f"Could not connect to phone pairing server at {base_url} within {timeout_s:.0f}s ({last_err}). "
                "Verify 'Pair with PC' is open on the phone and both devices are on the same Wi-Fi."
            )
        if not printed_wait:
            print(f"Waiting for phone pairing server at {base_url} ({last_err})...")
            printed_wait = True
        time.sleep(min(poll_interval_s, remaining))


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
        hello = _wait_for_phone_hello(base_url, timeout_s=timeout_s)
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
        if kind == "lan" and last_octet is not None:
            candidates = detect_lan_ipv4_candidates()
            for ip in candidates:
                cand_host = f"{ip.rsplit('.', 1)[0]}.{last_octet}"
                try:
                    c, h = _http_json(f"http://{cand_host}:{port}", "/v1/pair/hello", timeout=0.6)
                    if c == 200 and h.get("ok"):
                        target_host = cand_host
                        break
                except (urllib.error.URLError, OSError):
                    continue
            if not target_host:
                target_host = scan_lan_for_phone(port=port) or (f"{candidates[0].rsplit('.', 1)[0]}.{last_octet}" if candidates else None)
        else:
            target_host = scan_lan_for_phone(port=port) or detect_default_gateway()
    if not target_host:
        raise RuntimeError("Could not resolve phone IP automatically via LAN scan or gateway; pass --host <phone_ip>")

    pc_id = load_or_create_pc_id(store_path)
    pc_name, nonce, base_url = socket.gethostname(), secrets.token_hex(8), f"http://{target_host}:{port}"
    hello = _wait_for_phone_hello(base_url, timeout_s=timeout_s)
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
    try:
        if code_val:
            pair_with_code(code_val, host=args.host, port=args.port, store_path=args.store, timeout_s=args.timeout)
            return 0
        if args.host:
            host = args.host
        elif args.scan:
            host = scan_lan_for_phone(port=args.port)
            if not host:
                print(
                    f"Error: No Madhumangal pairing server found on active LAN /24 subnet(s) on port {args.port}. "
                    "Ensure 'Pair with PC' is open on your phone or pass --host <phone_ip>.",
                    file=sys.stderr,
                )
                return 1
        else:
            host = detect_default_gateway()
        if not host:
            print("Error: Could not auto-detect phone gateway. Pass --host <phone_ip>, --scan, or --code <short_code>.", file=sys.stderr)
            return 1
        pair_with_qr(host=host, port=args.port, store_path=args.store, timeout_s=args.timeout, show_gui=not args.no_gui)
        return 0
    except (TimeoutError, RuntimeError, ValueError, urllib.error.URLError, OSError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
