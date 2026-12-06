#!/usr/bin/env bash
# Print the services (one per line) that changed between BASE and HEAD.
#
#   detect-changes.sh <base-ref>
#
# Rules:
#   * a file under <service>/ marks that service as changed;
#   * a change to shared CI code (shared/, vars/, Jenkinsfile) marks ALL services,
#     because the way every service is built may have changed;
#   * no usable base (first build, new branch) also means ALL services.
# shellcheck source=shared/ci/common.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

BASE="${1:-}"
cd "$REPO_ROOT" || exit 1
mapfile -t ALL < <(list_services)

if [[ -z "$BASE" ]] || ! git rev-parse --verify --quiet "${BASE}^{commit}" >/dev/null; then
  log "no usable base commit ('${BASE}'), selecting all services" >&2
  printf '%s\n' "${ALL[@]}"
  exit 0
fi

log "diff range: ${BASE}...HEAD" >&2
mapfile -t FILES < <(git diff --name-only "${BASE}...HEAD")
printf '  changed: %s\n' "${FILES[@]:-<none>}" >&2

for f in "${FILES[@]}"; do
  case "$f" in
    shared/*|vars/*|Jenkinsfile)
      log "shared CI file '$f' changed, selecting all services" >&2
      printf '%s\n' "${ALL[@]}"
      exit 0 ;;
  esac
done

for svc in "${ALL[@]}"; do
  if printf '%s\n' "${FILES[@]}" | grep -q "^${svc}/"; then
    echo "$svc"
  fi
done
