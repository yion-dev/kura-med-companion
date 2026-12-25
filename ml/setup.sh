#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

if command -v uv >/dev/null 2>&1; then
  if [[ ! -x .venv/bin/python ]]; then
    uv venv --seed --python 3.11 .venv
  fi
  uv pip install --python .venv/bin/python --index-url https://download.pytorch.org/whl/cpu torch torchvision
  uv pip install --python .venv/bin/python -r requirements.txt
elif command -v python3.11 >/dev/null 2>&1 || command -v python3.12 >/dev/null 2>&1 || command -v python3.10 >/dev/null 2>&1; then
  PY_BIN="$(command -v python3.11 || command -v python3.12 || command -v python3.10)"
  if [[ ! -x .venv/bin/python ]]; then
    "$PY_BIN" -m venv .venv
  fi
  .venv/bin/python -m pip install --upgrade pip
  .venv/bin/python -m pip install --index-url https://download.pytorch.org/whl/cpu torch torchvision
  .venv/bin/python -m pip install -r requirements.txt
else
  echo "Python 3.10-3.12 or uv is required. Install uv or Python 3.11, then re-run ./setup.sh" >&2
  exit 1
fi

echo "Setup complete. Activate with: source ${SCRIPT_DIR}/.venv/bin/activate"
