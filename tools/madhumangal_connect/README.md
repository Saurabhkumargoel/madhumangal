# Madhumangal Connect

Lightweight, zero-dependency Python stdlib desktop companion server and AnyDesk-style browser UI for pairing your PC with **Madhumangal** on Android over LAN /24 or hotspot (outbound port `9933` only — zero Windows Firewall prompts).

## Quick Start

- **Windows 10/11:** Double-click `run_madhumangal_connect.bat` (or run from terminal).
- **Linux (Debian 13 / Ubuntu):** Run `./run_madhumangal_connect.sh` (or `chmod +x run_madhumangal_connect.sh` first).
- **Manual CLI:**
  ```bash
  PYTHONPATH=tools python3 -m madhumangal_connect
  ```

Your default browser opens automatically to `http://127.0.0.1:<port>/`.

## Features

- **6-Digit Code Pairing:** Enter the short code shown in **Madhumangal -> Settings -> Pair with PC** and click **Pair**.
- **Crisp SVG QR Code:** Scan directly from your phone camera or copy the fallback `madhu-pair://` URI.
- **Auto-Detected Phones:** Concurrently scans active LAN `/24` adapters on port `9933` (skipping virtual/loopback adapters).
- **Paired Devices & Health:** View saved devices, check live connectivity with **Ping / Reconnect**, or remove stale entries.

## CLI Options

- `--port <N>`: Bind to a fixed port instead of an ephemeral port (`0`).
- `--host <IP>`: Bind address (default `127.0.0.1`).
- `--store <PATH>`: Custom `trusted_devices.json` path.
- `--no-browser`: Start the server without opening a browser tab.
- `--verbose`: Print HTTP request logs.
