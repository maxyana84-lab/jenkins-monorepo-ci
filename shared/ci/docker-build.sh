#!/usr/bin/env bash
# Build (and optionally push) the Docker image of one service.
#   docker-build.sh <service> <tag> [--push]
# Env:
#   DOCKER_REGISTRY   e.g. 123456789012.dkr.ecr.eu-west-1.amazonaws.com or docker.io/myteam
#   EXTRA_CA_FILE     optional CA bundle for builds behind a TLS-inspecting proxy
# shellcheck source=shared/ci/common.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"
enter_service "${1:-}"
TAG="${2:?usage: docker-build.sh <service> <tag> [--push]}"
: "${DOCKER_REGISTRY:?DOCKER_REGISTRY must be set}"
IMAGE="${DOCKER_REGISTRY}/$1:${TAG}"

ARGS=(--pull -t "$IMAGE"
      --label "org.opencontainers.image.revision=$(git rev-parse HEAD)"
      --label "org.opencontainers.image.source=${GIT_URL:-local}")
[[ -n "${EXTRA_CA_FILE:-}" ]] && ARGS+=(--secret "id=extra_ca,src=${EXTRA_CA_FILE}")

log "docker build $IMAGE"
DOCKER_BUILDKIT=1 docker build "${ARGS[@]}" .
if [[ "${3:-}" == "--push" ]]; then
  log "docker push $IMAGE"
  docker push "$IMAGE"
fi
echo "$IMAGE" >> "$REPO_ROOT/reports/images.txt"
