const { app, BrowserWindow } = require("electron");
const path = require("path");
const { fork } = require("child_process");

let companionProc = null;

function startCompanion() {
  const serverPath = path.join(__dirname, "..", "desktop-companion", "server.mjs");
  companionProc = fork(serverPath, [], { silent: true });
}

function createWindow() {
  const win = new BrowserWindow({
    width: 1080,
    height: 740,
    minWidth: 380,
    minHeight: 600,
    title: "LocalShare",
    autoHideMenuBar: true,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false
    }
  });
  win.loadFile(path.join(__dirname, "..", "web", "index.html"));
}

app.whenReady().then(() => {
  startCompanion();
  createWindow();
  app.on("activate", () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on("window-all-closed", () => {
  if (companionProc) companionProc.kill();
  if (process.platform !== "darwin") app.quit();
});

