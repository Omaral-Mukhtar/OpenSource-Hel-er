#!/usr/bin/env bash
# Install/upgrade kube-prometheus-stack and apply OpenPath's ServiceMonitor,
# alert rules and Grafana dashboard.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export PATH="$HOME/.local/bin:$PATH"
NAMESPACE="monitoring"
RELEASE="monitoring"
CHART_VERSION="96.8.1"
GRAFANA_ADMIN_USER="${GRAFANA_ADMIN_USER:-admin}"
GRAFANA_ADMIN_PASSWORD="${GRAFANA_ADMIN_PASSWORD:-openpath-grafana-demo}"
cd "$ROOT"

kubectl get namespace "$NAMESPACE" >/dev/null 2>&1 || kubectl create namespace "$NAMESPACE"

kubectl -n "$NAMESPACE" create secret generic grafana-admin-credentials \
  --from-literal="admin-user=${GRAFANA_ADMIN_USER}" \
  --from-literal="admin-password=${GRAFANA_ADMIN_PASSWORD}" \
  --dry-run=client -o yaml | kubectl apply -f - >/dev/null

if ! helm repo list 2>/dev/null | grep -q '^prometheus-community'; then
  helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
fi
helm repo update prometheus-community >/dev/null

echo "==> installing kube-prometheus-stack ${CHART_VERSION} (first run pulls images and can take several minutes)"
helm upgrade --install "$RELEASE" prometheus-community/kube-prometheus-stack \
  --namespace "$NAMESPACE" \
  --version "$CHART_VERSION" \
  -f deploy/monitoring/values.yaml \
  --wait --timeout 15m

echo "==> applying ServiceMonitor, PrometheusRule and Grafana dashboard"
kubectl apply -f deploy/monitoring/servicemonitor.yaml
kubectl apply -f deploy/monitoring/prometheus-rules.yaml

kubectl -n "$NAMESPACE" create configmap openpath-grafana-dashboard \
  --from-file=openpath-overview.json=deploy/monitoring/dashboards/openpath-overview.json \
  --dry-run=client -o yaml | kubectl apply -f - >/dev/null
kubectl -n "$NAMESPACE" label configmap openpath-grafana-dashboard grafana_dashboard=1 --overwrite >/dev/null

echo
echo "Monitoring is installed in namespace ${NAMESPACE}."
echo "  Grafana:    kubectl -n ${NAMESPACE} port-forward svc/monitoring-grafana 3001:80"
echo "              http://localhost:3001  (user: ${GRAFANA_ADMIN_USER}; password from GRAFANA_ADMIN_PASSWORD or the local demo default)"
echo "  Prometheus: kubectl -n ${NAMESPACE} port-forward svc/monitoring-kube-prometheus-prometheus 9090:9090"
echo "              http://localhost:9090"
echo "  Alertmanager: kubectl -n ${NAMESPACE} port-forward svc/monitoring-kube-prometheus-alertmanager 9093:9093"
