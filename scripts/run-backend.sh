#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
exec java -jar backend/target/internhub-backend.jar
