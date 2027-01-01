#!/usr/bin/env bash
# Build the React client with exact dependencies and Vite.
# Fails with a clear message when Node 22 or npm is missing.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FRONTEND_DIR="$ROOT_DIR/frontend"

if ! command -v node >/dev/null 2>&1 || ! command -v npm >/dev/null 2>&1; then
  echo "Node 22 and npm are required to build the frontend but were not found on PATH." >&2
  echo "Install Node 22 (https://nodejs.org/) and npm, then run the build again." >&2
  exit 1
fi

NODE_MAJOR="$(node -p 'process.versions.node.split(".")[0]')"
if [[ "$NODE_MAJOR" -lt 22 ]]; then
  echo "Node 22 or newer is required to build the frontend; found $(node --version)." >&2
  exit 1
fi

if [[ ! -f "$FRONTEND_DIR/package.json" || ! -f "$FRONTEND_DIR/package-lock.json" ]]; then
  echo "frontend/package.json and frontend/package-lock.json are required." >&2
  exit 1
fi

cd "$FRONTEND_DIR"
npm ci --no-audit --no-fund
npm run build
