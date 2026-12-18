#!/usr/bin/env bash
# Uninstall kube-prometheus-stack. CRDs are left in place (standard Helm
# behaviour); delete the namespace for a completely clean cluster.
set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
NAMESPACE="${NAMESPACE:-monitoring}"
RELEASE="${RELEASE:-monitoring}"

helm uninstall "$RELEASE" --namespace "$NAMESPACE" --ignore-not-found 2>/dev/null || true
kubectl delete namespace "$NAMESPACE" --ignore-not-found --wait=true
echo "Monitoring release and namespace ${NAMESPACE} removed."
