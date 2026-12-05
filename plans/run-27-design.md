# Run 27 Design — Zero-Firewall Inverted-LAN Pairing

## Scope & Checklist

### Goal — Zero Windows Firewall Prompts
- Invert the pairing TCP connection: the **Android phone** hosts a temporary local HTTP/1.1 pairing server on `0.0.0.0:9933` (auto-stops after 120s or after pairing claim), while the **Windows PC** (`tools/pc_pair_client.py`) opens **outbound-only** HTTP connections to the phone.

### Part 1: Android Pairing Engine & FOSS QR UI (`app/` — all files `<= 320` lines)
1. **Protocol & Crypto Helpers (`app/src/main/java/com/madhumangal/pairing/InvertedPairingProtocol.kt`):**
   - `QrPairPayload.parse(uri)` for `madhu-pair://v1?id=...&name=...&sec=...&n=...` using pure Java `URI`/`URLDecoder` (JVM-testable).
   - `sha256Hex`, `hmacSha256Hex`, `derivePinKey` (`PBKDF2WithHmacSHA256`, 10,000 iterations, 256-bit), `constantTimeEquals`.
   - `formatHotspotCode(pin6)` (`482-915`), `formatLanShortCode(lastOctet, pin4)` (`104-4829`), `parseShortCode(raw)`, and `computeSasCode(phoneId, pcId, phoneNonce, pcNonce)`.
2. **Temporary Local Phone Pairing Server (`app/src/main/java/com/madhumangal/pairing/InvertedPairingServer.kt`):**
   - Pure-Java `ServerSocket` HTTP/1.1 server (`0.0.0.0:9933`, ephemeral `0` in tests), bounded 4-thread pool, 16 KB max body, 120s auto-shutdown timer + remaining-seconds `StateFlow`.
   - Endpoints: `GET /v1/pair/hello`, `POST /v1/pair/knock`, `POST /v1/pair/verify-code` (max 3 attempts then `429`), `GET /v1/pair/claim/<knock_id>` (`X-Pair-Proof` verified; `202 pending`, `200 approved` ONCE with token then `claimed` without token, `403` on bad proof).
   - `approveQrPayload(payload, whitelist)` matches `PENDING` knock or caches scanned QR for 30s if laptop knocks slightly later, generates 256-bit `SecureRandom` token, persists via `TinkCredentialVault` (`SecretAliases.LAN_PC_AUTH_TOKEN`) + `UserPreferences`, and marks `APPROVED`.
3. **FOSS CameraX + ZXing QR UI & Preferences Wiring:**
   - Add Apache-2.0 `com.google.zxing:core:3.5.3` + `androidx.camera:camera-{camera2,lifecycle,view}:1.3.4` in `gradle/libs.versions.toml` & `app/build.gradle.kts` (zero GMS/ML Kit).
   - Add `CAMERA` permission + optional camera `<uses-feature android:required="false">` in `app/src/main/AndroidManifest.xml`.
   - Persist `pairedPcId`, `pairedPcName`, `whitelistedPcIds` in `UserPreferences` / `PreferencesKeys` / `PreferencesRepository` + `MainViewModel`.
   - Build `FossQrScannerView.kt` (`<= 320` lines) & `ZeroFirewallPairingDialog.kt` (`<= 320` lines) wired into `SettingsAiAndLanSection.kt` (`<= 380` lines) with 2 tabs (`Scan PC QR` default + paste URI fallback, and `Manual Code on Laptop` with Hotspot & Wi-Fi codes + `[x] Whitelist this PC` + Approve/Reject).

### Part 2: Windows Zero-Firewall Outbound PC Client & Docs
1. **`tools/mini_qr.py` (`<= 260` lines):** Pure-Python stdlib ISO-18004 QR encoder (versions 1..10, byte mode, GF(256) Reed-Solomon, mask optimization) for terminal Unicode blocks & Tkinter canvas.
2. **`tools/pc_pair_client.py` (`<= 380` lines):** Stdlib-only outbound client (zero inbound sockets), Windows Default Gateway & local subnet detection (`route print` / `ipconfig` + `/proc/net/route` fallback), optional `--host` / `--scan`, QR mode + `--code` manual challenge-response mode, saving token & phone metadata to `.shared/trusted_devices.json`.
3. **`docs/ZERO_FIREWALL_PAIRING.md` (`<= 90` lines)** + version bump (`VERSION_CODE=104`, `VERSION_NAME=0.1.0-alpha.4`, `fastlane/metadata/android/en-US/changelogs/104.txt`).

### Verification
- `app/src/test/java/com/madhumangal/pairing/InvertedLanPairingTest.kt` (`@Test(timeout = 15_000)`).
- `tools/test_pc_pair_client.py`.
- Python unittest + `check_static_gates.py` (7/7) + `check_fdroid_compliance.py` (5/5) + Gradle `testCoreDebugUnitTest :core:kernel:test assembleCoreDebug --no-daemon`.
- Merge into `main`, push `origin main`, delete feature branch, verify `Android CI` green.
