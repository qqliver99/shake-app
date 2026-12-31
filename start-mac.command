#!/bin/sh
cd "$(dirname "$0")" || exit 1
if ! command -v node >/dev/null; then echo "Install Node.js first from https://nodejs.org then open this again."; exit 1; fi
[ -d node_modules ] || npm install --omit=dev
node local.js
