package com.myshare.app.network

object BrowserWebUi {
    fun renderHtml(deviceName: String, shortCode: String): String {
        val safeName = deviceName
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        val safeCode = shortCode.replace(Regex("[^A-Za-z0-9]"), "")

        return """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1" />
<title>MyShare · $safeName</title>
<style>
  :root {
    --bg: #F5F9F7;
    --surface: #FFFFFF;
    --sec: #EDF2F0;
    --border: #DCE5E1;
    --primary: #0B7A6F;
    --primaryFg: #FFFFFF;
    --text: #132220;
    --muted: #4F635E;
    --ok-bg: #E2F4EC;
    --ok-fg: #0E4D36;
    --err: #C73842;
  }
  @media (prefers-color-scheme: dark) {
    :root {
      --bg: #101715;
      --surface: #18201E;
      --sec: #222B28;
      --border: #28332F;
      --primary: #0F766B;
      --primaryFg: #F4F8F7;
      --text: #EFF5F3;
      --muted: #9DB0A9;
      --ok-bg: #143126;
      --ok-fg: #86E6BD;
      --err: #F06A70;
    }
  }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    background: var(--bg);
    color: var(--text);
    line-height: 1.45;
    padding: 16px;
  }
  .shell { max-width: 460px; margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
  .header { display: flex; align-items: center; gap: 12px; padding: 4px 0; }
  .logo {
    width: 44px; height: 44px; border-radius: 12px; background: var(--primary);
    display: flex; align-items: center; justify-content: center; flex-shrink: 0;
  }
  .title { font-size: 20px; font-weight: 700; letter-spacing: -0.02em; }
  .sub { font-size: 13px; color: var(--muted); display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
  .pill {
    display: inline-block; padding: 2px 8px; border-radius: 6px;
    background: var(--ok-bg); color: var(--ok-fg); font-size: 12px; font-weight: 600;
  }
  .pill-neutral { background: var(--sec); color: var(--muted); }
  .card {
    background: var(--surface); border: 1px solid var(--border);
    border-radius: 16px; padding: 16px; display: flex; flex-direction: column; gap: 12px;
  }
  .card-title { font-size: 16px; font-weight: 600; }
  .dropzone {
    border: 1.5px dashed var(--border); border-radius: 12px; background: var(--bg);
    padding: 22px 14px; text-align: center; cursor: pointer;
  }
  .dropzone.over { border-color: var(--primary); background: var(--sec); }
  .btn {
    border: none; border-radius: 12px; padding: 12px 16px; font-size: 14px; font-weight: 600;
    cursor: pointer; display: inline-flex; align-items: center; justify-content: center; gap: 8px;
    text-decoration: none;
  }
  .btn-primary { background: var(--primary); color: var(--primaryFg); width: 100%; }
  .btn-primary:disabled { opacity: 0.5; cursor: not-allowed; }
  .btn-sec { background: var(--sec); color: var(--text); border: 1px solid var(--border); padding: 8px 12px; font-size: 13px; }
  .list { display: flex; flex-direction: column; gap: 8px; }
  .row {
    display: flex; align-items: center; justify-content: space-between; gap: 10px;
    padding: 10px 12px; border-radius: 12px; background: var(--bg); border: 1px solid var(--border);
  }
  .row-name { font-size: 14px; font-weight: 500; word-break: break-word; }
  .row-meta { font-size: 12px; color: var(--muted); }
  .bar-wrap { width: 100%; height: 8px; background: var(--sec); border-radius: 999px; overflow: hidden; }
  .bar { height: 100%; width: 0%; background: var(--primary); transition: width 0.15s ease; }
  .status { font-size: 13px; color: var(--muted); min-height: 18px; }
  .status.ok { color: var(--ok-fg); font-weight: 500; }
  .status.err { color: var(--err); font-weight: 500; }
  input[type=file] { display: none; }
</style>
</head>
<body>
<div class="shell">
  <div class="header">
    <div class="logo">
      <svg viewBox="0 0 32 32" width="26" height="26" fill="none">
        <path d="M7 11.5H23.5L19.5 7.5" stroke="#fff" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"/>
        <path d="M25 20.5H8.5L12.5 24.5" stroke="#fff" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"/>
      </svg>
    </div>
    <div>
      <div class="title">MyShare</div>
      <div class="sub">
        <span>Connected to <strong>$safeName</strong></span>
        <span class="pill pill-neutral">#$safeCode</span>
        <span class="pill">Offline LAN</span>
      </div>
    </div>
  </div>

  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:center;">
      <div class="card-title">Send to $safeName</div>
      <span class="pill pill-neutral" id="clientTag">Browser</span>
    </div>
    <label class="dropzone" id="dropzone" for="fileInput">
      <div style="font-size:15px;font-weight:600;">Choose photos, videos, or files</div>
      <div style="font-size:12px;color:var(--muted);margin-top:4px;">Works on iPhone, iPad, Windows, Mac &amp; Android</div>
      <input id="fileInput" type="file" multiple />
    </label>
    <div class="list" id="uploadQueue"></div>
    <div id="progressWrap" style="display:none;flex-direction:column;gap:6px;">
      <div class="bar-wrap"><div class="bar" id="progressBar"></div></div>
      <div class="row-meta" id="progressLabel">0%</div>
    </div>
    <div class="status" id="uploadStatus"></div>
    <button class="btn btn-primary" id="sendBtn" disabled>Send to $safeName</button>
  </div>

  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:center;">
      <div class="card-title">Files from $safeName</div>
      <button class="btn btn-sec" id="refreshBtn" type="button">Refresh</button>
    </div>
    <div class="list" id="sharedList">
      <div class="row-meta">Checking shared files...</div>
    </div>
  </div>
</div>

<script>
(() => {
  const ua = navigator.userAgent || '';
  const platformTag = /iPhone|iPad|iPod/i.test(ua)
    ? (/iPad/i.test(ua) ? 'iPad (Safari)' : 'iPhone (Safari)')
    : (/Macintosh|Mac OS X/i.test(ua) ? 'Mac Browser'
    : (/Windows/i.test(ua) ? 'Windows PC'
    : (/Android/i.test(ua) ? 'Android Browser' : 'Web Browser')));
  const deviceType = /iPhone|iPad|iPod/i.test(ua) ? 'IOS'
    : (/Macintosh|Mac OS X/i.test(ua) ? 'MACOS'
    : (/Windows/i.test(ua) ? 'WINDOWS' : 'DESKTOP'));
  document.getElementById('clientTag').textContent = platformTag;

  const fileInput = document.getElementById('fileInput');
  const dropzone = document.getElementById('dropzone');
  const uploadQueue = document.getElementById('uploadQueue');
  const sendBtn = document.getElementById('sendBtn');
  const uploadStatus = document.getElementById('uploadStatus');
  const progressWrap = document.getElementById('progressWrap');
  const progressBar = document.getElementById('progressBar');
  const progressLabel = document.getElementById('progressLabel');
  const sharedList = document.getElementById('sharedList');
  const refreshBtn = document.getElementById('refreshBtn');

  let queued = [];

  function fmtBytes(n) {
    if (!n || n < 1024) return (n || 0) + ' B';
    const u = ['KB','MB','GB','TB'];
    let i = -1, v = n;
    do { v /= 1024; i++; } while (v >= 1024 && i < u.length - 1);
    return v.toFixed(1) + ' ' + u[i];
  }

  function renderQueue() {
    uploadQueue.innerHTML = '';
    queued.forEach((f, idx) => {
      const row = document.createElement('div');
      row.className = 'row';
      const info = document.createElement('div');
      const n = document.createElement('div');
      n.className = 'row-name';
      n.textContent = f.name;
      const m = document.createElement('div');
      m.className = 'row-meta';
      m.textContent = fmtBytes(f.size);
      info.appendChild(n);
      info.appendChild(m);
      const rm = document.createElement('button');
      rm.type = 'button';
      rm.className = 'btn btn-sec';
      rm.textContent = 'Remove';
      rm.onclick = () => { queued.splice(idx, 1); renderQueue(); };
      row.appendChild(info);
      row.appendChild(rm);
      uploadQueue.appendChild(row);
    });
    sendBtn.disabled = queued.length === 0;
    sendBtn.textContent = queued.length > 0
      ? 'Send ' + queued.length + (queued.length === 1 ? ' file' : ' files') + ' to $safeName'
      : 'Send to $safeName';
  }

  function addFiles(fileList) {
    for (const f of fileList) queued.push(f);
    uploadStatus.className = 'status';
    uploadStatus.textContent = '';
    renderQueue();
  }

  fileInput.addEventListener('change', () => { addFiles(fileInput.files); fileInput.value = ''; });
  dropzone.addEventListener('dragover', (e) => { e.preventDefault(); dropzone.classList.add('over'); });
  dropzone.addEventListener('dragleave', () => dropzone.classList.remove('over'));
  dropzone.addEventListener('drop', (e) => {
    e.preventDefault(); dropzone.classList.remove('over');
    if (e.dataTransfer && e.dataTransfer.files) addFiles(e.dataTransfer.files);
  });

  function uploadFileXhr(file, sessionId, token, fileId, doneBytes, totalBytes) {
    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest();
      const qs = new URLSearchParams({
        sessionId, token, fileId,
        name: file.name,
        mime: file.type || 'application/octet-stream'
      });
      xhr.open('POST', '/api/upload?' + qs.toString(), true);
      xhr.setRequestHeader('Content-Type', 'application/octet-stream');
      xhr.upload.onprogress = (ev) => {
        if (!ev.lengthComputable) return;
        const pct = Math.min(100, Math.round(((doneBytes + ev.loaded) / Math.max(1, totalBytes)) * 100));
        progressBar.style.width = pct + '%';
        progressLabel.textContent = pct + '% · Sending ' + file.name;
      };
      xhr.onload = () => {
        if (xhr.status >= 200 && xhr.status < 300) {
          try {
            const j = JSON.parse(xhr.responseText || '{}');
            if (j.ok) resolve(j);
            else reject(new Error(j.error || 'Upload failed'));
          } catch (err) { reject(err); }
        } else {
          reject(new Error('HTTP ' + xhr.status));
        }
      };
      xhr.onerror = () => reject(new Error('Connection interrupted'));
      xhr.send(file);
    });
  }

  sendBtn.onclick = async () => {
    if (!queued.length) return;
    sendBtn.disabled = true;
    uploadStatus.className = 'status';
    uploadStatus.textContent = 'Waiting for approval on $safeName...';
    progressWrap.style.display = 'flex';
    progressBar.style.width = '0%';
    progressLabel.textContent = 'Requesting transfer...';

    try {
      const filesMeta = queued.map((f, i) => ({
        fileId: 'web_' + Date.now() + '_' + i,
        name: f.name,
        sizeBytes: f.size,
        mimeType: f.type || 'application/octet-stream'
      }));
      const res = await fetch('/api/offer', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ senderName: platformTag, deviceType, files: filesMeta })
      });
      const offer = await res.json();
      if (!offer.accepted) {
        throw new Error(offer.reason || 'Transfer rejected');
      }

      const totalBytes = queued.reduce((s, f) => s + f.size, 0);
      let doneBytes = 0;
      for (let i = 0; i < queued.length; i++) {
        await uploadFileXhr(queued[i], offer.sessionId, offer.sessionToken, filesMeta[i].fileId, doneBytes, totalBytes);
        doneBytes += queued[i].size;
      }

      progressBar.style.width = '100%';
      progressLabel.textContent = '100% · Verified';
      uploadStatus.className = 'status ok';
      uploadStatus.textContent = 'Sent ' + queued.length + (queued.length === 1 ? ' file' : ' files') + ' safely.';
      queued = [];
      renderQueue();
    } catch (err) {
      uploadStatus.className = 'status err';
      uploadStatus.textContent = err.message || 'Transfer failed';
      sendBtn.disabled = queued.length === 0;
    }
  };

  async function loadShared() {
    try {
      const res = await fetch('/api/shared');
      const data = await res.json();
      const files = Array.isArray(data.files) ? data.files : [];
      sharedList.innerHTML = '';
      if (!files.length) {
        const empty = document.createElement('div');
        empty.className = 'row-meta';
        empty.textContent = 'No files staged from $safeName yet. On Android, pick files in Send and tap Share via Browser.';
        sharedList.appendChild(empty);
        return;
      }
      files.forEach((f) => {
        const row = document.createElement('div');
        row.className = 'row';
        const info = document.createElement('div');
        const n = document.createElement('div');
        n.className = 'row-name';
        n.textContent = f.name;
        const m = document.createElement('div');
        m.className = 'row-meta';
        m.textContent = (f.category || 'File') + ' · ' + fmtBytes(f.sizeBytes);
        info.appendChild(n);
        info.appendChild(m);
        const dl = document.createElement('a');
        dl.className = 'btn btn-sec';
        dl.href = '/api/download?' + new URLSearchParams({ id: f.id, token: data.token });
        dl.download = f.name;
        dl.textContent = 'Download';
        row.appendChild(info);
        row.appendChild(dl);
        sharedList.appendChild(row);
      });
    } catch {
      sharedList.innerHTML = '<div class="row-meta">Disconnected from $safeName</div>';
    }
  }

  refreshBtn.onclick = loadShared;
  loadShared();
  setInterval(loadShared, 3000);
})();
</script>
</body>
</html>"""
    }
}

