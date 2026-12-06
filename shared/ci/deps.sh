#!/usr/bin/env bash
# Install the dependencies of one service (network step, the one most likely to be flaky).
#   deps.sh <service>
# shellcheck source=shared/ci/common.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"
enter_service "${1:-}"
case "$(service_lang "$1")" in
  node)   ensure_node_deps ;;
  python) ensure_python_venv ;;
  go)     go mod download ;;
esac
log "dependencies ready: $1"
