#!/usr/bin/env bash
# Deploy the OpenPath product stack to the current Minikube context.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export PATH="$HOME/.local/bin:$PATH"
NAMESPACE="openpath"
cd "$ROOT"

"$ROOT/scripts/k8s-secrets.sh"

echo "==> applying kustomize base"
kubectl apply -k deploy/k8s/base

echo "==> waiting for postgres"
kubectl -n "$NAMESPACE" rollout status statefulset/postgres --timeout=180s
kubectl -n "$NAMESPACE" wait --for=condition=ready pod -l app.kubernetes.io/name=postgres --timeout=180s >/dev/null

echo "==> running migrations"
kubectl -n "$NAMESPACE" delete job prisma-migrate --ignore-not-found >/dev/null
kubectl -n "$NAMESPACE" apply -f deploy/k8s/base/migrate-job.yaml
kubectl -n "$NAMESPACE" wait --for=condition=complete job/prisma-migrate --timeout=240s

kubectl -n "$NAMESPACE" delete job prisma-seed --ignore-not-found >/dev/null
if [[ "${SEED:-false}" == "true" ]]; then
  echo "==> seeding demo data"
  kubectl -n "$NAMESPACE" apply -f deploy/k8s/base/seed-job.yaml
  kubectl -n "$NAMESPACE" wait --for=condition=complete job/prisma-seed --timeout=300s
else
  echo "==> skipping demo seed (set SEED=true when Supabase Auth is reachable)"
fi

echo "==> waiting for rollouts"
kubectl -n "$NAMESPACE" rollout status deployment/api --timeout=300s
kubectl -n "$NAMESPACE" rollout status deployment/web --timeout=300s
kubectl -n "$NAMESPACE" rollout status deployment/worker --timeout=300s

echo
echo "OpenPath is deployed in namespace ${NAMESPACE}."
echo "  kubectl -n ${NAMESPACE} get all,configmap,secret,pvc"
echo "  kubectl -n ${NAMESPACE} port-forward svc/web 3000:3000   # http://localhost:3000"
echo "  or NodePort: http://$(minikube ip):30000"
