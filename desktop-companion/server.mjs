import crypto from "node:crypto";
import dgram from "node:dgram";
import fs from "node:fs";
import fsp from "node:fs/promises";
import http from "node:http";
import net from "node:net";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

export const DEFAULT_PEER_PORT = 53317;
export const DEFAULT_DISCOVERY_PORT = 53318;
export const DEFAULT_UI_PORT = 53319;
const MAX_FRAME_BYTES = 4 * 1024 * 1024;
const HTTP_PREFIXES = ["GET ", "POST", "PUT ", "HEAD", "OPTI"];

export function detectDeviceType(platform = os.platform()) {
  if (platform === "win32") return "WINDOWS";
  if (platform === "darwin") return "MACOS";
  return "DESKTOP";
}

export function sanitizeFilename(rawName) {
  const base = path.basename(String(rawName || "file").replace(/\\/g, "/"));
  const cleaned = base
    .replace(/[\x00-\x1F<>:"/\\|?*]/g, "_")
    .replace(/^\.+/, "")
    .trim();
  return cleaned.length > 0 ? cleaned.slice(0, 180) : "file";
}

export async function resolveUniquePath(directory, rawName) {
  await fsp.mkdir(directory, { recursive: true });
  const safeName = sanitizeFilename(rawName);
  const ext = path.extname(safeName);
  const stem = ext ? safeName.slice(0, -ext.length) : safeName;
  let candidate = path.join(directory, safeName);
  let counter = 1;
  while (fs.existsSync(candidate)) {
    candidate = path.join(directory, `${stem} (${counter})${ext}`);
    counter += 1;
  }
  return candidate;
}

export function encodeFrame(payload) {
  const json = typeof payload === "string" ? payload : JSON.stringify(payload);
  const body = Buffer.from(json, "utf8");
  if (body.length === 0 || body.length > MAX_FRAME_BYTES) {
    throw new RangeError(`Frame length ${body.length} outside allowed bounds (1..${MAX_FRAME_BYTES})`);
  }
  const header = Buffer.allocUnsafe(4);
  header.writeInt32BE(body.length, 0);
  return Buffer.concat([header, body]);
}

/**
 * Buffered binary reader for sockets so mixed header-frame + raw binary streams
 * never drop or misalign bytes across TCP packet boundaries.
 */
export class SocketByteReader {
  constructor(socket, initialBuffer = null) {
    this.socket = socket;
    this.chunks = initialBuffer && initialBuffer.length > 0 ? [initialBuffer] : [];
    this.bufferedBytes = initialBuffer ? initialBuffer.length : 0;
    this.ended = false;
    this.error = null;
    this.waiter = null;

    this.onData = (chunk) => {
      this.chunks.push(chunk);
      this.bufferedBytes += chunk.length;
      this.#wake();
    };
    this.onEnd = () => {
      this.ended = true;
      this.#wake();
    };
    this.onError = (err) => {
      this.error = err;
      this.#wake();
    };

    socket.on("data", this.onData);
    socket.on("end", this.onEnd);
    socket.on("error", this.onError);
  }

  detach() {
    this.socket.off("data", this.onData);
    this.socket.off("end", this.onEnd);
    this.socket.off("error", this.onError);
  }

  #wake() {
    if (this.waiter) {
      const resolve = this.waiter;
      this.waiter = null;
      resolve();
    }
  }

  async #waitMore() {
    if (this.error) throw this.error;
    if (this.ended) throw new Error("Unexpected end of stream");
    await new Promise((resolve) => {
      this.waiter = resolve;
    });
    if (this.error) throw this.error;
  }

  async readExact(length) {
    if (length === 0) return Buffer.alloc(0);
    while (this.bufferedBytes < length) {
      if (this.error) throw this.error;
      if (this.ended) throw new Error(`EOF with ${this.bufferedBytes}/${length} bytes buffered`);
      await this.#waitMore();
    }
    const out = Buffer.allocUnsafe(length);
    let offset = 0;
    while (offset < length) {
      const head = this.chunks[0];
      const take = Math.min(head.length, length - offset);
      head.copy(out, offset, 0, take);
      offset += take;
      this.bufferedBytes -= take;
      if (take === head.length) {
        this.chunks.shift();
      } else {
        this.chunks[0] = head.subarray(take);
      }
    }
    return out;
  }

  async streamExactTo(writable, totalBytes, hash = null) {
    let remaining = totalBytes;
    while (remaining > 0) {
      if (this.bufferedBytes === 0) {
        await this.#waitMore();
      }
      const head = this.chunks[0];
      const take = Math.min(head.length, remaining);
      const slice = take === head.length ? this.chunks.shift() : head.subarray(0, take);
      if (take < head.length) {
        this.chunks[0] = head.subarray(take);
      }
      this.bufferedBytes -= take;
      remaining -= take;
      if (hash) hash.update(slice);
      if (!writable.write(slice)) {
        await new Promise((resolve, reject) => {
          const onDrain = () => {
            writable.off("error", onErr);
            resolve();
          };
          const onErr = (err) => {
            writable.off("drain", onDrain);
            reject(err);
          };
          writable.once("drain", onDrain);
          writable.once("error", onErr);
        });
      }
    }
  }

  async readFrame() {
    const header = await this.readExact(4);
    const len = header.readInt32BE(0);
    if (len <= 0 || len > MAX_FRAME_BYTES) {
      throw new Error(`Invalid MyShare frame length: ${len}`);
    }
    const body = await this.readExact(len);
    return JSON.parse(body.toString("utf8"));
  }
}

export function getLanAddresses() {
  const ifaces = os.networkInterfaces();
  const addresses = [];
  for (const [name, entries] of Object.entries(ifaces)) {
    if (!entries) continue;
    for (const entry of entries) {
      if (entry.family === "IPv4" && !entry.internal) {
        addresses.push({ interface: name, address: entry.address, netmask: entry.netmask });
      }
    }
  }
  return addresses;
}

function getBroadcastAddresses() {
  const result = new Set(["255.255.255.255"]);
  for (const iface of getLanAddresses()) {
    const ipParts = iface.address.split(".").map(Number);
    const maskParts = (iface.netmask || "255.255.255.0").split(".").map(Number);
    if (ipParts.length === 4 && maskParts.length === 4) {
      const bcast = ipParts.map((part, idx) => (part | (~maskParts[idx] & 255)) & 255).join(".");
      result.add(bcast);
    }
  }
  return [...result];
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body),
    "Cache-Control": "no-store"
  });
  res.end(body);
}

async function readHttpJsonBody(req, maxBytes = 1024 * 1024) {
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    total += chunk.length;
    if (total > maxBytes) {
      throw new Error("Request body too large");
    }
    chunks.push(chunk);
  }
  const text = Buffer.concat(chunks).toString("utf8");
  return text ? JSON.parse(text) : {};
}

function classifyMime(fileName) {
  const ext = path.extname(fileName).toLowerCase();
  if ([".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic"].includes(ext)) return "PHOTO";
  if ([".mp4", ".mov", ".mkv", ".webm", ".avi"].includes(ext)) return "VIDEO";
  if ([".mp3", ".wav", ".m4a", ".flac", ".aac", ".ogg"].includes(ext)) return "AUDIO";
  if ([".apk"].includes(ext)) return "APK";
  if ([".zip", ".tar", ".gz", ".7z", ".rar"].includes(ext)) return "ARCHIVE";
  return "DOCUMENT";
}

function escapeHtml(text) {
  return String(text)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function renderLanBrowserPage(deviceName, shortCode, deviceType) {
  const safeName = escapeHtml(deviceName);
  const safeCode = escapeHtml(shortCode);
  const safeType = escapeHtml(deviceType);
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <meta name="apple-mobile-web-app-capable" content="yes" />
  <meta name="apple-mobile-web-app-status-bar-style" content="black-translucent" />
  <meta name="apple-mobile-web-app-title" content="MyShare" />
  <title>MyShare • ${safeName}</title>
  <style>
    :root { --bg:#08100E; --surface:#111C19; --border:#243530; --text:#E7F5F0; --muted:#9BB4AC; --accent:#2CEAA3; --accentText:#042419; }
    * { box-sizing:border-box; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; }
    body { margin:0; background:var(--bg); color:var(--text); min-height:100vh; display:flex; justify-content:center; padding:20px; }
    main { width:100%; max-width:560px; display:flex; flex-direction:column; gap:16px; }
    .card { background:var(--surface); border:1px solid var(--border); border-radius:20px; padding:18px; }
    .pill { display:inline-flex; align-items:center; gap:8px; padding:6px 12px; border-radius:999px; background:#142822; color:var(--accent); font-size:12px; font-weight:700; letter-spacing:.03em; }
    h1 { margin:10px 0 4px; font-size:24px; }
    p { margin:0; color:var(--muted); font-size:14px; line-height:1.45; }
    .drop { border:2px dashed var(--border); border-radius:16px; padding:24px 16px; text-align:center; cursor:pointer; margin-top:12px; }
    .drop:hover { border-color:var(--accent); }
    button { width:100%; border:0; border-radius:14px; padding:13px 16px; background:var(--accent); color:var(--accentText); font-weight:700; font-size:15px; cursor:pointer; margin-top:12px; }
    button:disabled { opacity:.45; cursor:not-allowed; }
    .file-row { display:flex; justify-content:space-between; align-items:center; gap:12px; padding:10px 0; border-bottom:1px solid var(--border); }
    .file-row:last-child { border-bottom:0; }
    .dl { color:var(--accent); text-decoration:none; font-weight:700; font-size:13px; white-space:nowrap; }
    .status { font-size:13px; color:var(--accent); margin-top:10px; min-height:18px; }
  </style>
</head>
<body>
  <main>
    <section class="card">
      <div class="pill">${safeType} • #${safeCode} • LOCAL WIFI</div>
      <h1>${safeName}</h1>
      <p>Send files straight to this computer or download staged files from any phone (Android, iOS) or browser with zero app install.</p>
    </section>

    <section class="card">
      <h2 style="margin:0 0 6px;font-size:17px;">Send files to ${safeName}</h2>
      <p>Files save into the computer's Downloads/MyShare folder.</p>
      <label class="drop">
        <input id="picker" type="file" multiple hidden />
        <strong id="pickLabel">Tap to choose photos, videos, or documents</strong>
      </label>
      <button id="sendBtn" disabled>Send to Computer</button>
      <div id="status" class="status"></div>
    </section>

    <section class="card">
      <h2 style="margin:0 0 8px;font-size:17px;">Download from ${safeName}</h2>
      <div id="sharedList"><p>Checking staged files...</p></div>
    </section>
  </main>

  <script>
    const picker = document.getElementById("picker");
    const pickLabel = document.getElementById("pickLabel");
    const sendBtn = document.getElementById("sendBtn");
    const statusEl = document.getElementById("status");
    const sharedList = document.getElementById("sharedList");
    let selectedFiles = [];

    function fmtBytes(bytes) {
      if (bytes < 1024) return bytes + " B";
      if (bytes < 1048576) return (bytes / 1024).toFixed(1) + " KB";
      if (bytes < 1073741824) return (bytes / 1048576).toFixed(1) + " MB";
      return (bytes / 1073741824).toFixed(2) + " GB";
    }

    picker.addEventListener("change", () => {
      selectedFiles = Array.from(picker.files || []);
      sendBtn.disabled = selectedFiles.length === 0;
      pickLabel.textContent = selectedFiles.length
        ? selectedFiles.length + " file(s) ready (" + fmtBytes(selectedFiles.reduce((a, f) => a + f.size, 0)) + ")"
        : "Tap to choose photos, videos, or documents";
    });

    sendBtn.addEventListener("click", async () => {
      if (!selectedFiles.length) return;
      sendBtn.disabled = true;
      try {
        statusEl.textContent = "Handshaking...";
        const offerRes = await fetch("/api/offer", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            senderName: navigator.platform || "Browser Device",
            deviceType: /iPhone|iPad/i.test(navigator.userAgent) ? "IPHONE" : "BROWSER",
            files: selectedFiles.map((f, idx) => ({
              fileId: "web_" + idx,
              name: f.name,
              sizeBytes: f.size,
              mimeType: f.type || "application/octet-stream"
            }))
          })
        });
        const offer = await offerRes.json();
        if (!offer.accepted) {
          statusEl.textContent = offer.reason || "Transfer rejected";
          return;
        }
        for (let i = 0; i < selectedFiles.length; i++) {
          const f = selectedFiles[i];
          statusEl.textContent = "Uploading " + (i + 1) + "/" + selectedFiles.length + ": " + f.name;
          const upRes = await fetch(
            "/api/upload?sessionId=" + encodeURIComponent(offer.sessionId) +
            "&token=" + encodeURIComponent(offer.sessionToken) +
            "&fileId=" + encodeURIComponent("web_" + i),
            {
              method: "POST",
              headers: { "Content-Type": "application/octet-stream" },
              body: f
            }
          );
          const up = await upRes.json();
          if (!up.ok) throw new Error(up.error || ("Upload failed for " + f.name));
        }
        statusEl.textContent = "All " + selectedFiles.length + " file(s) delivered!";
        picker.value = "";
        selectedFiles = [];
        pickLabel.textContent = "Tap to choose photos, videos, or documents";
      } catch (err) {
        statusEl.textContent = err.message || String(err);
      } finally {
        sendBtn.disabled = selectedFiles.length === 0;
      }
    });

    async function loadShared() {
      try {
        const res = await fetch("/api/shared");
        const data = await res.json();
        if (!data.files || !data.files.length) {
          sharedList.innerHTML = "<p>No files are currently staged on the desktop companion.</p>";
          return;
        }
        sharedList.innerHTML = "";
        for (const f of data.files) {
          const row = document.createElement("div");
          row.className = "file-row";
          const meta = document.createElement("div");
          meta.innerHTML = "<div><strong>" + f.name.replace(/</g, "&lt;") + "</strong></div><div style='color:var(--muted);font-size:12px'>" + fmtBytes(f.sizeBytes) + "</div>";
          const a = document.createElement("a");
          a.className = "dl";
          a.textContent = "Download";
          a.href = "/api/download?id=" + encodeURIComponent(f.id) + "&token=" + encodeURIComponent(data.token);
          row.appendChild(meta);
          row.appendChild(a);
          sharedList.appendChild(row);
        }
      } catch {
        sharedList.innerHTML = "<p>Could not load staged files.</p>";
      }
    }

    loadShared();
    setInterval(loadShared, 4000);
  </script>
</body>
</html>`;
}

function renderDesktopControlUi(deviceName, shortCode, deviceType, peerPort, downloadsDir) {
  const safeName = escapeHtml(deviceName);
  const safeCode = escapeHtml(shortCode);
  const safeType = escapeHtml(deviceType);
  const safeDir = escapeHtml(downloadsDir);
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <meta name="apple-mobile-web-app-capable" content="yes" />
  <meta name="apple-mobile-web-app-status-bar-style" content="black-translucent" />
  <meta name="apple-mobile-web-app-title" content="MyShare" />
  <title>MyShare Companion • ${safeName}</title>
  <style>
    :root { --bg:#08100E; --surface:#111C19; --border:#243530; --text:#E7F5F0; --muted:#9BB4AC; --accent:#2CEAA3; --accentText:#042419; }
    * { box-sizing:border-box; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; }
    body { margin:0; background:var(--bg); color:var(--text); padding:24px; }
    .wrap { max-width:960px; margin:0 auto; display:grid; grid-template-columns:repeat(auto-fit,minmax(300px,1fr)); gap:18px; }
    .full { grid-column:1 / -1; }
    .card { background:var(--surface); border:1px solid var(--border); border-radius:20px; padding:20px; }
    .badge { display:inline-flex; gap:8px; padding:6px 12px; border-radius:999px; background:#142822; color:var(--accent); font-size:12px; font-weight:700; }
    h1 { margin:10px 0 4px; font-size:26px; }
    h2 { margin:0 0 10px; font-size:17px; }
    p { margin:0; color:var(--muted); font-size:14px; line-height:1.45; }
    .peer { display:flex; justify-content:space-between; align-items:center; padding:12px; border:1px solid var(--border); border-radius:14px; margin-top:10px; }
    .peer.selected { border-color:var(--accent); background:#13251F; }
    .btn { border:0; border-radius:12px; padding:10px 14px; background:var(--accent); color:var(--accentText); font-weight:700; cursor:pointer; }
    .btn.secondary { background:#182924; color:var(--text); border:1px solid var(--border); }
    .btn:disabled { opacity:.45; cursor:not-allowed; }
    input[type="text"] { width:100%; padding:10px 12px; border-radius:10px; border:1px solid var(--border); background:#0B1512; color:var(--text); margin-top:8px; }
    .row { display:flex; gap:8px; margin-top:10px; align-items:center; flex-wrap:wrap; }
    .mono { font-family:ui-monospace,SFMono-Regular,Consolas,monospace; font-size:13px; color:var(--accent); }
    .log { margin-top:10px; font-size:13px; color:var(--accent); min-height:20px; }
  </style>
</head>
<body>
  <div class="wrap">
    <section class="card full">
      <div class="badge">${safeType} COMPANION • #${safeCode} • PORT ${peerPort}</div>
      <h1>MyShare Desktop Companion (${safeName})</h1>
      <p>Discovers Android, Windows, and macOS MyShare devices automatically on LAN. Received files save to <span class="mono">${safeDir}</span>.</p>
      <div id="urls" class="row" style="margin-top:12px;"></div>
    </section>

    <section class="card">
      <h2>Nearby MyShare Devices</h2>
      <p>Android phones and computers running MyShare appear here automatically, or add a manual IP below.</p>
      <div id="peers"></div>
      <div class="row">
        <input id="manualIp" type="text" placeholder="Manual peer IP (e.g. 192.168.1.8)" />
        <button id="probeBtn" class="btn secondary">Probe IP</button>
      </div>
    </section>

    <section class="card">
      <h2>Send Files to Selected Device</h2>
      <p id="targetLabel">Select a nearby device or probe a manual IP first.</p>
      <div class="row">
        <input id="sendFilesInput" type="file" multiple />
      </div>
      <div class="row">
        <button id="sendPeerBtn" class="btn" disabled>Send via Native TCP (${peerPort})</button>
      </div>
      <div id="sendLog" class="log"></div>
    </section>

    <section class="card">
      <h2>Stage Files for iPhone / Browser</h2>
      <p>Share files over HTTP so iOS Safari, Android, Windows, or macOS browsers can download from the Browser Link.</p>
      <div class="row">
        <input id="stageInput" type="file" multiple />
      </div>
      <div class="row">
        <button id="stageBtn" class="btn">Stage for Download</button>
        <button id="clearStageBtn" class="btn secondary">Clear Staged</button>
      </div>
      <div id="stagedList" style="margin-top:10px;"></div>
    </section>

    <section class="card">
      <h2>Recent Received Files</h2>
      <p>Files delivered from Android, iOS, Windows, or macOS into your local Downloads/MyShare folder.</p>
      <div id="receivedList" style="margin-top:10px;"></div>
    </section>
  </div>

  <script>
    let selectedPeer = null;
    const peersEl = document.getElementById("peers");
    const targetLabel = document.getElementById("targetLabel");
    const sendBtn = document.getElementById("sendPeerBtn");
    const sendInput = document.getElementById("sendFilesInput");
    const sendLog = document.getElementById("sendLog");
    const stageInput = document.getElementById("stageInput");
    const stagedList = document.getElementById("stagedList");
    const receivedList = document.getElementById("receivedList");
    const urlsEl = document.getElementById("urls");

    function updateSendReady() {
      sendBtn.disabled = !selectedPeer || !sendInput.files || sendInput.files.length === 0;
    }

    sendInput.addEventListener("change", updateSendReady);

    async function refreshState() {
      const res = await fetch("/api/local/state");
      const data = await res.json();

      urlsEl.innerHTML = data.lanUrls.length
        ? data.lanUrls.map(u => "<span class='badge'>iOS / Browser Link: " + u + "</span>").join(" ")
        : "<span class='badge'>No non-loopback LAN IPv4 detected</span>";

      peersEl.innerHTML = "";
      if (!data.peers.length) {
        peersEl.innerHTML = "<p style='margin-top:10px'>Listening on UDP 53318... Open Receive or Send on your phone.</p>";
      } else {
        for (const p of data.peers) {
          const div = document.createElement("div");
          const isSel = selectedPeer && selectedPeer.host === p.host && selectedPeer.port === p.port;
          div.className = "peer" + (isSel ? " selected" : "");
          div.innerHTML =
            "<div><strong>" + p.name.replace(/</g, "&lt;") + "</strong> <span style='color:var(--muted);font-size:12px'>(" + p.deviceType + " • #" + p.shortCode + ")</span><div class='mono'>" + p.host + ":" + p.port + "</div></div>";
          const btn = document.createElement("button");
          btn.className = "btn secondary";
          btn.textContent = isSel ? "Selected" : "Select";
          btn.onclick = () => {
            selectedPeer = p;
            targetLabel.textContent = "Target: " + p.name + " (" + p.host + ":" + p.port + ")";
            updateSendReady();
            refreshState();
          };
          div.appendChild(btn);
          peersEl.appendChild(div);
        }
      }

      stagedList.innerHTML = data.staged.length
        ? data.staged.map(f => "<div style='margin-top:6px;font-size:13px'>" + f.name.replace(/</g, "&lt;") + " (" + f.sizeBytes + " B)</div>").join("")
        : "<p>No files staged yet.</p>";

      receivedList.innerHTML = data.received.length
        ? data.received.map(f => "<div style='margin-top:6px;font-size:13px'>" + f.name.replace(/</g, "&lt;") + " (" + f.sizeBytes + " B)</div>").join("")
        : "<p>No files received yet in this session.</p>";
    }

    document.getElementById("probeBtn").onclick = async () => {
      const host = document.getElementById("manualIp").value.trim();
      if (!host) return;
      sendLog.textContent = "Probing " + host + "...";
      const res = await fetch("/api/local/probe", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ host, port: ${peerPort} })
      });
      const out = await res.json();
      if (out.ok) {
        selectedPeer = out.peer;
        targetLabel.textContent = "Target: " + out.peer.name + " (" + out.peer.host + ":" + out.peer.port + ")";
        sendLog.textContent = "Connected to " + out.peer.name + " (#" + out.peer.shortCode + ")";
        updateSendReady();
        refreshState();
      } else {
        sendLog.textContent = out.error || "Probe failed";
      }
    };

    sendBtn.onclick = async () => {
      if (!selectedPeer || !sendInput.files.length) return;
      sendBtn.disabled = true;
      const files = Array.from(sendInput.files);
      const batchId = crypto.randomUUID ? crypto.randomUUID() : String(Date.now());
      try {
        for (let i = 0; i < files.length; i++) {
          const f = files[i];
          sendLog.textContent = "Preparing " + (i + 1) + "/" + files.length + ": " + f.name;
          const up = await fetch(
            "/api/local/upload-temp?batchId=" + encodeURIComponent(batchId) +
            "&name=" + encodeURIComponent(f.name) +
            "&mime=" + encodeURIComponent(f.type || "application/octet-stream"),
            { method: "POST", body: f }
          );
          const upJson = await up.json();
          if (!upJson.ok) throw new Error(upJson.error || "Staging upload failed");
        }
        sendLog.textContent = "Streaming to " + selectedPeer.name + "...";
        const res = await fetch("/api/local/send-batch", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ host: selectedPeer.host, port: selectedPeer.port, batchId })
        });
        const out = await res.json();
        sendLog.textContent = out.ok
          ? "Delivered " + files.length + " file(s) to " + selectedPeer.name + "!"
          : (out.error || "Send failed");
        if (out.ok) sendInput.value = "";
      } catch (err) {
        sendLog.textContent = err.message || String(err);
      } finally {
        updateSendReady();
      }
    };

    document.getElementById("stageBtn").onclick = async () => {
      const files = Array.from(stageInput.files || []);
      if (!files.length) return;
      for (const f of files) {
        await fetch(
          "/api/local/stage-raw?name=" + encodeURIComponent(f.name) +
          "&mime=" + encodeURIComponent(f.type || "application/octet-stream"),
          { method: "POST", body: f }
        );
      }
      stageInput.value = "";
      refreshState();
    };

    document.getElementById("clearStageBtn").onclick = async () => {
      await fetch("/api/local/stage/clear", { method: "POST" });
      refreshState();
    };

    refreshState();
    setInterval(refreshState, 2500);
  </script>
</body>
</html>`;
}

/**
 * Probes a MyShare peer on TCP `port` using the exact JSON `probe` frame.
 */
export async function probePeer(host, port = DEFAULT_PEER_PORT, timeoutMs = 4500) {
  return new Promise((resolve, reject) => {
    const socket = net.createConnection({ host, port });
    const timer = setTimeout(() => {
      socket.destroy();
      reject(new Error(`Timeout probing ${host}:${port}`));
    }, timeoutMs);

    socket.once("error", (err) => {
      clearTimeout(timer);
      reject(err);
    });

    socket.once("connect", async () => {
      const reader = new SocketByteReader(socket);
      try {
        socket.write(encodeFrame({ type: "probe" }));
        const reply = await reader.readFrame();
        clearTimeout(timer);
        reader.detach();
        socket.end();
        if (!reply?.ok) {
          reject(new Error(reply?.error || "Peer probe rejected"));
          return;
        }
        resolve({
          deviceId: reply.deviceId || host,
          name: reply.name || host,
          shortCode: reply.shortCode || "000",
          deviceType: reply.deviceType || "PHONE",
          host,
          port,
          tlsSupported: Boolean(reply.tls),
          fingerprint: reply.fp || ""
        });
      } catch (err) {
        clearTimeout(timer);
        reader.detach();
        socket.destroy();
        reject(err);
      }
    });
  });
}

async function hashFileSha256(filePath) {
  const hash = crypto.createHash("sha256");
  for await (const chunk of fs.createReadStream(filePath)) {
    hash.update(chunk);
  }
  return hash.digest("hex");
}

async function streamFileToSocket(filePath, socket) {
  await new Promise((resolve, reject) => {
    const stream = fs.createReadStream(filePath);
    stream.on("error", reject);
    stream.on("data", (chunk) => {
      if (!socket.write(chunk)) {
        stream.pause();
        socket.once("drain", () => stream.resume());
      }
    });
    stream.on("end", resolve);
  });
}

/**
 * Sends a list of `{ name, mimeType, filePath | buffer }` items to a MyShare peer
 * over the native Binary TCP protocol (`offer` -> `accepted` -> raw bytes -> SHA-256 `ok` ack).
 */
export async function sendFilesToPeer({
  host,
  port = DEFAULT_PEER_PORT,
  senderName = os.hostname(),
  senderDeviceId = "desktop",
  senderDeviceType = detectDeviceType(),
  files = []
}) {
  if (!files.length) throw new Error("No files supplied");

  const prepared = [];
  for (let i = 0; i < files.length; i++) {
    const entry = files[i];
    if (entry.buffer) {
      const sha256 = crypto.createHash("sha256").update(entry.buffer).digest("hex");
      prepared.push({
        fileId: entry.fileId || `f_${i + 1}`,
        name: sanitizeFilename(entry.name),
        sizeBytes: entry.buffer.length,
        mimeType: entry.mimeType || "application/octet-stream",
        sha256,
        buffer: entry.buffer,
        filePath: null
      });
    } else {
      const stat = await fsp.stat(entry.filePath);
      const sha256 = await hashFileSha256(entry.filePath);
      prepared.push({
        fileId: entry.fileId || `f_${i + 1}`,
        name: sanitizeFilename(entry.name),
        sizeBytes: stat.size,
        mimeType: entry.mimeType || "application/octet-stream",
        sha256,
        buffer: null,
        filePath: entry.filePath
      });
    }
  }

  const totalBytes = prepared.reduce((sum, f) => sum + f.sizeBytes, 0);
  const sessionId = crypto.randomUUID();
  const sessionToken = crypto.randomBytes(16).toString("hex");

  return new Promise((resolve, reject) => {
    const socket = net.createConnection({ host, port });
    socket.once("error", reject);
    socket.once("connect", async () => {
      const reader = new SocketByteReader(socket);
      try {
        socket.write(
          encodeFrame({
            type: "offer",
            sessionId,
            sessionToken,
            senderName,
            senderDeviceId,
            senderDeviceType,
            tlsVerified: false,
            certFingerprint: "",
            totalBytes,
            files: prepared.map((f) => ({
              fileId: f.fileId,
              name: f.name,
              sizeBytes: f.sizeBytes,
              mimeType: f.mimeType,
              sha256: f.sha256
            }))
          })
        );

        const decision = await reader.readFrame();
        if (!decision.accepted) {
          throw new Error(decision.reason || "Transfer rejected by receiver");
        }

        const results = [];
        for (const f of prepared) {
          if (f.filePath) {
            await streamFileToSocket(f.filePath, socket);
          } else {
            await new Promise((resWrite, rejWrite) => {
              socket.write(f.buffer, (err) => (err ? rejWrite(err) : resWrite()));
            });
          }
          const ack = await reader.readFrame();
          if (!ack.ok) {
            throw new Error(ack.error || `Receiver failed integrity check for ${f.name}`);
          }
          results.push({ name: f.name, sizeBytes: f.sizeBytes, sha256: f.sha256 });
        }

        reader.detach();
        socket.end();
        resolve({ sessionId, totalBytes, files: results });
      } catch (err) {
        reader.detach();
        socket.destroy();
        reject(err);
      }
    });
  });
}

export function createMyShareCompanion(options = {}) {
  const peerPort = options.peerPort ?? DEFAULT_PEER_PORT;
  const discoveryPort = options.discoveryPort ?? DEFAULT_DISCOVERY_PORT;
  const uiPort = options.uiPort ?? DEFAULT_UI_PORT;
  const bindHost = options.bindHost ?? "0.0.0.0";
  const deviceId = options.deviceId ?? crypto.randomUUID();
  const deviceName = options.deviceName ?? os.hostname() ?? "MyShare Desktop";
  const shortCode = options.shortCode ?? String((crypto.randomBytes(2).readUInt16BE(0) % 900) + 100);
  const deviceType = options.deviceType ?? detectDeviceType();
  const downloadsDir = options.downloadsDir ?? path.join(os.homedir(), "Downloads", "MyShare");
  const enableUdp = options.enableUdp !== false;

  const peers = new Map();
  const httpSessions = new Map();
  const stagedFiles = new Map();
  const pendingBatches = new Map();
  const activeSockets = new Set();
  const receivedHistory = [];
  let tempStageDir = null;
  let webToken = crypto.randomBytes(12).toString("hex");
  let actualPeerPort = peerPort;
  let actualUiPort = uiPort;
  let udpSocket = null;
  let broadcastTimer = null;

  const lanHttpServer = http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
      const pathname = url.pathname;

      if (req.method === "GET" && pathname === "/") {
        const html = renderLanBrowserPage(deviceName, shortCode, deviceType);
        res.writeHead(200, {
          "Content-Type": "text/html; charset=utf-8",
          "Content-Length": Buffer.byteLength(html)
        });
        res.end(html);
        return;
      }

      if (req.method === "GET" && pathname === "/api/info") {
        sendJson(res, 200, {
          app: "MyShare",
          deviceName,
          shortCode,
          deviceType,
          sharedCount: stagedFiles.size
        });
        return;
      }

      if (req.method === "GET" && pathname === "/api/shared") {
        const list = [...stagedFiles.values()].map((item) => ({
          id: item.id,
          name: item.name,
          sizeBytes: item.sizeBytes,
          mimeType: item.mimeType,
          category: item.category
        }));
        sendJson(res, 200, { token: webToken, files: list });
        return;
      }

      if (req.method === "GET" && pathname === "/api/download") {
        const id = url.searchParams.get("id") || "";
        const token = url.searchParams.get("token") || "";
        const entry = stagedFiles.get(id);
        if (!entry || token !== webToken) {
          sendJson(res, 403, { error: "Invalid token or file id" });
          return;
        }
        res.writeHead(200, {
          "Content-Type": entry.mimeType || "application/octet-stream",
          "Content-Length": entry.sizeBytes,
          "Content-Disposition": `attachment; filename="${entry.name.replace(/"/g, "_")}"`,
          "Cache-Control": "no-store"
        });
        if (entry.filePath) {
          fs.createReadStream(entry.filePath).pipe(res);
        } else {
          res.end(entry.buffer);
        }
        return;
      }

      if (req.method === "POST" && pathname === "/api/offer") {
        const offer = await readHttpJsonBody(req);
        const files = Array.isArray(offer.files) ? offer.files : [];
        const sessionId = crypto.randomUUID();
        const sessionToken = crypto.randomBytes(16).toString("hex");
        const metaById = new Map();
        for (const f of files) {
          const fid = String(f.id || f.fileId || crypto.randomUUID());
          metaById.set(fid, {
            id: fid,
            name: sanitizeFilename(f.name),
            sizeBytes: Number(f.sizeBytes || 0),
            mimeType: String(f.mimeType || "application/octet-stream")
          });
        }
        httpSessions.set(sessionId, {
          sessionId,
          sessionToken,
          senderName: String(offer.senderName || "Browser Peer"),
          files: metaById,
          createdAt: Date.now()
        });
        sendJson(res, 200, { accepted: true, sessionId, sessionToken });
        return;
      }

      if (req.method === "POST" && pathname === "/api/upload") {
        const sessionId = url.searchParams.get("sessionId") || "";
        const token = url.searchParams.get("token") || "";
        const fileId = url.searchParams.get("fileId") || "";
        const session = httpSessions.get(sessionId);
        if (!session || session.sessionToken !== token) {
          sendJson(res, 403, { ok: false, error: "Unauthorized transfer session" });
          return;
        }
        const meta = session.files.get(fileId);
        if (!meta) {
          sendJson(res, 404, { ok: false, error: "Unknown fileId" });
          return;
        }
        const destPath = await resolveUniquePath(downloadsDir, meta.name);
        const hash = crypto.createHash("sha256");
        let receivedBytes = 0;
        const writeStream = fs.createWriteStream(destPath);
        try {
          for await (const chunk of req) {
            receivedBytes += chunk.length;
            hash.update(chunk);
            if (!writeStream.write(chunk)) {
              await new Promise((resolve, reject) => {
                writeStream.once("drain", resolve);
                writeStream.once("error", reject);
              });
            }
          }
          await new Promise((resolve, reject) => {
            writeStream.end((err) => (err ? reject(err) : resolve()));
          });
        } catch (err) {
          writeStream.destroy();
          await fsp.rm(destPath, { force: true }).catch(() => {});
          throw err;
        }
        const sha256 = hash.digest("hex");
        receivedHistory.unshift({
          name: path.basename(destPath),
          path: destPath,
          sizeBytes: receivedBytes,
          sha256,
          senderName: session.senderName,
          receivedAt: new Date().toISOString()
        });
        if (receivedHistory.length > 50) receivedHistory.pop();
        sendJson(res, 200, { ok: true, sha256, bytes: receivedBytes });
        return;
      }

      sendJson(res, 404, { error: "Not found" });
    } catch (err) {
      sendJson(res, 500, { ok: false, error: err.message || "Internal error" });
    }
  });

  async function handleBinaryPeerSocket(socket, initialChunk) {
    const reader = new SocketByteReader(socket, initialChunk);
    try {
      const frame = await reader.readFrame();
      if (frame.type === "probe") {
        socket.write(
          encodeFrame({
            ok: true,
            deviceId,
            name: deviceName,
            shortCode,
            deviceType,
            tls: false,
            fp: ""
          })
        );
        reader.detach();
        socket.end();
        return;
      }

      if (frame.type === "offer") {
        const files = Array.isArray(frame.files) ? frame.files : [];
        if (!files.length) {
          socket.write(encodeFrame({ accepted: false, reason: "Empty file list" }));
          reader.detach();
          socket.end();
          return;
        }

        socket.write(encodeFrame({ accepted: true }));

        for (const f of files) {
          const expectedSize = Number(f.sizeBytes || 0);
          const expectedSha = String(f.sha256 || "").toLowerCase();
          const destPath = await resolveUniquePath(downloadsDir, f.name);
          const hash = crypto.createHash("sha256");
          const out = fs.createWriteStream(destPath);
          try {
            await reader.streamExactTo(out, expectedSize, hash);
            await new Promise((resolve, reject) => {
              out.end((err) => (err ? reject(err) : resolve()));
            });
          } catch (err) {
            out.destroy();
            await fsp.rm(destPath, { force: true }).catch(() => {});
            socket.write(encodeFrame({ ok: false, error: err.message || "Stream failure" }));
            reader.detach();
            socket.end();
            return;
          }

          const actualSha = hash.digest("hex");
          if (expectedSha && actualSha !== expectedSha) {
            await fsp.rm(destPath, { force: true }).catch(() => {});
            socket.write(
              encodeFrame({
                ok: false,
                error: `SHA-256 mismatch for ${sanitizeFilename(f.name)}`
              })
            );
            reader.detach();
            socket.end();
            return;
          }

          receivedHistory.unshift({
            name: path.basename(destPath),
            path: destPath,
            sizeBytes: expectedSize,
            sha256: actualSha,
            senderName: String(frame.senderName || "MyShare Peer"),
            receivedAt: new Date().toISOString()
          });
          if (receivedHistory.length > 50) receivedHistory.pop();

          socket.write(encodeFrame({ ok: true }));
        }

        reader.detach();
        socket.end();
        return;
      }

      socket.write(encodeFrame({ ok: false, error: "Unsupported message type" }));
      reader.detach();
      socket.end();
    } catch {
      reader.detach();
      socket.destroy();
    }
  }

  // Dual-protocol multiplexer on port 53317: HTTP/1.1 vs Binary JSON-framed TCP
  const dualServer = net.createServer((socket) => {
    activeSockets.add(socket);
    socket.once("close", () => activeSockets.delete(socket));
    socket.once("data", (chunk) => {
      const prefix = chunk.subarray(0, 4).toString("ascii");
      if (HTTP_PREFIXES.includes(prefix)) {
        socket.unshift(chunk);
        lanHttpServer.emit("connection", socket);
      } else {
        handleBinaryPeerSocket(socket, chunk);
      }
    });
  });

  async function writeIncomingRequestToTemp(req, prefixName) {
    if (!tempStageDir) {
      tempStageDir = await fsp.mkdtemp(path.join(os.tmpdir(), "myshare-stage-"));
    }
    const targetPath = path.join(tempStageDir, `${crypto.randomUUID()}-${sanitizeFilename(prefixName)}`);
    const out = fs.createWriteStream(targetPath);
    let sizeBytes = 0;
    try {
      for await (const chunk of req) {
        sizeBytes += chunk.length;
        if (!out.write(chunk)) {
          await new Promise((resolve, reject) => {
            out.once("drain", resolve);
            out.once("error", reject);
          });
        }
      }
      await new Promise((resolve, reject) => out.end((err) => (err ? reject(err) : resolve())));
      return { filePath: targetPath, sizeBytes };
    } catch (err) {
      out.destroy();
      await fsp.rm(targetPath, { force: true }).catch(() => {});
      throw err;
    }
  }

  // Loopback-only Control UI for desktop users (send to Android/PC, stage for iOS/browser)
  const localUiServer = http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url || "/", `http://${req.headers.host || "127.0.0.1"}`);
      if (req.method === "GET" && url.pathname === "/") {
        const html = renderDesktopControlUi(
          deviceName,
          shortCode,
          deviceType,
          actualPeerPort,
          downloadsDir
        );
        res.writeHead(200, {
          "Content-Type": "text/html; charset=utf-8",
          "Content-Length": Buffer.byteLength(html)
        });
        res.end(html);
        return;
      }

      if (req.method === "GET" && url.pathname === "/api/local/state") {
        const now = Date.now();
        for (const [key, peer] of peers.entries()) {
          if (now - peer.lastSeenAt > 15000) peers.delete(key);
        }
        const lanUrls = getLanAddresses().map((a) => `http://${a.address}:${actualPeerPort}`);
        sendJson(res, 200, {
          device: { deviceId, deviceName, shortCode, deviceType, peerPort: actualPeerPort, downloadsDir },
          lanUrls,
          peers: [...peers.values()],
          staged: [...stagedFiles.values()].map((s) => ({
            id: s.id,
            name: s.name,
            sizeBytes: s.sizeBytes,
            mimeType: s.mimeType
          })),
          received: receivedHistory
        });
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/local/probe") {
        const body = await readHttpJsonBody(req);
        const peer = await probePeer(String(body.host || "").trim(), Number(body.port || actualPeerPort));
        peers.set(peer.deviceId, { ...peer, lastSeenAt: Date.now() });
        sendJson(res, 200, { ok: true, peer });
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/local/upload-temp") {
        const batchId = url.searchParams.get("batchId") || crypto.randomUUID();
        const name = sanitizeFilename(url.searchParams.get("name") || "file");
        const mimeType = url.searchParams.get("mime") || "application/octet-stream";
        const { filePath, sizeBytes } = await writeIncomingRequestToTemp(req, name);
        const list = pendingBatches.get(batchId) || [];
        list.push({ name, mimeType, filePath, sizeBytes });
        pendingBatches.set(batchId, list);
        sendJson(res, 200, { ok: true, batchId, sizeBytes });
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/local/send-batch") {
        const body = await readHttpJsonBody(req);
        const batchId = String(body.batchId || "");
        const files = pendingBatches.get(batchId) || [];
        pendingBatches.delete(batchId);
        try {
          const result = await sendFilesToPeer({
            host: String(body.host || "").trim(),
            port: Number(body.port || actualPeerPort),
            senderName: deviceName,
            senderDeviceId: deviceId,
            senderDeviceType: deviceType,
            files
          });
          sendJson(res, 200, { ok: true, result });
        } finally {
          await Promise.all(files.map((f) => fsp.rm(f.filePath, { force: true }).catch(() => {})));
        }
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/local/send") {
        const body = await readHttpJsonBody(req, 64 * 1024 * 1024);
        const host = String(body.host || "").trim();
        const port = Number(body.port || actualPeerPort);
        const files = (Array.isArray(body.files) ? body.files : []).map((f) => ({
          name: f.name,
          mimeType: f.mimeType,
          buffer: f.filePath ? undefined : Buffer.from(String(f.base64 || ""), "base64"),
          filePath: f.filePath
        }));
        const result = await sendFilesToPeer({
          host,
          port,
          senderName: deviceName,
          senderDeviceId: deviceId,
          senderDeviceType: deviceType,
          files
        });
        sendJson(res, 200, { ok: true, result });
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/local/stage-raw") {
        const id = `stage_${crypto.randomUUID()}`;
        const name = sanitizeFilename(url.searchParams.get("name") || "file");
        const mimeType = url.searchParams.get("mime") || "application/octet-stream";
        const { filePath, sizeBytes } = await writeIncomingRequestToTemp(req, name);
        stagedFiles.set(id, {
          id,
          name,
          sizeBytes,
          mimeType,
          category: classifyMime(name),
          buffer: null,
          filePath,
          isTempFile: true
        });
        sendJson(res, 200, { ok: true, id, count: stagedFiles.size });
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/local/stage") {
        const body = await readHttpJsonBody(req, 64 * 1024 * 1024);
        const items = Array.isArray(body.files) ? body.files : [];
        for (const item of items) {
          const id = `stage_${crypto.randomUUID()}`;
          const name = sanitizeFilename(item.name);
          const buffer = item.filePath ? null : Buffer.from(String(item.base64 || ""), "base64");
          const sizeBytes = buffer ? buffer.length : (await fsp.stat(item.filePath)).size;
          stagedFiles.set(id, {
            id,
            name,
            sizeBytes,
            mimeType: item.mimeType || "application/octet-stream",
            category: classifyMime(name),
            buffer,
            filePath: item.filePath || null,
            isTempFile: false
          });
        }
        sendJson(res, 200, { ok: true, count: stagedFiles.size });
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/local/stage/clear") {
        for (const item of stagedFiles.values()) {
          if (item.isTempFile && item.filePath) {
            await fsp.rm(item.filePath, { force: true }).catch(() => {});
          }
        }
        stagedFiles.clear();
        webToken = crypto.randomBytes(12).toString("hex");
        sendJson(res, 200, { ok: true });
        return;
      }

      sendJson(res, 404, { error: "Not found" });
    } catch (err) {
      sendJson(res, 500, { ok: false, error: err.message || "Internal error" });
    }
  });

  function startUdpDiscovery() {
    udpSocket = dgram.createSocket({ type: "udp4", reuseAddr: true });
    udpSocket.on("error", () => {});
    udpSocket.on("message", (msg, rinfo) => {
      try {
        const data = JSON.parse(msg.toString("utf8"));
        if (data.app !== "MyShare" || !data.deviceId || data.deviceId === deviceId) return;
        peers.set(data.deviceId, {
          deviceId: data.deviceId,
          name: data.name || rinfo.address,
          shortCode: data.shortCode || "000",
          deviceType: data.deviceType || "PHONE",
          host: rinfo.address,
          port: Number(data.port || DEFAULT_PEER_PORT),
          tlsSupported: Boolean(data.tls),
          fingerprint: data.fp || "",
          lastSeenAt: Date.now()
        });
      } catch {
        // Ignore non-MyShare UDP packets on port 53318
      }
    });

    udpSocket.bind(discoveryPort, () => {
      try {
        udpSocket.setBroadcast(true);
      } catch {}
      const sendBeacon = () => {
        const payload = Buffer.from(
          JSON.stringify({
            app: "MyShare",
            deviceId,
            name: deviceName,
            shortCode,
            port: actualPeerPort,
            deviceType,
            tls: false,
            fp: "",
            isReceiving: true
          }),
          "utf8"
        );
        for (const target of getBroadcastAddresses()) {
          udpSocket.send(payload, 0, payload.length, discoveryPort, target, () => {});
        }
      };
      sendBeacon();
      broadcastTimer = setInterval(sendBeacon, 3500);
    });
  }

  return {
    async start() {
      await fsp.mkdir(downloadsDir, { recursive: true });
      await new Promise((resolve, reject) => {
        dualServer.once("error", reject);
        dualServer.listen(peerPort, bindHost, () => {
          actualPeerPort = dualServer.address().port;
          resolve();
        });
      });

      if (uiPort !== null) {
        await new Promise((resolve, reject) => {
          localUiServer.once("error", reject);
          localUiServer.listen(uiPort, "127.0.0.1", () => {
            actualUiPort = localUiServer.address().port;
            resolve();
          });
        });
      }

      if (enableUdp) {
        startUdpDiscovery();
      }

      return {
        deviceId,
        deviceName,
        shortCode,
        deviceType,
        peerPort: actualPeerPort,
        uiPort: uiPort === null ? null : actualUiPort,
        downloadsDir,
        lanUrls: getLanAddresses().map((a) => `http://${a.address}:${actualPeerPort}`)
      };
    },

    stageFileForBrowser({ name, mimeType = "application/octet-stream", filePath = null, buffer = null }) {
      const id = `stage_${crypto.randomUUID()}`;
      const safeName = sanitizeFilename(name);
      const sizeBytes = buffer ? buffer.length : fs.statSync(filePath).size;
      stagedFiles.set(id, {
        id,
        name: safeName,
        sizeBytes,
        mimeType,
        category: classifyMime(safeName),
        buffer,
        filePath
      });
      return { id, token: webToken, name: safeName, sizeBytes };
    },

    getReceivedHistory() {
      return [...receivedHistory];
    },

    async stop() {
      if (broadcastTimer) clearInterval(broadcastTimer);
      if (udpSocket) {
        await new Promise((resolve) => udpSocket.close(() => resolve()));
      }
      for (const s of activeSockets) {
        s.destroy();
      }
      activeSockets.clear();
      lanHttpServer.closeAllConnections?.();
      lanHttpServer.close();
      await new Promise((resolve) => dualServer.close(() => resolve()));
      if (uiPort !== null) {
        localUiServer.closeAllConnections?.();
        await new Promise((resolve) => localUiServer.close(() => resolve()));
      }
      if (tempStageDir) {
        await fsp.rm(tempStageDir, { recursive: true, force: true }).catch(() => {});
        tempStageDir = null;
      }
    }
  };
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url));
if (isMain) {
  const peerPort = Number(process.env.MYSHARE_PORT || DEFAULT_PEER_PORT);
  const discoveryPort = Number(process.env.MYSHARE_DISCOVERY_PORT || DEFAULT_DISCOVERY_PORT);
  const uiPort = Number(process.env.MYSHARE_UI_PORT || DEFAULT_UI_PORT);
  const companion = createMyShareCompanion({ peerPort, discoveryPort, uiPort });

  companion.start().then((info) => {
    console.log(`MyShare Companion active (${info.deviceType}) • ${info.deviceName} #${info.shortCode}`);
    console.log(`Desktop Control UI : http://127.0.0.1:${info.uiPort}`);
    console.log(`Downloads Folder   : ${info.downloadsDir}`);
    if (info.lanUrls.length) {
      console.log("iOS / Browser URLs :");
      for (const u of info.lanUrls) console.log(`  ${u}`);
    }
  }).catch((err) => {
    console.error("Failed to start MyShare Companion:", err);
    process.exit(1);
  });

  for (const sig of ["SIGINT", "SIGTERM"]) {
    process.on(sig, async () => {
      await companion.stop();
      process.exit(0);
    });
  }
}
