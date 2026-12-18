#!/usr/bin/env bash
# Remove the OpenPath Kubernetes namespace (and its PVCs/jobs).
set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
NAMESPACE="${NAMESPACE:-openpath}"

kubectl delete namespace "$NAMESPACE" --ignore-not-found --wait=true
echo "Namespace ${NAMESPACE} removed."
