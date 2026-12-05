# Zero-Firewall Inverted-LAN Pairing

Madhumangal v2.0 pairs your Android phone with your Windows/Linux/macOS PC **without opening any inbound listening port on the PC**, eliminating Windows Defender Firewall prompts on mobile hotspots and home Wi-Fi.

## Why Inverted-LAN?
- **Phone hosts temporary HTTP/1.1 server** (`0.0.0.0:9933`, auto-stops after `120s` or upon claim). Android never triggers inbound firewall dialogs.
- **PC opens outbound-only connections** (`tools/pc_pair_client.py`). Windows allows outbound HTTP without admin privileges or firewall rules.

## Flow 1: Mobile Scans PC QR (Primary)
1. On Android: **Settings → AI & LAN → Pair with PC (Zero-Firewall)** (starts `:9933` automatically).
2. On PC: `python tools/pc_pair_client.py` (stdlib-only; displays QR in Tkinter + terminal, auto-detects mobile hotspot gateway IP, or use `--scan` / `--host <ip>` on home Wi-Fi).
3. PC knocks outbound (`POST /v1/pair/knock` with `sha256(qr_secret)`).
4. Phone scans QR via FOSS **CameraX + ZXing** (or **Paste QR Code Text**), verifies `sha256(qr_secret)`, optionally checks **Whitelist this PC**, generates a 256-bit `SecureRandom` token, and saves it to `TinkCredentialVault` + `UserPreferences`.
5. PC claims token once via `GET /v1/pair/claim/<knock_id>` with `X-Pair-Proof: HMAC-SHA256(qr_secret, knock_id + pc_nonce)` and saves it to `.shared/trusted_devices.json`.

## Flow 2: Manual Short-Code Fallback
1. On Android: switch to **Manual Code** tab to view:
   - **Hotspot Code** (`482-915`): auto-connects to Default Gateway.
   - **Wi-Fi Short Code** (`104-4829`): last IPv4 octet + 4-digit PIN.
2. On PC: `python tools/pc_pair_client.py --code 482-915` (or `--code 104-4829`).
3. Both ends run challenge-response: `HMAC-SHA256(PBKDF2-SHA256(pin, salt, 10000), challenge + pc_id)` — zero plaintext PIN over the wire, 3-attempt `429` lockout.
4. Tap **Approve** on phone (or instant auto-approval if whitelisted) to issue the single-claim 256-bit token.
