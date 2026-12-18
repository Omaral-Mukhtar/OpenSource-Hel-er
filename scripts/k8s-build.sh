#!/usr/bin/env bash
# Build the three OpenPath images with the host Docker and load them into
# Minikube's image store. Usage: scripts/k8s-build.sh [tag]
set -euo pipefail

TAG="${1:-v1}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export PATH="$HOME/.local/bin:$PATH"
cd "$ROOT"

for pair in "api:apps/api/Dockerfile" "worker:apps/worker/Dockerfile" "web:apps/web/Dockerfile"; do
  service="${pair%%:*}"
  dockerfile="${pair#*:}"
  echo "==> building openpath/${service}:${TAG}"
  if [[ "$service" == "api" ]]; then
    # Bake the revision into the image so rolling updates are observable.
    # Deliberately ignore the local .env: only the build arg is passed.
    docker build --platform linux/amd64 --build-arg "APP_REVISION=${TAG}" \
      -t "openpath/${service}:${TAG}" -f "$dockerfile" .
  else
    docker build --platform linux/amd64 -t "openpath/${service}:${TAG}" -f "$dockerfile" .
  fi
done

for service in api worker web; do
  echo "==> loading openpath/${service}:${TAG} into Minikube"
  minikube image load "openpath/${service}:${TAG}"
done

echo "Built and loaded openpath/{api,worker,web}:${TAG}"
