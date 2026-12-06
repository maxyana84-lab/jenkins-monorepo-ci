#!/usr/bin/env bash
# Shared helpers for the CI scripts. Source it, do not run it.
set -euo pipefail

REPO_ROOT="$(git -C "$(dirname "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)"
export REPO_ROOT

log()  { printf '\033[1;34m[ci]\033[0m %s\n' "$*"; }
fail() { printf '\033[1;31m[ci] ERROR:\033[0m %s\n' "$*" >&2; exit 1; }

# A "service" is any top-level folder that has a Dockerfile.
list_services() {
  find "$REPO_ROOT" -mindepth 2 -maxdepth 2 -name Dockerfile -printf '%h\n' \
    | xargs -r -n1 basename | sort
}

# Work out the language from the files the service contains.
service_lang() {
  local dir="$REPO_ROOT/$1"
  if   [[ -f "$dir/package.json" ]];     then echo node
  elif [[ -f "$dir/requirements.txt" ]]; then echo python
  elif [[ -f "$dir/go.mod" ]];           then echo go
  else fail "cannot detect language of service '$1'"
  fi
}

# Check the argument, cd into the service and prepare its report folder.
enter_service() {
  local svc="${1:-}"
  [[ -n "$svc" ]] || fail "usage: $(basename "$0") <service>"
  [[ -f "$REPO_ROOT/$svc/Dockerfile" ]] || fail "unknown service '$svc'"
  REPORT_DIR="$REPO_ROOT/reports/$svc"
  mkdir -p "$REPORT_DIR"
  export REPORT_DIR
  cd "$REPO_ROOT/$svc" || exit 1
}

# Install dependencies once per workspace (idempotent, safe to retry).
# A marker file is written only after a complete install, so an install that was
# interrupted (fail-fast abort, network error) is redone instead of trusted.
ensure_node_deps() {
  local marker
  marker="node_modules/.ci-deps-$(sha256sum package-lock.json | cut -c1-12)"
  if [[ ! -f "$marker" ]]; then
    rm -rf node_modules
    npm ci --no-audit --no-fund
    touch "$marker"
  fi
}

ensure_python_venv() {
  local marker
  marker=".venv/.ci-deps-$(cat requirements*.txt | sha256sum | cut -c1-12)"
  if [[ ! -f "$marker" ]]; then
    rm -rf .venv
    python3 -m venv .venv
    .venv/bin/pip install --disable-pip-version-check -q -r requirements-dev.txt
    touch "$marker"
  fi
  export PATH="$PWD/.venv/bin:$PATH"
}

require() { command -v "$1" >/dev/null 2>&1 || fail "'$1' is not installed on this agent"; }
