#!/usr/bin/env bash
# Unit tests + coverage for one service.
#   test.sh <service>
# Writes into reports/<service>/:
#   junit.xml              - test results (published by the Jenkins junit step)
#   coverage.*             - machine-readable coverage (lcov / cobertura / go profile)
#   coverage-html/         - human-readable coverage report (published as HTML)
# shellcheck source=shared/ci/common.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"
enter_service "${1:-}"
LANG_="$(service_lang "$1")"
log "test: $1 ($LANG_)"
rm -rf "$REPORT_DIR/coverage-html" && mkdir -p "$REPORT_DIR/coverage-html"

case "$LANG_" in
  node)
    ensure_node_deps
    node --test --experimental-test-coverage \
      --test-coverage-exclude='test/**' --test-coverage-exclude='node_modules/**' \
      --test-reporter=spec  --test-reporter-destination=stdout \
      --test-reporter=junit --test-reporter-destination="$REPORT_DIR/junit.xml" \
      --test-reporter=lcov  --test-reporter-destination="$REPORT_DIR/coverage.lcov" \
      'test/**/*.test.js' | tee "$REPORT_DIR/test-output.txt"
    { echo '<html><body><h2>user-service coverage</h2><pre>'
      sed -n '/start of coverage report/,/end of coverage report/p' "$REPORT_DIR/test-output.txt"
      echo '</pre></body></html>'; } > "$REPORT_DIR/coverage-html/index.html" ;;
  python)
    ensure_python_venv
    pytest -q --junitxml="$REPORT_DIR/junit.xml" \
      --cov=app --cov-report=term --cov-report=xml:"$REPORT_DIR/coverage.xml" \
      --cov-report=html:"$REPORT_DIR/coverage-html" ;;
  go)
    if command -v gotestsum >/dev/null; then GOTESTSUM=(gotestsum)
    else GOTESTSUM=(go run gotest.tools/gotestsum@v1.12.0); fi
    "${GOTESTSUM[@]}" --format testname --junitfile "$REPORT_DIR/junit.xml" -- \
      -race -covermode=atomic -coverprofile="$REPORT_DIR/coverage.out" ./...
    go tool cover -func="$REPORT_DIR/coverage.out" | tail -1
    go tool cover -html="$REPORT_DIR/coverage.out" -o "$REPORT_DIR/coverage-html/index.html" ;;
esac
log "tests passed: $1"
