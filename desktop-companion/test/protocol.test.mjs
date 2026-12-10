import assert from "node:assert/strict";
import crypto from "node:crypto";
import dgram from "node:dgram";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import {
  createMyShareCompanion,
  detectDeviceType,
  probePeer,
  sanitizeFilename,
  sendFilesToPeer
} from "../server.mjs";

test("detectDeviceType maps win32 and darwin cleanly", () => {
  assert.equal(detectDeviceType("win32"), "WINDOWS");
  assert.equal(detectDeviceType("darwin"), "MACOS");
  assert.equal(detectDeviceType("linux"), "DESKTOP");
});

test("sanitizeFilename blocks path traversal and control characters", () => {
  assert.equal(sanitizeFilename("../../etc/passwd"), "passwd");
  assert.equal(sanitizeFilename("..\\..\\Users\\evil.exe"), "evil.exe");
  assert.equal(sanitizeFilename("photo<1>:test?.jpg"), "photo_1__test_.jpg");
  assert.equal(sanitizeFilename("..."), "file");
});

test("Dual-protocol server handles probe, streaming binary transfer, HTTP iOS upload/download, and UI endpoints", async () => {
  const tempDir = await fs.mkdtemp(path.join(os.tmpdir(), "myshare-test-"));
  const testDiscoveryPort = 54318;
  const companion = createMyShareCompanion({
    peerPort: 0,
    uiPort: 0,
    discoveryPort: testDiscoveryPort,
    enableUdp: true,
    deviceName: "TestMacWindowsNode",
    shortCode: "777",
    deviceType: "MACOS",
    downloadsDir: tempDir
  });

  const info = await companion.start();
  try {
    // 1. Binary TCP probe
    const probe = await probePeer("127.0.0.1", info.peerPort);
    assert.equal(probe.name, "TestMacWindowsNode");
    assert.equal(probe.shortCode, "777");
    assert.equal(probe.deviceType, "MACOS");

    // 2. Binary TCP file delivery (mixed memory buffer + streamed filePath) + SHA-256 verification
    const sourceDiskFile = path.join(tempDir, "source-disk.dat");
    const diskBytes = crypto.randomBytes(128 * 1024 + 55);
    await fs.writeFile(sourceDiskFile, diskBytes);

    const payloadA = Buffer.from("Hello Android & macOS from MyShare binary stream!");
    const sendResult = await sendFilesToPeer({
      host: "127.0.0.1",
      port: info.peerPort,
      senderName: "Pixel 9 Pro",
      senderDeviceId: "android-pixel-1",
      senderDeviceType: "PHONE",
      files: [
        { name: "../traversal/hello.txt", mimeType: "text/plain", buffer: payloadA },
        { name: "streamed.dat", mimeType: "application/octet-stream", filePath: sourceDiskFile }
      ]
    });

    assert.equal(sendResult.files.length, 2);
    assert.deepEqual(await fs.readFile(path.join(tempDir, "hello.txt")), payloadA);
    assert.deepEqual(await fs.readFile(path.join(tempDir, "streamed.dat")), diskBytes);

    // 3. HTTP protocol on the same port (iOS Safari / Chrome upload & download)
    const stagedPayload = Buffer.from("Downloadable PDF/Image for iPhone Safari");
    const staged = companion.stageFileForBrowser({
      name: "for-iphone.txt",
      mimeType: "text/plain",
      buffer: stagedPayload
    });

    const infoRes = await fetch(`http://127.0.0.1:${info.peerPort}/api/info`);
    assert.equal(infoRes.status, 200);
    const infoJson = await infoRes.json();
    assert.equal(infoJson.app, "MyShare");
    assert.equal(infoJson.sharedCount, 1);

    const sharedRes = await fetch(`http://127.0.0.1:${info.peerPort}/api/shared`);
    const sharedJson = await sharedRes.json();
    assert.equal(sharedJson.files[0].id, staged.id);

    const dlRes = await fetch(
      `http://127.0.0.1:${info.peerPort}/api/download?id=${encodeURIComponent(staged.id)}&token=${encodeURIComponent(sharedJson.token)}`
    );
    assert.equal(dlRes.status, 200);
    assert.deepEqual(Buffer.from(await dlRes.arrayBuffer()), stagedPayload);

    const iosPhoto = Buffer.from("PNG_DATA_FROM_IPHONE_SAFARI");
    const offerRes = await fetch(`http://127.0.0.1:${info.peerPort}/api/offer`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        senderName: "iPhone 16 Pro",
        deviceType: "IPHONE",
        files: [{ fileId: "ios_1", name: "IMG_001.png", sizeBytes: iosPhoto.length, mimeType: "image/png" }]
      })
    });
    const offerJson = await offerRes.json();
    assert.equal(offerJson.accepted, true);

    const uploadRes = await fetch(
      `http://127.0.0.1:${info.peerPort}/api/upload?sessionId=${encodeURIComponent(offerJson.sessionId)}&token=${encodeURIComponent(offerJson.sessionToken)}&fileId=ios_1`,
      {
        method: "POST",
        headers: { "Content-Type": "application/octet-stream" },
        body: iosPhoto
      }
    );
    const uploadJson = await uploadRes.json();
    assert.equal(uploadJson.ok, true);
    assert.deepEqual(await fs.readFile(path.join(tempDir, "IMG_001.png")), iosPhoto);

    // 4. UDP peer beacon ingestion & Desktop UI local control endpoints
    const udpSender = dgram.createSocket("udp4");
    const beacon = Buffer.from(
      JSON.stringify({
        app: "MyShare",
        deviceId: "mock-android-udp",
        name: "Motorola Edge 60",
        shortCode: "321",
        port: info.peerPort,
        deviceType: "PHONE",
        tls: false,
        fp: "",
        isReceiving: true
      }),
      "utf8"
    );
    await new Promise((resolve) => udpSender.send(beacon, 0, beacon.length, testDiscoveryPort, "127.0.0.1", resolve));
    udpSender.close();
    await new Promise((resolve) => setTimeout(resolve, 60));

    const uiStateRes = await fetch(`http://127.0.0.1:${info.uiPort}/api/local/state`);
    const uiState = await uiStateRes.json();
    assert.ok(uiState.peers.some((p) => p.deviceId === "mock-android-udp" && p.shortCode === "321"));

    const uiProbeRes = await fetch(`http://127.0.0.1:${info.uiPort}/api/local/probe`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ host: "127.0.0.1", port: info.peerPort })
    });
    const uiProbeJson = await uiProbeRes.json();
    assert.equal(uiProbeJson.ok, true);
    assert.equal(uiProbeJson.peer.shortCode, "777");

    // Stage raw binary from Control UI, verify downloadable via LAN HTTP, then clear
    const stageRawRes = await fetch(
      `http://127.0.0.1:${info.uiPort}/api/local/stage-raw?name=staged-mac.txt&mime=text/plain`,
      { method: "POST", body: Buffer.from("mac-ios-bridge") }
    );
    const stageRawJson = await stageRawRes.json();
    assert.equal(stageRawJson.ok, true);
    const sharedAfterStage = await (await fetch(`http://127.0.0.1:${info.peerPort}/api/shared`)).json();
    assert.ok(sharedAfterStage.files.some((f) => f.id === stageRawJson.id));
    await fetch(`http://127.0.0.1:${info.uiPort}/api/local/stage/clear`, { method: "POST" });
    const sharedAfterClear = await (await fetch(`http://127.0.0.1:${info.peerPort}/api/shared`)).json();
    assert.equal(sharedAfterClear.files.length, 0);

    // Stage raw binary from Control UI + send batch back to self over TCP
    const rawChunk = Buffer.from("UI raw staged file payload");
    const batchUp = await fetch(
      `http://127.0.0.1:${info.uiPort}/api/local/upload-temp?batchId=b1&name=batch.txt&mime=text/plain`,
      { method: "POST", body: rawChunk }
    );
    assert.equal((await batchUp.json()).ok, true);

    const batchSend = await fetch(`http://127.0.0.1:${info.uiPort}/api/local/send-batch`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ host: "127.0.0.1", port: info.peerPort, batchId: "b1" })
    });
    const batchSendJson = await batchSend.json();
    assert.equal(batchSendJson.ok, true);
    assert.deepEqual(await fs.readFile(path.join(tempDir, "batch.txt")), rawChunk);
  } finally {
    await companion.stop();
    await fs.rm(tempDir, { recursive: true, force: true });
  }
});
