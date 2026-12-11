const CHUNK = 16384;
const AVATARS = ["LS", "PC", "MB", "PH", "TB", "DV", "NX", "PX", "AP", "WN"];

let currentSec = "home";
let lanBaseUrl = null;
let connectedLabel = "Not connected";
let pc = null, dc = null;
let queueFiles = [], paused = false, cancelled = false, isTransferring = false, receivingEnabled = true;
let receivedFiles = [], unreadCount = 0, replyTo = null;

const settings = JSON.parse(localStorage.getItem("ls_settings") || JSON.stringify({
  name: detectDefaultName(),
  avatar: "LS",
  theme: "system",
  autoAccept: false
}));
let trustedDevices = JSON.parse(localStorage.getItem("ls_devices") || "[]");
let historyData = JSON.parse(localStorage.getItem("ls_history") || "[]");
let chatData = JSON.parse(localStorage.getItem("ls_chat") || "[]");

function detectDefaultName() {
  const ua = navigator.userAgent;
  if (/Android/i.test(ua)) return "Android Browser";
  if (/iPhone|iPad/i.test(ua)) return "iPhone / iPad";
  if (/Mac/i.test(ua)) return "Mac Browser";
  if (/Windows/i.test(ua)) return "Windows PC";
  return "My Browser";
}

function toast(msg) {
  const el = document.getElementById("toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(el._t);
  el._t = setTimeout(() => el.classList.add("hidden"), 2600);
}

// Theme
function applyTheme() {
  const sysDark = window.matchMedia("(prefers-color-scheme: dark)").matches;
  const isDark = settings.theme === "dark" || (settings.theme === "system" && sysDark);
  document.documentElement.classList.toggle("dark", isDark);
  document.getElementById("setTheme").value = settings.theme;
}
function setTheme(val) {
  settings.theme = val;
  localStorage.setItem("ls_settings", JSON.stringify(settings));
  applyTheme();
}
function cycleTheme() {
  const order = ["light", "dark", "system"];
  setTheme(order[(order.indexOf(settings.theme) + 1) % order.length]);
  toast(`Theme: ${settings.theme}`);
}

// Settings & Avatars
function renderAvatars() {
  const grid = document.getElementById("avatarGrid");
  grid.innerHTML = "";
  AVATARS.forEach((av) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "avatar-opt" + (settings.avatar === av ? " selected" : "");
    btn.textContent = av;
    btn.onclick = () => { settings.avatar = av; renderAvatars(); };
    grid.appendChild(btn);
  });
}
function applySettings() {
  document.getElementById("myNameTop").textContent = settings.name;
  document.getElementById("myAvatarTop").textContent = settings.avatar;
  const recvLbl = document.getElementById("recvDeviceLabel");
  if (recvLbl) recvLbl.textContent = `Receiving as ${settings.name} (${settings.avatar})`;
  document.getElementById("setName").value = settings.name;
  document.getElementById("setAutoAccept").checked = !!settings.autoAccept;
  renderAvatars();
  applyTheme();
}
function saveSettings() {
  settings.name = document.getElementById("setName").value.trim() || "My Browser";
  settings.autoAccept = document.getElementById("setAutoAccept").checked;
  localStorage.setItem("ls_settings", JSON.stringify(settings));
  applySettings();
  toast("Settings saved");
}

// Navigation
function nav(sec) {
  currentSec = sec;
  document.querySelectorAll("main > section").forEach((s) => s.classList.toggle("hidden", s.id !== "sec-" + sec));
  document.querySelectorAll("[data-sec]").forEach((b) => b.classList.toggle("active", b.dataset.sec === sec));
  if (sec === "chat") { unreadCount = 0; updateUnread(); }
  if (sec === "history") renderHistory();
  if (sec === "nearby" || sec === "home") renderDevices();
}

function setConnection(online, label) {
  connectedLabel = label;
  document.getElementById("connDot").classList.toggle("online", online);
  document.getElementById("connText").textContent = label;
  document.getElementById("sendTargetLabel").textContent = online
    ? `Recipient: ${label}`
    : "Recipient: Connect both devices to the same Wi-Fi and open LocalShare.";
  const discAll = document.getElementById("btnDisconnectAll");
  if (discAll) discAll.classList.toggle("hidden", !online);
}

function disconnectAll() {
  if (isTransferring && !confirm("A transfer is in progress. Disconnect anyway?")) return;
  cancelled = true;
  if (dc) { try { dc.close(); } catch {} dc = null; }
  if (pc) { try { pc.close(); } catch {} pc = null; }
  lanBaseUrl = null;
  setConnection(false, "Ready to share");
  renderDevices();
  toast("Disconnected");
}

function toggleReceiving() {
  receivingEnabled = !receivingEnabled;
  document.getElementById("btnToggleRecv").textContent = receivingEnabled ? "Stop Receiving" : "Start Receiving";
  document.getElementById("recvModeStatus").textContent = receivingEnabled
    ? "Waiting for nearby sender..."
    : "Receiving paused";
}

// Devices
function saveDevice(ip, name, platform) {
  const idx = trustedDevices.findIndex((d) => d.ip === ip);
  const entry = { ip, name, platform: platform || "LAN", fav: idx >= 0 ? trustedDevices[idx].fav : false };
  if (idx >= 0) trustedDevices[idx] = entry;
  else trustedDevices.unshift(entry);
  localStorage.setItem("ls_devices", JSON.stringify(trustedDevices.slice(0, 20)));
  renderDevices();
}
function renderDevices() {
  ["homeDevices", "deviceList"].forEach((id) => {
    const el = document.getElementById(id);
    if (!el) return;
    if (!trustedDevices.length) {
      el.innerHTML = `<p class="muted">No saved devices yet. Connect via IP or pairing code in Nearby Devices.</p>`;
      return;
    }
    el.innerHTML = "";
    trustedDevices.forEach((d) => {
      const card = document.createElement("div");
      card.className = "device-card";
      card.innerHTML = `
        <div class="device-head">
          <div class="device-id">
            <div class="avatar-badge">${(d.name || "DV").slice(0, 2).toUpperCase()}</div>
            <div><strong>${d.name}</strong><div class="muted">${d.platform} • ${d.ip}</div></div>
          </div>
          <button class="icon-btn" onclick="toggleFav('${d.ip}')" title="Favorite">${d.fav ? "★" : "☆"}</button>
        </div>
        <div class="row" style="margin-top:0;">
          <button class="btn" onclick="connectSaved('${d.ip}')">Connect</button>
          <button class="btn btn-sec" onclick="renameDevice('${d.ip}')">Rename</button>
        </div>`;
      el.appendChild(card);
    });
  });
}
function toggleFav(ip) {
  const d = trustedDevices.find((x) => x.ip === ip);
  if (d) { d.fav = !d.fav; localStorage.setItem("ls_devices", JSON.stringify(trustedDevices)); renderDevices(); }
}
function renameDevice(ip) {
  const d = trustedDevices.find((x) => x.ip === ip);
  if (!d) return;
  const n = prompt("Rename device:", d.name);
  if (n && n.trim()) { d.name = n.trim(); localStorage.setItem("ls_devices", JSON.stringify(trustedDevices)); renderDevices(); }
}
function connectSaved(ip) { document.getElementById("lanIp").value = ip; probeLanDevice(); }
function refreshDevices() { renderDevices(); toast("Device list refreshed"); }

// LAN IP Probe
async function probeLanDevice() {
  const ip = document.getElementById("lanIp").value.trim();
  if (!ip) return;
  const base = ip.startsWith("http") ? ip.replace(/\/$/, "") : `http://${ip}:53317`;
  const out = document.getElementById("lanResult");
  out.textContent = "Connecting...";
  try {
    const res = await fetch(`${base}/api/info`);
    const info = await res.json();
    lanBaseUrl = base;
    const name = info.deviceName || ip;
    setConnection(true, `Connected to ${name}`);
    saveDevice(ip, name, info.platform || "LAN");
    out.textContent = `Connected to ${name}`;
    toast(`Connected to ${name}`);
    fetchLanShared();
  } catch {
    out.textContent = "Could not reach device. Ensure same Wi-Fi and LocalShare is open.";
  }
}

async function fetchLanShared() {
  if (!lanBaseUrl) return;
  try {
    const res = await fetch(`${lanBaseUrl}/api/shared`);
    const data = await res.json();
    const box = document.getElementById("receivedList");
    box.innerHTML = "";
    (data.files || data || []).forEach((f) => {
      const name = f.name || f.filename || f;
      const div = document.createElement("div");
      div.className = "list-item";
      div.innerHTML = `<span>${name}</span><a class="btn" href="${lanBaseUrl}/api/download?file=${encodeURIComponent(name)}" download="${name}">Download</a>`;
      box.appendChild(div);
    });
  } catch {}
}

// WebRTC P2P
function waitIce(p) {
  return new Promise((r) => {
    if (p.iceGatheringState === "complete") return r();
    p.addEventListener("icegatheringstatechange", () => { if (p.iceGatheringState === "complete") r(); });
    setTimeout(r, 2000);
  });
}
async function sha256Hex(buffer) {
  const hash = await crypto.subtle.digest("SHA-256", buffer);
  return Array.from(new Uint8Array(hash)).map((b) => b.toString(16).padStart(2, "0")).join("");
}
function setupChannel(ch) {
  dc = ch;
  dc.binaryType = "arraybuffer";
  dc.onopen = () => { setConnection(true, "Connected (P2P)"); toast("Peer connected!"); };
  dc.onclose = () => { setConnection(false, "Ready to share"); };

  let meta = null, chunks = [], recvd = 0, accepted = false;
  dc.onmessage = async (ev) => {
    if (typeof ev.data === "string") {
      const msg = JSON.parse(ev.data);
      if (msg.type === "chat") {
        addChatMsg("them", msg.text, msg.time, msg.id, msg.reply);
        dc.send(JSON.stringify({ type: "read", id: msg.id }));
      } else if (msg.type === "typing") {
        document.getElementById("typingInd").textContent = "Peer is typing...";
        setTimeout(() => document.getElementById("typingInd").textContent = "", 1500);
      } else if (msg.type === "read") {
        const el = document.getElementById("st-" + msg.id);
        if (el) el.textContent = "Read ✓✓";
      } else if (msg.type === "meta") {
        meta = msg; chunks = []; recvd = 0;
        accepted = !!settings.autoAccept;
        if (!accepted) {
          showIncomingPrompt(msg, () => { accepted = true; }, () => { meta = null; });
        }
      } else if (msg.type === "done" && meta && accepted) {
        const blob = new Blob(chunks);
        const url = URL.createObjectURL(blob);
        receivedFiles.push({ name: meta.name, url });
        const div = document.createElement("div");
        div.className = "list-item";
        const isImg = /\.(png|jpe?g|gif|webp)$/i.test(meta.name);
        div.innerHTML = `
          <div style="display:flex;align-items:center;gap:0.65rem;">
            ${isImg ? `<img src="${url}" class="thumb" alt="">` : ""}
            <span><strong>${meta.name}</strong> (${(meta.size / 1024).toFixed(1)} KB)</span>
          </div>
          <a class="btn" href="${url}" download="${meta.name}">Download</a>`;
        document.getElementById("receivedList").prepend(div);
        logHistory(meta.name, meta.size, "Received", "Completed");
        toast(`Received ${meta.name}`);
      }
    } else if (accepted) {
      chunks.push(ev.data);
      recvd += ev.data.byteLength;
    }
  };
}
function showIncomingPrompt(meta, onAccept, onReject) {
  const box = document.getElementById("incomingRequests");
  const div = document.createElement("div");
  div.className = "list-item";
  div.innerHTML = `
    <span>Incoming: <strong>${meta.name}</strong> (${(meta.size / 1024).toFixed(1)} KB)</span>
    <div class="row" style="margin:0;">
      <button class="btn btn-success">Accept</button>
      <button class="btn btn-danger">Reject</button>
    </div>`;
  div.querySelector(".btn-success").onclick = () => { onAccept(); div.remove(); };
  div.querySelector(".btn-danger").onclick = () => { onReject(); div.remove(); };
  box.prepend(div);
  nav("recv");
}

async function createPeerOffer() {
  pc = new RTCPeerConnection({ iceServers: [] });
  setupChannel(pc.createDataChannel("localshare"));
  await pc.setLocalDescription(await pc.createOffer());
  await waitIce(pc);
  document.getElementById("peerOfferOut").value = btoa(JSON.stringify(pc.localDescription));
  toast("Pairing code ready");
}
async function acceptPeerCode() {
  const raw = document.getElementById("peerCodeIn").value.trim();
  if (!raw) return;
  const desc = JSON.parse(atob(raw));
  if (desc.type === "offer") {
    pc = new RTCPeerConnection({ iceServers: [] });
    pc.ondatachannel = (e) => setupChannel(e.channel);
    await pc.setRemoteDescription(desc);
    await pc.setLocalDescription(await pc.createAnswer());
    await waitIce(pc);
    document.getElementById("peerOfferOut").value = btoa(JSON.stringify(pc.localDescription));
    toast("Reply code ready");
  } else if (pc) {
    await pc.setRemoteDescription(desc);
  }
}

// File Queue & Transfer
const fileInput = document.getElementById("fileInput");
const folderInput = document.getElementById("folderInput");
const dropzone = document.getElementById("dropzone");

function renderQueue() {
  const el = document.getElementById("sendQueue");
  el.innerHTML = "";
  queueFiles.forEach((f, idx) => {
    const div = document.createElement("div");
    div.className = "list-item";
    div.innerHTML = `<span>${f.webkitRelativePath || f.name} (${(f.size / 1024).toFixed(1)} KB)</span>
      <button class="btn btn-sec" onclick="removeQueued(${idx})">Remove</button>`;
    el.appendChild(div);
  });
  document.getElementById("btnStartSend").disabled = queueFiles.length === 0;
}
function removeQueued(i) { queueFiles.splice(i, 1); renderQueue(); }
function setQueue(files) { queueFiles = queueFiles.concat(Array.from(files)); renderQueue(); }

fileInput.onchange = (e) => setQueue(e.target.files);
folderInput.onchange = (e) => setQueue(e.target.files);
dropzone.ondragover = (e) => { e.preventDefault(); dropzone.classList.add("drag"); };
dropzone.ondragleave = () => dropzone.classList.remove("drag");
dropzone.ondrop = (e) => { e.preventDefault(); dropzone.classList.remove("drag"); setQueue(e.dataTransfer.files); };

function updateRing(pct) {
  const c = 150.8;
  document.getElementById("sendRing").style.strokeDashoffset = c - (pct / 100) * c;
}
function togglePause() {
  paused = !paused;
  document.getElementById("btnPause").textContent = paused ? "Resume" : "Pause";
}
function cancelTransfer() { cancelled = true; paused = false; }

async function startTransfer() {
  if (!queueFiles.length) return;
  paused = false; cancelled = false;
  document.getElementById("sendProgressWrap").classList.remove("hidden");

  if (dc && dc.readyState === "open") {
    for (const f of queueFiles) {
      if (cancelled) break;
      document.getElementById("sendFileName").textContent = f.name;
      dc.send(JSON.stringify({ type: "meta", name: f.webkitRelativePath || f.name, size: f.size }));
      let off = 0, t0 = Date.now();
      while (off < f.size && !cancelled) {
        while (paused) await new Promise((r) => setTimeout(r, 100));
        const buf = await f.slice(off, off + CHUNK).arrayBuffer();
        while (dc.bufferedAmount > 524288) await new Promise((r) => setTimeout(r, 20));
        dc.send(buf);
        off += buf.byteLength;
        const pct = Math.round((off / f.size) * 100);
        const mbps = ((off / 1048576) / Math.max(0.1, (Date.now() - t0) / 1000)).toFixed(2);
        updateRing(pct);
        document.getElementById("sendStats").textContent = `${pct}% • ${mbps} MB/s`;
      }
      if (!cancelled) {
        dc.send(JSON.stringify({ type: "done" }));
        logHistory(f.name, f.size, "Sent", "Completed");
      }
    }
    toast(cancelled ? "Transfer cancelled" : "Transfer complete!");
  } else if (lanBaseUrl) {
    for (const f of queueFiles) {
      document.getElementById("sendFileName").textContent = f.name;
      const fd = new FormData();
      fd.append("file", f, f.name);
      await fetch(`${lanBaseUrl}/api/upload`, { method: "POST", body: fd });
      logHistory(f.name, f.size, "Sent", "Completed");
    }
    updateRing(100);
    toast("Uploaded to LAN device!");
  } else {
    toast("Connect to a device first");
  }
}

async function shareClipboard() {
  try {
    const text = await navigator.clipboard.readText();
    if (!text) return toast("Clipboard is empty");
    if (dc && dc.readyState === "open") {
      const id = Date.now().toString(36);
      const time = new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
      dc.send(JSON.stringify({ type: "chat", text, time, id }));
      addChatMsg("me", text, time, id);
      toast("Clipboard shared in Chat");
    } else {
      toast("Connect to a peer first");
    }
  } catch {
    toast("Clipboard permission denied");
  }
}

function downloadAllReceived() {
  receivedFiles.forEach((f) => { const a = document.createElement("a"); a.href = f.url; a.download = f.name; a.click(); });
}

// Chat
function renderChat() {
  const box = document.getElementById("chatBox");
  const q = (document.getElementById("chatSearch").value || "").toLowerCase();
  box.innerHTML = "";
  chatData.filter((m) => !q || m.text.toLowerCase().includes(q)).forEach((m) => {
    const d = document.createElement("div");
    d.className = "msg " + m.who;
    d.innerHTML = `
      ${m.reply ? `<div class="muted" style="font-size:0.74rem;margin-bottom:0.2rem;">Replying: ${m.reply}</div>` : ""}
      <div>${m.text}</div>
      <div class="msg-meta"><span>${m.time}</span><span id="st-${m.id}">${m.who === "me" ? "Sent ✓" : ""}</span></div>
      <div class="msg-actions">
        <button onclick="setReply('${m.text.replace(/'/g, "\\'")}')">Reply</button>
        <button onclick="navigator.clipboard.writeText('${m.text.replace(/'/g, "\\'")}');toast('Copied')">Copy</button>
        <button onclick="delChat('${m.id}')">Delete</button>
      </div>`;
    box.appendChild(d);
  });
  box.scrollTop = box.scrollHeight;
}
function setReply(txt) {
  replyTo = txt.slice(0, 40);
  const el = document.getElementById("replyPreview");
  el.textContent = `Replying to: ${replyTo}`;
  el.classList.remove("hidden");
}
function addChatMsg(who, text, time, id, reply) {
  chatData.push({ who, text, time, id, reply });
  localStorage.setItem("ls_chat", JSON.stringify(chatData.slice(-200)));
  renderChat();
  if (who === "them" && currentSec !== "chat") { unreadCount++; updateUnread(); }
}
function updateUnread() {
  const b = document.getElementById("unreadBadge");
  b.textContent = unreadCount;
  b.classList.toggle("hidden", unreadCount === 0);
}
function delChat(id) { chatData = chatData.filter((m) => m.id !== id); localStorage.setItem("ls_chat", JSON.stringify(chatData)); renderChat(); }
function clearChatHistory() { chatData = []; localStorage.removeItem("ls_chat"); renderChat(); toast("Chat cleared"); }
function addEmoji(e) { document.getElementById("chatInput").value += e; }
function sendTyping() { if (dc && dc.readyState === "open") dc.send(JSON.stringify({ type: "typing" })); }
function sendChat() {
  const inp = document.getElementById("chatInput");
  const text = inp.value.trim();
  if (!text) return;
  const id = Date.now().toString(36);
  const time = new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  addChatMsg("me", text, time, id, replyTo);
  if (dc && dc.readyState === "open") dc.send(JSON.stringify({ type: "chat", text, time, id, reply: replyTo }));
  inp.value = "";
  replyTo = null;
  document.getElementById("replyPreview").classList.add("hidden");
}
function sendChatFile(f) {
  if (!f) return;
  queueFiles = [f];
  startTransfer();
  addChatMsg("me", `Attachment: ${f.name}`, new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }), Date.now().toString(36));
}

// History
function logHistory(name, size, dir, status) {
  historyData.unshift({ name, size, dir, status, time: new Date().toLocaleString() });
  localStorage.setItem("ls_history", JSON.stringify(historyData.slice(0, 200)));
  renderHomeHistory();
}
function renderHomeHistory() {
  const el = document.getElementById("homeHistory");
  el.innerHTML = historyData.length ? "" : `<p class="muted">No recent transfers.</p>`;
  historyData.slice(0, 3).forEach((h) => {
    const d = document.createElement("div");
    d.className = "list-item";
    d.innerHTML = `<span><strong>${h.name}</strong></span><span class="muted">${h.dir} • ${h.time}</span>`;
    el.appendChild(d);
  });
}
function renderHistory() {
  const el = document.getElementById("historyList");
  const q = (document.getElementById("histSearch").value || "").toLowerCase();
  const f = document.getElementById("histFilter").value;
  const items = historyData.filter((h) => (f === "all" || h.dir === f) && (!q || h.name.toLowerCase().includes(q)));
  el.innerHTML = items.length ? "" : `<p class="muted">No transfers found.</p>`;
  items.forEach((h) => {
    const d = document.createElement("div");
    d.className = "list-item";
    d.innerHTML = `<span><strong>${h.name}</strong> (${(h.size / 1024).toFixed(1)} KB)</span><span class="muted">${h.dir} • ${h.status} • ${h.time}</span>`;
    el.appendChild(d);
  });
}
function clearHistory() { historyData = []; localStorage.removeItem("ls_history"); renderHistory(); renderHomeHistory(); toast("History cleared"); }

function copyText(id, btn) {
  const v = document.getElementById(id).value;
  if (!v) return;
  navigator.clipboard.writeText(v).then(() => {
    const old = btn.textContent; btn.textContent = "Copied!";
    setTimeout(() => btn.textContent = old, 1200);
  });
}

function showQrCode() {
  const panel = document.getElementById("qrPanel");
  panel.classList.toggle("hidden");
  if (panel.classList.contains("hidden")) return;
  const payload = lanBaseUrl || location.origin;
  const size = 21;
  let cells = "";
  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      const finder = (r < 7 && c < 7) || (r < 7 && c >= size - 7) || (r >= size - 7 && c < 7);
      const hash = ((r * 31 + c * 17 + payload.charCodeAt((r + c) % payload.length)) % 3) === 0;
      if (finder || hash) cells += `<rect x="${c * 6}" y="${r * 6}" width="6" height="6" fill="#0F172A"/>`;
    }
  }
  document.getElementById("qrBox").innerHTML = `<svg width="126" height="126" viewBox="0 0 126 126" xmlns="http://www.w3.org/2000/svg">${cells}</svg>`;
}

async function scanQrCode() {
  if (!("BarcodeDetector" in window)) {
    toast("Camera QR scan not supported in this browser. Use Settings -> Developer Diagnostics.");
    return;
  }
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } });
    const video = document.createElement("video");
    video.srcObject = stream;
    await video.play();
    const detector = new BarcodeDetector({ formats: ["qr_code"] });
    const codes = await detector.detect(video);
    stream.getTracks().forEach((t) => t.stop());
    if (codes.length && codes[0].rawValue) {
      document.getElementById("lanIp").value = codes[0].rawValue;
      probeLanDevice();
    } else {
      toast("No QR code detected. Try again.");
    }
  } catch {
    toast("Camera permission denied.");
  }
}

let deferredPrompt = null;
window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  deferredPrompt = e;
  const btn = document.getElementById("btnInstallPwa");
  if (btn) btn.classList.remove("hidden");
});
function installPwa() {
  if (!deferredPrompt) return;
  deferredPrompt.prompt();
  deferredPrompt.userChoice.finally(() => {
    deferredPrompt = null;
    document.getElementById("btnInstallPwa").classList.add("hidden");
  });
}

let mediaRec = null, voiceChunks = [];
async function toggleVoiceNote() {
  const btn = document.getElementById("btnVoiceRec");
  if (mediaRec && mediaRec.state === "recording") {
    mediaRec.stop();
    btn.textContent = "Mic";
    return;
  }
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    voiceChunks = [];
    mediaRec = new MediaRecorder(stream);
    mediaRec.ondataavailable = (e) => { if (e.data.size) voiceChunks.push(e.data); };
    mediaRec.onstop = () => {
      stream.getTracks().forEach((t) => t.stop());
      const blob = new Blob(voiceChunks, { type: "audio/webm" });
      const file = new File([blob], `voice-${Date.now()}.webm`, { type: "audio/webm" });
      sendChatFile(file);
    };
    mediaRec.start();
    btn.textContent = "Stop";
    toast("Recording voice message...");
  } catch {
    toast("Microphone permission denied");
  }
}

let callStream = null, callTimerInt = null, callSecs = 0, micMuted = false;
async function startCall(withVideo) {
  if (!dc || dc.readyState !== "open") return toast("Connect to a peer first");
  try {
    callStream = await navigator.mediaDevices.getUserMedia({ audio: true, video: withVideo });
    document.getElementById("callModal").classList.remove("hidden");
    document.getElementById("callTitle").textContent = withVideo ? "Video Call" : "Voice Call";
    const rv = document.getElementById("remoteVideo");
    rv.classList.toggle("hidden", !withVideo);
    if (withVideo) rv.srcObject = callStream;
    callSecs = 0;
    callTimerInt = setInterval(() => {
      callSecs++;
      const m = String(Math.floor(callSecs / 60)).padStart(2, "0");
      const s = String(callSecs % 60).padStart(2, "0");
      document.getElementById("callTimer").textContent = `${m}:${s}`;
    }, 1000);
  } catch {
    toast("Camera/Microphone permission denied");
  }
}
function toggleMute() {
  if (!callStream) return;
  micMuted = !micMuted;
  callStream.getAudioTracks().forEach((t) => t.enabled = !micMuted);
  document.getElementById("btnMuteMic").textContent = micMuted ? "Unmute" : "Mute";
}
function endCall() {
  clearInterval(callTimerInt);
  if (callStream) { callStream.getTracks().forEach((t) => t.stop()); callStream = null; }
  document.getElementById("callModal").classList.add("hidden");
  document.getElementById("callTimer").textContent = "00:00";
}

if ("serviceWorker" in navigator) {
  navigator.serviceWorker.register("/sw.js").catch(() => {});
}

if (!localStorage.getItem("ls_settings")) {
  document.getElementById("onboardName").value = settings.name;
  document.getElementById("onboardingModal").classList.remove("hidden");
}
function completeOnboarding() {
  const n = document.getElementById("onboardName").value.trim();
  if (n) settings.name = n;
  settings.deviceId = settings.deviceId || Math.random().toString(36).slice(2, 10);
  localStorage.setItem("ls_settings", JSON.stringify(settings));
  document.getElementById("onboardingModal").classList.add("hidden");
  applySettings();
}

applySettings();
renderDevices();
renderHomeHistory();
renderChat();

