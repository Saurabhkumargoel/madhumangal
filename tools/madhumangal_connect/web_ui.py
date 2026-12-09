"""Self-contained AnyDesk-style Web UI for Madhumangal Connect (100% offline FOSS)."""

from __future__ import annotations

HTML_TEMPLATE = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Madhumangal Connect</title>
  <style>
    :root {
      --bg: #0b1120;
      --panel: #111827;
      --card: #172033;
      --border: #263248;
      --text: #f1f5f9;
      --muted: #94a3b8;
      --accent: #ef4444;
      --accent-hover: #dc2626;
      --ok: #10b981;
      --warn: #f59e0b;
      --info: #38bdf8;
      --mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
      --sans: system-ui, -apple-system, "Segoe UI", Roboto, Ubuntu, Cantarell, sans-serif;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      font-family: var(--sans);
      background: radial-gradient(circle at top right, #172554 0%, var(--bg) 45%);
      color: var(--text);
      min-height: 100vh;
    }
    .wrap {
      max-width: 1120px;
      margin: 0 auto;
      padding: 24px 20px 40px;
    }
    header {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 16px;
      padding: 16px 20px;
      background: var(--panel);
      border: 1px solid var(--border);
      border-radius: 14px;
      margin-bottom: 20px;
    }
    .brand {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .logo {
      width: 40px;
      height: 40px;
      border-radius: 10px;
      background: linear-gradient(135deg, var(--accent), #b91c1c);
      display: grid;
      place-items: center;
      font-weight: 800;
      font-size: 18px;
      color: #fff;
      letter-spacing: -0.5px;
    }
    h1 { font-size: 18px; margin: 0; font-weight: 700; }
    .sub { font-size: 12px; color: var(--muted); margin-top: 2px; }
    .meta-pills { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
    .pill {
      font-size: 12px;
      padding: 6px 10px;
      border-radius: 999px;
      background: var(--card);
      border: 1px solid var(--border);
      color: var(--muted);
      font-family: var(--mono);
    }
    .pill strong { color: var(--text); }
    .grid {
      display: grid;
      grid-template-columns: 1.35fr 0.95fr;
      gap: 20px;
      align-items: start;
    }
    @media (max-width: 860px) {
      .grid { grid-template-columns: 1fr; }
    }
    .stack { display: flex; flex-direction: column; gap: 18px; }
    .card {
      background: var(--panel);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 18px 20px;
    }
    .card-head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      margin-bottom: 14px;
    }
    .card-title { font-size: 15px; font-weight: 600; margin: 0; }
    .muted { color: var(--muted); font-size: 13px; }
    .row { display: flex; gap: 10px; flex-wrap: wrap; }
    input[type="text"] {
      background: var(--bg);
      border: 1px solid var(--border);
      color: var(--text);
      border-radius: 10px;
      padding: 11px 14px;
      font-size: 14px;
      outline: none;
      transition: border-color .15s;
    }
    input[type="text"]:focus { border-color: var(--info); }
    .code-input {
      flex: 1 1 180px;
      font-family: var(--mono);
      font-size: 18px;
      font-weight: 700;
      letter-spacing: 2px;
      text-align: center;
    }
    .host-input { flex: 1 1 150px; font-family: var(--mono); }
    button {
      cursor: pointer;
      border: 1px solid var(--border);
      background: var(--card);
      color: var(--text);
      border-radius: 10px;
      padding: 10px 14px;
      font-size: 13px;
      font-weight: 600;
      transition: background .15s, border-color .15s, opacity .15s;
    }
    button:hover:not(:disabled) { border-color: #475569; background: #1e293b; }
    button:disabled { opacity: 0.55; cursor: not-allowed; }
    .btn-primary {
      background: var(--accent);
      border-color: var(--accent);
      color: #fff;
      padding: 11px 20px;
    }
    .btn-primary:hover:not(:disabled) {
      background: var(--accent-hover);
      border-color: var(--accent-hover);
    }
    .btn-sm { padding: 6px 10px; font-size: 12px; border-radius: 8px; }
    .banner {
      margin-top: 12px;
      padding: 10px 12px;
      border-radius: 10px;
      font-size: 13px;
      line-height: 1.4;
      display: none;
    }
    .banner.show { display: block; }
    .banner.ok { background: rgba(16, 185, 129, .14); border: 1px solid rgba(16, 185, 129, .4); color: #a7f3d0; }
    .banner.err { background: rgba(239, 68, 68, .14); border: 1px solid rgba(239, 68, 68, .4); color: #fecaca; }
    .banner.info { background: rgba(56, 189, 248, .14); border: 1px solid rgba(56, 189, 248, .4); color: #bae6fd; }
    .list { display: flex; flex-direction: column; gap: 10px; }
    .item {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding: 12px 14px;
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 10px;
      flex-wrap: wrap;
    }
    .item-main { display: flex; align-items: center; gap: 10px; min-width: 0; }
    .dot {
      width: 10px;
      height: 10px;
      border-radius: 50%;
      flex-shrink: 0;
      background: var(--muted);
    }
    .dot.ok { background: var(--ok); box-shadow: 0 0 8px rgba(16, 185, 129, .6); }
    .dot.bad { background: var(--accent); }
    .item-name { font-weight: 600; font-size: 14px; }
    .item-sub { font-size: 12px; color: var(--muted); font-family: var(--mono); }
    .item-actions { display: flex; gap: 8px; flex-wrap: wrap; }
    .qr-box {
      background: #ffffff;
      border-radius: 12px;
      padding: 14px;
      display: flex;
      justify-content: center;
      align-items: center;
      margin: 10px 0 14px;
    }
    .qr-box svg { max-width: 240px; width: 100%; height: auto; display: block; }
    .uri-box {
      font-family: var(--mono);
      font-size: 11px;
      color: var(--muted);
      background: var(--bg);
      border: 1px solid var(--border);
      border-radius: 8px;
      padding: 8px 10px;
      word-break: break-all;
      margin-bottom: 12px;
    }
    .steps {
      margin: 12px 0 0;
      padding-left: 18px;
      color: var(--muted);
      font-size: 12px;
      line-height: 1.6;
    }
    .badge {
      display: inline-block;
      font-size: 11px;
      padding: 2px 7px;
      border-radius: 999px;
      background: rgba(16, 185, 129, .18);
      color: #6ee7b7;
      margin-left: 6px;
      font-weight: 600;
    }
  </style>
</head>
<body>
  <div class="wrap">
    <header>
      <div class="brand">
        <div class="logo">M</div>
        <div>
          <h1>Madhumangal Connect</h1>
          <div class="sub">Zero-Firewall LAN &amp; QR Companion</div>
        </div>
      </div>
      <div class="meta-pills">
        <span class="pill">PC: <strong id="pc-name">...</strong></span>
        <span class="pill">ID: <strong id="pc-id">...</strong></span>
        <span class="pill">LAN: <strong id="lan-ip">detecting...</strong></span>
      </div>
    </header>

    <div class="grid">
      <div class="stack">
        <section class="card">
          <div class="card-head">
            <h2 class="card-title">Pair with 6-Digit Code</h2>
            <span class="muted">Outbound only &bull; Port 9933</span>
          </div>
          <div class="row">
            <input id="code-input" class="code-input" type="text" maxlength="10"
              placeholder="482-915" autocomplete="off" />
            <input id="host-input" class="host-input" type="text"
              placeholder="Phone IP (optional)" autocomplete="off" />
            <button id="pair-btn" class="btn-primary" type="button">Pair</button>
          </div>
          <div id="pair-banner" class="banner"></div>
        </section>

        <section class="card">
          <div class="card-head">
            <h2 class="card-title">Auto-Detected Phones (LAN /24)</h2>
            <button id="scan-btn" class="btn-sm" type="button">Scan Network</button>
          </div>
          <div id="scan-list" class="list">
            <div class="muted">Scanning local network for Madhumangal phones...</div>
          </div>
        </section>

        <section class="card">
          <div class="card-head">
            <h2 class="card-title">Paired Devices</h2>
            <button id="refresh-devices-btn" class="btn-sm" type="button">Check Health</button>
          </div>
          <div id="devices-list" class="list">
            <div class="muted">Loading paired devices...</div>
          </div>
        </section>
      </div>

      <div class="stack">
        <section class="card">
          <div class="card-head">
            <h2 class="card-title">Instant QR Pairing</h2>
            <button id="refresh-qr-btn" class="btn-sm" type="button">New QR</button>
          </div>
          <div id="qr-box" class="qr-box">
            <span class="muted" style="color:#475569;">Generating QR...</span>
          </div>
          <div id="qr-uri" class="uri-box">...</div>
          <div class="row">
            <button id="copy-uri-btn" type="button" style="flex:1;">Copy Fallback URI</button>
            <button id="pair-qr-btn" class="btn-primary" type="button" style="flex:1;">Pair via QR</button>
          </div>
          <div id="qr-banner" class="banner"></div>
          <ol class="steps">
            <li>Open <strong>Madhumangal &rarr; Settings &rarr; Pair with PC</strong> on your phone.</li>
            <li>Scan the QR code above (or enter the 6-digit code shown on your phone).</li>
            <li>Approve the matching SAS code on your phone to save the trusted token.</li>
          </ol>
        </section>
      </div>
    </div>
  </div>

  <script>
    const state = { qr: null, phones: [] };

    function esc(s) {
      return String(s ?? "").replace(/[&<>"']/g, c => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
      }[c]));
    }

    function showBanner(id, kind, msg) {
      const el = document.getElementById(id);
      el.className = "banner show " + kind;
      el.textContent = msg;
    }

    async function api(path, opts = {}) {
      const res = await fetch(path, {
        headers: { "Content-Type": "application/json" },
        ...opts
      });
      const data = await res.json();
      if (!res.ok || data.ok === false) {
        throw new Error(data.error || ("Request failed (" + res.status + ")"));
      }
      return data;
    }

    async function loadStatus() {
      try {
        const st = await api("/api/status");
        document.getElementById("pc-name").textContent = st.pc_name || "PC";
        document.getElementById("pc-id").textContent = st.pc_id || "-";
        document.getElementById("lan-ip").textContent =
          (st.lan_candidates && st.lan_candidates.length) ? st.lan_candidates.join(", ") : (st.gateway || "none");
      } catch (err) {
        document.getElementById("lan-ip").textContent = "unavailable";
      }
    }

    async function loadQr() {
      try {
        const qr = await api("/api/qr?refresh=1");
        state.qr = qr;
        document.getElementById("qr-box").innerHTML = qr.svg;
        document.getElementById("qr-uri").textContent = qr.uri;
      } catch (err) {
        showBanner("qr-banner", "err", err.message);
      }
    }

    async function scanPhones() {
      const btn = document.getElementById("scan-btn");
      const list = document.getElementById("scan-list");
      btn.disabled = true;
      btn.textContent = "Scanning...";
      try {
        const res = await api("/api/scan");
        state.phones = res.phones || [];
        if (!state.phones.length) {
          list.innerHTML = '<div class="muted">No phones found on LAN /24. Open <strong>Pair with PC</strong> on your phone and click Scan Network.</div>';
          return;
        }
        list.innerHTML = state.phones.map(p => `
          <div class="item">
            <div class="item-main">
              <span class="dot ok"></span>
              <div>
                <div class="item-name">${esc(p.phone_name)}</div>
                <div class="item-sub">${esc(p.host)}:${esc(p.port)} &bull; ${esc(p.latency_ms)} ms</div>
              </div>
            </div>
            <div class="item-actions">
              <button class="btn-sm" type="button" onclick="useHost('${esc(p.host)}')">Use IP</button>
              <button class="btn-sm btn-primary" type="button" onclick="pairQrHost('${esc(p.host)}')">Pair QR</button>
            </div>
          </div>
        `).join("");
        const hostInput = document.getElementById("host-input");
        if (!hostInput.value.trim()) hostInput.value = state.phones[0].host;
      } catch (err) {
        list.innerHTML = `<div class="muted">${esc(err.message)}</div>`;
      } finally {
        btn.disabled = false;
        btn.textContent = "Scan Network";
      }
    }

    async function loadDevices(checkHealth = false) {
      const list = document.getElementById("devices-list");
      try {
        const res = await api("/api/devices" + (checkHealth ? "?check=1" : ""));
        const devices = res.devices || [];
        if (!devices.length) {
          list.innerHTML = '<div class="muted">No paired phones yet. Pair using the 6-digit code or QR code.</div>';
          return;
        }
        list.innerHTML = devices.map(d => {
          const dotCls = d.healthy === true ? "ok" : (d.healthy === false ? "bad" : "");
          const hostTxt = d.last_host ? `${d.last_host}:${d.last_port || 9933}` : "IP not recorded";
          const healthTxt = d.health_message ? ` &bull; ${esc(d.health_message)}` : "";
          return `
            <div class="item">
              <div class="item-main">
                <span class="dot ${dotCls}" id="dot-${esc(d.phone_id)}"></span>
                <div>
                  <div class="item-name">${esc(d.phone_name)}${d.active ? '<span class="badge">Active</span>' : ''}</div>
                  <div class="item-sub">${esc(d.phone_id)} &bull; ${esc(hostTxt)}${healthTxt}</div>
                </div>
              </div>
              <div class="item-actions">
                <button class="btn-sm" type="button" onclick="pingDevice('${esc(d.phone_id)}', '${esc(d.last_host || '')}')">Ping / Reconnect</button>
                <button class="btn-sm" type="button" onclick="removeDevice('${esc(d.phone_id)}')">Remove</button>
              </div>
            </div>
          `;
        }).join("");
      } catch (err) {
        list.innerHTML = `<div class="muted">${esc(err.message)}</div>`;
      }
    }

    window.useHost = function(host) {
      document.getElementById("host-input").value = host;
      showBanner("pair-banner", "info", "Selected phone IP " + host + ". Enter your 6-digit code and click Pair.");
    };

    window.pairQrHost = async function(host) {
      document.getElementById("host-input").value = host;
      await pairViaQr(host);
    };

    window.pingDevice = async function(phoneId, lastHost) {
      const host = lastHost || document.getElementById("host-input").value.trim();
      try {
        const res = await api("/api/devices", {
          method: "POST",
          body: JSON.stringify({ action: "ping", phone_id: phoneId, host })
        });
        showBanner("pair-banner", res.healthy ? "ok" : "err",
          (res.phone_name || phoneId) + ": " + res.message);
        await loadDevices(false);
        const dot = document.getElementById("dot-" + phoneId);
        if (dot) dot.className = "dot " + (res.healthy ? "ok" : "bad");
      } catch (err) {
        showBanner("pair-banner", "err", err.message);
      }
    };

    window.removeDevice = async function(phoneId) {
      try {
        await api("/api/devices", {
          method: "POST",
          body: JSON.stringify({ action: "remove", phone_id: phoneId })
        });
        await loadDevices(false);
      } catch (err) {
        showBanner("pair-banner", "err", err.message);
      }
    };

    async function pairViaCode() {
      const btn = document.getElementById("pair-btn");
      const code = document.getElementById("code-input").value.trim();
      const host = document.getElementById("host-input").value.trim();
      btn.disabled = true;
      btn.textContent = "Pairing...";
      showBanner("pair-banner", "info", "Contacting phone... Approve the pairing prompt on your phone if asked.");
      try {
        const res = await api("/api/pair", {
          method: "POST",
          body: JSON.stringify({ mode: "code", code, host: host || null })
        });
        showBanner("pair-banner", "ok", res.message || "Paired successfully!");
        document.getElementById("code-input").value = "";
        await loadDevices(false);
      } catch (err) {
        showBanner("pair-banner", "err", err.message);
      } finally {
        btn.disabled = false;
        btn.textContent = "Pair";
      }
    }

    async function pairViaQr(explicitHost = null) {
      const btn = document.getElementById("pair-qr-btn");
      const host = explicitHost || document.getElementById("host-input").value.trim() || (state.phones[0] && state.phones[0].host) || "";
      if (!state.qr) await loadQr();
      btn.disabled = true;
      btn.textContent = "Waiting...";
      showBanner("qr-banner", "info", "Waiting for phone to scan & approve QR...");
      try {
        const res = await api("/api/pair", {
          method: "POST",
          body: JSON.stringify({
            mode: "qr",
            host: host || null,
            qr_secret: state.qr.qr_secret,
            pc_nonce: state.qr.pc_nonce
          })
        });
        showBanner("qr-banner", "ok", res.message || "QR pairing complete!");
        await loadDevices(false);
      } catch (err) {
        showBanner("qr-banner", "err", err.message);
      } finally {
        btn.disabled = false;
        btn.textContent = "Pair via QR";
      }
    }

    document.getElementById("pair-btn").addEventListener("click", pairViaCode);
    document.getElementById("code-input").addEventListener("keydown", e => {
      if (e.key === "Enter") pairViaCode();
    });
    document.getElementById("scan-btn").addEventListener("click", scanPhones);
    document.getElementById("refresh-devices-btn").addEventListener("click", () => loadDevices(true));
    document.getElementById("refresh-qr-btn").addEventListener("click", loadQr);
    document.getElementById("pair-qr-btn").addEventListener("click", () => pairViaQr());
    document.getElementById("copy-uri-btn").addEventListener("click", async () => {
      if (!state.qr) return;
      try {
        await navigator.clipboard.writeText(state.qr.uri);
        showBanner("qr-banner", "ok", "Fallback URI copied to clipboard.");
      } catch {
        showBanner("qr-banner", "info", "Select and copy the URI text above.");
      }
    });

    loadStatus();
    loadQr();
    loadDevices(false);
    scanPhones();
  </script>
</body>
</html>
"""
