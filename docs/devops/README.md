# Part B — DevOps deliverables

This directory covers the three Part B rubrics for the OpenPath product stack:

| # | Rubric item | Runbook | Evidence |
|---|---|---|---|
| 4 | Kubernetes on Minikube: Deployments, Services, ConfigMap, Secret, probes, scaling, rolling update, rollback | [kubernetes.md](kubernetes.md) | [screenshots](../../screenshots) `29`–`33`, raw output in [`evidence/`](evidence/) |
| 5 | Prometheus & Grafana: dashboard with collected metrics and at least one alert | [monitoring.md](monitoring.md) | [screenshots](../../screenshots) `34`–`38`, raw output in [`evidence/`](evidence/) |
| 6 | Automated deployment to AWS EC2 from the pipeline with a manual approval step | [ec2.md](ec2.md) | [`.github/workflows/deploy-ec2.yml`](../../.github/workflows/deploy-ec2.yml), [`deploy/ec2/`](../../deploy/ec2/) |

## What was added

**Application instrumentation (required for meaningful application metrics):**

- `apps/api/src/metrics/` — `prom-client` registry exposed at public `GET /metrics`, with `osh_http_requests_total` and `osh_http_request_duration_seconds` labelled by method, matched route pattern and status (no raw URLs or user ids), plus default Node/process metrics.
- `apps/api/src/worker-health.ts` — tiny HTTP health endpoint (`:4001/health`) for worker probes.
- `apps/api/src/health.controller.ts` — `/health` now includes the image's `revision` (`APP_REVISION` build arg).
- `apps/web/app/healthz/route.ts` — lightweight web health endpoint used by probes.

**Kubernetes (`deploy/k8s/base/`, `scripts/k8s-*.sh`):**

- Kustomize base for namespace `openpath`, ConfigMap, Secret, Postgres StatefulSet + PVC, Redis Deployment, API (2 replicas), web, worker, Services and migrate/seed Jobs.
- Secret values are created imperatively by `scripts/k8s-secrets.sh` from the local `.env`; no secret values are committed.
- Probes: API startup/liveness `/health` + readiness `/health/ready`; web and worker `/healthz` / `/health`; Postgres `pg_isready`; Redis `redis-cli ping`.
- Scaling, rolling update and rollback commands are scripted/documented and have captured evidence.

**Monitoring (`deploy/monitoring/`, `scripts/monitoring-*.sh`):**

- `kube-prometheus-stack` chart `96.8.1` installed with Minikube-sized resource values.
- `ServiceMonitor` scraping `openpath/api` at `/metrics` every 15s.
- Grafana dashboard `OpenPath — Application Overview` (uid `openpath-overview`) with API target status, ready replicas, request rate by status/route, p95 latency, 5xx ratio, container CPU/memory, pod restarts and replicas by deployment.
- `PrometheusRule` alerts: `OpenPathApiDown`, `OpenPathApiNoReadyReplicas`, `OpenPathApiHigh5xxRate`.

**EC2 (`deploy/ec2/`, `.github/workflows/deploy-ec2.yml`):**

- One-off provisioning script for Ubuntu 24.04 LTS, security group, key pair, instance and Elastic IP.
- EC2 compose file pulling immutable GHCR images (`sha-<full commit SHA>`) with Postgres, Redis, migrate, api, worker and web.
- `docker.yml` now also publishes the full-SHA tag; `deploy-ec2.yml` runs after a successful `docker` workflow on `main`, or by manual `workflow_dispatch` for rollback, and uses the protected `production` environment (required reviewer) before SSHing to EC2, pulling, restarting and health-checking the stack.

## Quick start (local)

Prerequisites: Docker running, `kubectl`, `minikube`, `helm` in `PATH` (`~/.local/bin`), and a populated `.env` (copy `.env.example`).

```bash
# 1. Start a cluster with room for the app + monitoring stack
minikube start --driver=docker --cpus=4 --memory=6144 --addons=metrics-server

# 2. Build the three images and load them into Minikube
./scripts/k8s-build.sh v1

# 3. Deploy OpenPath (creates the Secret from .env, applies manifests, migrates)
./scripts/k8s-up.sh

# 4. Install Prometheus + Grafana, ServiceMonitor, alerts and dashboard
./scripts/monitoring-up.sh

# 5. Open the app and the UIs (separate terminals)
kubectl -n openpath port-forward svc/web 3000:3000
kubectl -n monitoring port-forward svc/monitoring-grafana 3001:80
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-prometheus 9090:9090
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-alertmanager 9093:9093
```

- App: <http://localhost:3000> (or NodePort `http://$(minikube ip):30000`; use the port-forward when testing Supabase redirects because `.env` sets `NEXT_PUBLIC_APP_URL=http://localhost:3000`).
- Grafana: <http://localhost:3001>, user `admin`, password `openpath-grafana-demo` by default (override with `GRAFANA_ADMIN_PASSWORD` before running `monitoring-up.sh`).
- Prometheus: <http://localhost:9090>; Alertmanager: <http://localhost:9093>.

Demo seed is opt-in: `SEED=true ./scripts/k8s-up.sh` runs the `prisma-seed` Job. It needs a reachable Supabase project because the seed creates Supabase Auth users. The `.env` checked out with this workspace points at a Supabase host that no longer resolves (`DNS FAIL`), so the default deploy skips the seed; the infrastructure, probes, metrics and alerts are verified without it.

## Teardown

```bash
./scripts/monitoring-down.sh   # Helm release + monitoring namespace
./scripts/k8s-down.sh          # app namespace (PVCs and Jobs)
minikube stop                  # keep the cluster for later
# minikube delete              # remove the cluster completely
```

## Notes and limits

- The monitoring stack is sized for a single-node Minikube demo (see `deploy/monitoring/values.yaml`); Grafana needs a 768 MiB limit to avoid OOM at startup.
- The app stack uses in-cluster Postgres and Redis, matching the self-contained `docker-compose.yml` demo. Supabase still provides Auth and Storage and must be reachable from the cluster for login.
- EC2 is provisioned and the stack is live at **http://32.196.239.90:3000** (instance `i-03f661d1b3e4b8525`). Verified via `evidence/15-ec2-live-verification.txt`, screenshots `39`, `41`, `42`.
- Approval-gated pipeline deployment is implemented and verified on upstream: `request-ec2-deploy.yml` opens an approval issue (`#12`) with the immutable image tag, a collaborator comments `/approve`, and `deploy-ec2.yml` verifies write access, pulls/restarts on EC2, health-checks and closes the issue. Successful deploy run: https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50388918218. Evidence: `evidence/16-ec2-approval-request-issue.txt`, `evidence/17-ec2-approval-and-pipeline-deploy.txt`, screenshots `40`, `43`, `44`. Any upstream admin can additionally add a required reviewer to the `production` environment as a second layer. See [ec2.md](ec2.md).
