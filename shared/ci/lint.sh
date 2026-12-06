#!/usr/bin/env bash
# Lint & code quality for one service. Non-zero exit = lint errors.
#   lint.sh <service>
# shellcheck source=shared/ci/common.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"
enter_service "${1:-}"
LANG_="$(service_lang "$1")"
log "lint: $1 ($LANG_)"

case "$LANG_" in
  node)
    ensure_node_deps
    npx eslint . --max-warnings=0 ;;
  python)
    ensure_python_venv
    flake8 . --tee --output-file="$REPORT_DIR/flake8.txt" ;;
  go)
    require golangci-lint
    test -z "$(gofmt -l .)" || fail "gofmt: files need formatting: $(gofmt -l .)"
    golangci-lint run --allow-parallel-runners ./... ;;
esac
log "lint passed: $1"
