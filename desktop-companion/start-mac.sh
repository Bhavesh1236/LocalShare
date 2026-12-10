#!/usr/bin/env bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if ! command -v node >/dev/null 2>&1; then
  echo "Error: Node.js 18+ is required. Install via https://nodejs.org/ or 'brew install node'."
  exit 1
fi

echo "Starting MyShare Desktop Companion for macOS..."
(sleep 1 && open "http://127.0.0.1:53319" >/dev/null 2>&1 || true) &
exec node "$SCRIPT_DIR/server.mjs"

