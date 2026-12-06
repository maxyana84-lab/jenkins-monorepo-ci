#!/usr/bin/env bash
# Security scans.
#   scan.sh --secrets   secrets detection over the whole repo (gitleaks)
#   scan.sh <service>   SAST for one service (bandit / npm audit / go vet)
# shellcheck source=shared/ci/common.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

if [[ "${1:-}" == "--secrets" ]]; then
  mkdir -p "$REPO_ROOT/reports/security"
  cd "$REPO_ROOT" || exit 1
  log "secrets: gitleaks over the git history"
  if command -v gitleaks >/dev/null; then
    gitleaks detect --source . --redact --no-banner \
      --report-format json --report-path reports/security/gitleaks.json
  else
    # Fallback: the official container, if the agent has Docker but no binary.
    docker run --rm -v "$REPO_ROOT:/repo" zricethezav/gitleaks:v8.21.2 \
      detect --source /repo --redact --no-banner \
      --report-format json --report-path /repo/reports/security/gitleaks.json
  fi
  log "no secrets found"
  exit 0
fi

enter_service "${1:-}"
LANG_="$(service_lang "$1")"
log "sast: $1 ($LANG_)"

case "$LANG_" in
  node)
    ensure_node_deps
    # Fail on high/critical vulnerabilities in production dependencies.
    npm audit --omit=dev --audit-level=high ;;
  python)
    ensure_python_venv
    bandit -r app -f json -o "$REPORT_DIR/bandit.json" || true   # machine report
    bandit -r app -ll                                           # fails on medium+ issues
    ;;
  go)
    go vet ./... ;;
esac
log "sast passed: $1"
