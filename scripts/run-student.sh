#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if ! command -v node >/dev/null 2>&1 && [ -x "$HOME/.local/share/internhub/node/bin/node" ]; then
  export PATH="$HOME/.local/share/internhub/node/bin:$PATH"
fi
cd student-web
exec npm start
