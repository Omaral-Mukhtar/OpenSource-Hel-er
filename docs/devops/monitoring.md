# Prometheus & Grafana

## What is deployed

Namespace `monitoring`, Helm release `monitoring`, chart `prometheus-community/kube-prometheus-stack` pinned to `96.8.1` (`deploy/monitoring/values.yaml`):

| Component | Version | Role |
|---|---|---|
| Prometheus | v3.17.0 | Scrapes `openpath/api` `/metrics`, cAdvisor/kubelet, kube-state-metrics, node-exporter and the monitoring stack itself |
| Grafana | 13.4.0 | Serves the provisioned OpenPath dashboard |
| Alertmanager | v0.35.1 | Receives firing alerts from Prometheus (default receiver; visible in UI) |
| Prometheus Operator | v0.96.0 | Reconciles ServiceMonitor and PrometheusRule |
| kube-state-metrics | v2.21.0 | Deployment/pod/restart state metrics |
| node-exporter | v1.13.1 | Node metrics |

Values were tuned down for a single-node Minikube demo; control-plane components Minikube does not expose (`kubeEtcd`, `kubeControllerManager`, `kubeScheduler`, `kubeProxy`) are disabled, default Grafana dashboards are disabled, and Grafana has a 768 MiB memory limit (256 MiB OOM-killed Grafana 13 at startup).

Additional resources in `deploy/monitoring/`:

- `servicemonitor.yaml` — `ServiceMonitor/openpath-api` in `monitoring`, selecting Service `api` in namespace `openpath`, scraping `port: http`, `path: /metrics`, interval 15s, timeout 10s.
- `prometheus-rules.yaml` — `PrometheusRule/openpath-alerts` with the `openpath.application` group.
- `dashboards/openpath-overview.json` — Grafana dashboard `OpenPath — Application Overview`, uid `openpath-overview`. `scripts/monitoring-up.sh` creates/replaces ConfigMap `openpath-grafana-dashboard` with label `grafana_dashboard=1`; Grafana's dashboard sidecar loads it.

## Application metrics

`apps/api/src/metrics` registers a `prom-client` Registry per API process:

| Metric | Type | Labels | Meaning |
|---|---|---|---|
| `osh_http_requests_total` | counter | `method`, `route`, `status` | HTTP requests handled by the API |
| `osh_http_request_duration_seconds` | histogram | `method`, `route`, `status` | Request latency (`_bucket`, `_sum`, `_count`) |
| `process_*`, `nodejs_*` | default | — | CPU, memory, event loop, GC from `collectDefaultMetrics` |

`route` is the matched Express route pattern (for example `/health`, `/u/:handle`) or `unmatched`; raw URLs, request ids, tokens and user ids are never used as labels. The endpoint `GET /metrics` is public and protected by the same Throttler limit as other routes. `MetricsMiddleware` records requests on the response `finish` event, so error responses (4xx/5xx) are included with their final status.

## Dashboard panels

| Panel | PromQL |
|---|---|
| API scrape target (UP/DOWN/No targets) | `max(up{namespace="openpath", service="api"})` |
| Ready API / web / worker replicas | `sum(kube_deployment_status_replicas_ready{namespace="openpath", deployment="<name>"})` |
| API request rate by status | `sum by (status) (rate(osh_http_requests_total{namespace="openpath"}[1m]))` |
| API p95 latency by route | `histogram_quantile(0.95, sum by (le, route) (rate(osh_http_request_duration_seconds_bucket{namespace="openpath"}[5m])))` |
| API request rate by route | `sum by (route) (rate(osh_http_requests_total{namespace="openpath"}[5m]))` |
| API 5xx error ratio | `(sum(rate(osh_http_requests_total{namespace="openpath", status=~"5.."}[5m])) / clamp_min(sum(rate(osh_http_requests_total{namespace="openpath"}[5m])), 0.001)) or vector(0)` |
| Container CPU by pod | `sum by (pod) (rate(container_cpu_usage_seconds_total{namespace="openpath", container!="", container!="POD"}[1m]))` |
| Container memory by pod | `sum by (pod) (container_memory_working_set_bytes{namespace="openpath", container!="", container!="POD"})` |
| Pod restarts | `sum by (pod) (kube_pod_container_status_restarts_total{namespace="openpath"} and on(pod) (kube_pod_status_phase{namespace="openpath", phase="Running"} == 1))` |
| Ready replicas by deployment | `sum by (deployment) (kube_deployment_status_replicas_ready{namespace="openpath"})` |

## Alert rules

| Alert | Expression | For | Severity |
|---|---|---|---|
| `OpenPathApiDown` | `up{namespace="openpath", service="api"} == 0 or absent(up{namespace="openpath", service="api"})` | 1m | critical |
| `OpenPathApiNoReadyReplicas` | `kube_deployment_status_replicas_ready{namespace="openpath", deployment="api"} == 0` | 1m | warning |
| `OpenPathApiHigh5xxRate` | 5xx requests / total requests over 5m > 0.05 | 2m | warning |

`absent(...)` is required in `OpenPathApiDown` because scaling a Deployment to zero removes its scrape targets entirely, so `up == 0` alone never becomes true. Alertmanager uses the chart's default null receiver, so firing alerts are visible in Prometheus and Alertmanager UIs without requiring an external email/webhook account.

## Install and access

```bash
./scripts/monitoring-up.sh
kubectl -n monitoring get pods,servicemonitor,prometheusrule
kubectl -n monitoring get configmap openpath-grafana-dashboard --show-labels

# In separate terminals
kubectl -n monitoring port-forward svc/monitoring-grafana 3001:80
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-prometheus 9090:9090
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-alertmanager 9093:9093
```

Grafana: <http://localhost:3001>, user `admin`, local demo password `openpath-grafana-demo` (set `GRAFANA_ADMIN_PASSWORD` before running `monitoring-up.sh` to override; the script writes Secret `grafana-admin-credentials`, never a tracked file). Open **Dashboards → OpenPath — Application Overview**.

Generate traffic so the dashboard has data:

```bash
for i in $(seq 1 120); do
  curl -s -o /dev/null http://127.0.0.1:4000/health
  curl -s -o /dev/null http://127.0.0.1:4000/health/ready
  sleep 0.5
done
```

## Alert firing demonstration

```bash
# 1. Break the API
kubectl -n openpath scale deployment/api --replicas=0
# wait ~2 minutes: OpenPathApiDown goes PENDING -> FIRING, OpenPathApiNoReadyReplicas FIRING
curl -s http://127.0.0.1:9090/api/v1/alerts
curl -s http://127.0.0.1:9093/api/v2/alerts

# 2. Recover
kubectl -n openpath scale deployment/api --replicas=2
kubectl -n openpath rollout status deployment/api --timeout=180s
# ~45s later both alerts are inactive and both api targets are up again
```

Captured evidence:

- [`evidence/08-alert-firing.txt`](evidence/08-alert-firing.txt) — both OpenPath alerts FIRING in Prometheus and active in Alertmanager.
- [`evidence/09-alert-resolved.txt`](evidence/09-alert-resolved.txt) — scaling back to 2 replicas restores both targets (`up=1`) and clears all OpenPath alerts.
- [`evidence/10-prometheus-targets.txt`](evidence/10-prometheus-targets.txt) — two `api` targets in namespace `openpath`, both `up`.
- [`evidence/11-prometheus-rules.txt`](evidence/11-prometheus-rules.txt) — loaded rule group and expressions.
- [`evidence/12-k8s-config-and-secret-keys.txt`](evidence/12-k8s-config-and-secret-keys.txt) — non-secret ConfigMap values and Secret key names only (no secret values).
- [`evidence/13-api-metrics-sample.txt`](evidence/13-api-metrics-sample.txt) — sample of `osh_*` and default process metrics.

Screenshots:

| File | Shows |
|---|---|
| `screenshots/34-grafana-dashboard.png` | Grafana dashboard with API UP, 2 ready API replicas, request rate, p95 latency, container CPU/memory and replicas |
| `screenshots/35-prometheus-targets.png` | Prometheus Targets page |
| `screenshots/36-alert-firing.png` | Prometheus Alerts filtered to `OpenPath`, both rules FIRING |
| `screenshots/37-alertmanager-firing.png` | Alertmanager UI showing the two active alerts |
| `screenshots/38-alert-resolved.png` | Prometheus Alerts after API recovery, all three OpenPath rules INACTIVE |

## Troubleshooting

- **Grafana restarts / API timeouts**: check `kubectl -n monitoring get pods -l app.kubernetes.io/name=grafana`; if a container is OOM-killed increase `grafana.resources.limits.memory` in values (default 768Mi here) and re-run `monitoring-up.sh`.
- **Prometheus does not show the `api` target**: ServiceMonitor changes take up to ~60s to propagate into the mounted config and trigger a reload. Check `kubectl -n monitoring get servicemonitor openpath-api -o yaml` and the `prometheus` Config Secret (`prometheus.yaml.gz`) for a `serviceMonitor/monitoring/openpath-api/0` job; verify labels `namespace="openpath"`, `service="api"`.
- **`monitoring-up.sh` Helm error about TLS/certgen**: `prometheusOperator.admissionWebhooks.enabled` and `prometheusOperator.tls.enabled` must both be disabled together (already set in `values.yaml`).
- **Port-forward hangs after a pod restart**: Helm upgrade/recreate or Grafana OOM replaces the pod; kill and restart the `kubectl port-forward` process.
