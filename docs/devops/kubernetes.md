# Kubernetes on Minikube

## Topology

```text
namespace openpath
├── Deployment/api (2 replicas) ── Service/api ClusterIP :4000
├── Deployment/web (1 replica)  ── Service/web NodePort 30000 :3000
├── Deployment/worker (1 replica, health :4001, no Service)
├── Deployment/redis            ── Service/redis ClusterIP :6379
├── StatefulSet/postgres + PVC  ── Service/postgres ClusterIP :5432
├── Job/prisma-migrate (runs once per deploy)
├── Job/prisma-seed (opt-in, SEED=true)
├── ConfigMap/openpath-config   (non-secret env)
└── Secret/openpath-secrets     (created from local .env, never committed)
```

Manifests live in [`deploy/k8s/base/`](../../deploy/k8s/base) and are applied with `kubectl apply -k deploy/k8s/base`. The migrate/seed Jobs are applied separately by `scripts/k8s-up.sh` after Postgres is ready so they do not race the database.

### Manifest summary

| File | Objects |
|---|---|
| `namespace.yaml` | Namespace `openpath` |
| `configmap.yaml` | ConfigMap `openpath-config` (non-secret runtime settings; no `DATABASE_URL`/keys) |
| `postgres.yaml` | Service `postgres`, StatefulSet `postgres` with 1 Gi PVC and `pg_isready` probes |
| `redis.yaml` | Service `redis`, Deployment `redis` with `redis-cli ping` probes |
| `services.yaml` | Service `api` (ClusterIP :4000), Service `web` (NodePort 30000) |
| `api.yaml` | Deployment `api`, 2 replicas, RollingUpdate maxUnavailable 0 / maxSurge 1, wait-for-postgres init container, startup/readiness/liveness probes, resource requests/limits, non-root security context |
| `web.yaml` | Deployment `web`, probes on `/healthz`, RollingUpdate |
| `worker.yaml` | Deployment `worker`, wait-for-postgres init container, probes on `:4001/health`, scheduler disabled |
| `migrate-job.yaml` | Job `prisma-migrate` running `prisma migrate deploy` |
| `seed-job.yaml` | Job `prisma-seed` (only when `SEED=true`) |

### Probes

| Workload | Startup | Readiness | Liveness |
|---|---|---|---|
| api | `GET /health` :4000 (30 × 2s) | `GET /health/ready` :4000 (DB check) | `GET /health` :4000 |
| web | `GET /healthz` :3000 | `GET /healthz` :3000 | `GET /healthz` :3000 |
| worker | `GET /health` :4001 | `GET /health` :4001 | `GET /health` :4001 |
| postgres | — | `pg_isready -U osh -d osh` | `pg_isready` (delay 20s) |
| redis | — | `redis-cli ping` | `redis-cli ping` |

Captured pod descriptions: [`evidence/02-api-pod-probes.txt`](evidence/02-api-pod-probes.txt), [`03-web-pod-probes.txt`](evidence/03-web-pod-probes.txt), [`04-worker-pod-probes.txt`](evidence/04-worker-pod-probes.txt). Screenshot: `screenshots/30-k8s-probes.png`.

## Secrets

`scripts/k8s-secrets.sh` reads `.env` and runs `kubectl create secret generic openpath-secrets --dry-run=client | kubectl apply`. It stores `POSTGRES_PASSWORD`, in-cluster `DATABASE_URL`/`DIRECT_URL` (`postgres:5432`), `SEED_PASSWORD`, Supabase keys, `GEMINI_API_KEY`, `GITHUB_TOKEN_ENC_KEY` and `EMAIL_PROVIDER_API_KEY`. Values are never printed. The ConfigMap contains only non-secret settings; the `.env` file and generated Secret are excluded from Git.

## Commands

```bash
# Build images and load them into Minikube's image store
./scripts/k8s-build.sh v1          # openpath/{api,worker,web}:v1
./scripts/k8s-build.sh v2          # only api needs v2 for the rollout demo

# Deploy (secret + manifests + migrate + rollout wait)
./scripts/k8s-up.sh
SEED=true ./scripts/k8s-up.sh      # also run the seed Job (needs reachable Supabase)

# Inspect
kubectl -n openpath get all,configmap,secret,pvc
kubectl -n openpath describe pod -l app.kubernetes.io/name=api

# Access
kubectl -n openpath port-forward svc/web 3000:3000     # http://localhost:3000
curl http://$(minikube ip):30000/healthz
curl http://$(minikube ip):30000/api/health

# Remove
./scripts/k8s-down.sh
```

Minikube image-pull note: on networks where `gcr.io` is slow, start Minikube with the Docker Hub base image mirror and skip the preload tarball; `k8s-build.sh` loads the app images explicitly, so preload is not needed:

```bash
docker pull kicbase/stable:v0.0.51
minikube start --driver=docker --cpus=4 --memory=6144 --addons=metrics-server \
  --base-image=kicbase/stable:v0.0.51 --preload=false
```

## Scaling

```bash
kubectl -n openpath scale deployment/api --replicas=3
kubectl -n openpath rollout status deployment/api
kubectl -n openpath get pods -l app.kubernetes.io/name=api -o wide
kubectl -n openpath get endpoints api
kubectl -n openpath get deployment api
kubectl -n openpath scale deployment/api --replicas=2
```

Evidence: [`evidence/05-scaling-api-3-replicas.txt`](evidence/05-scaling-api-3-replicas.txt) — `api 3/3`, three pods and three endpoint addresses behind Service `api`. Screenshot: `screenshots/31-k8s-scaling.png`.

## Rolling update

The API image bakes `APP_REVISION` (`ARG` in `apps/api/Dockerfile`) into `GET /health`, so the served revision is visible while verifying a rollout.

```bash
# build/load v2
docker build --platform linux/amd64 --build-arg APP_REVISION=v2 \
  -t openpath/api:v2 -f apps/api/Dockerfile .
minikube image load openpath/api:v2

kubectl -n openpath annotate deployment/api kubernetes.io/change-cause="api v2 rolling update" --overwrite
kubectl -n openpath set image deployment/api api=openpath/api:v2
kubectl -n openpath rollout status deployment/api --timeout=180s
kubectl -n openpath rollout history deployment/api
curl -sS http://$(minikube ip):30000/api/health   # returns "revision":"v2"
```

Evidence: [`evidence/06-rolling-update-v2.txt`](evidence/06-rolling-update-v2.txt) (pods captured mid-rollout; new ReplicaSet scaling up before old pods terminate), [`evidence/06b-api-health-after-v2.txt`](evidence/06b-api-health-after-v2.txt). Screenshot: `screenshots/32-k8s-rolling-update.png`.

## Rollback

```bash
kubectl -n openpath rollout undo deployment/api
kubectl -n openpath rollout status deployment/api --timeout=180s
kubectl -n openpath get deployment api -o wide    # openpath/api:v1
kubectl -n openpath rollout history deployment/api
curl -sS http://$(minikube ip):30000/api/health   # returns "revision":"v1"
```

Evidence: [`evidence/07-rollback-v1.txt`](evidence/07-rollback-v1.txt). Screenshot: `screenshots/33-k8s-rollback.png`.

## Kubernetes screenshots

| File | Shows |
|---|---|
| `screenshots/29-k8s-workloads.png` | Pods, Services, Deployments, ReplicaSets, StatefulSet, Job, ConfigMap, Secret and PVC |
| `screenshots/30-k8s-probes.png` | Probe configuration from `kubectl describe pod` |
| `screenshots/31-k8s-scaling.png` | API scaled to 3 replicas with three endpoints |
| `screenshots/32-k8s-rolling-update.png` | `set image` to v2, rollout status, history, `/api/health` showing `revision:v2` |
| `screenshots/33-k8s-rollback.png` | `rollout undo` back to v1 and `/api/health` showing `revision:v1` |

The terminal screenshots are rendered from the raw captured command outputs in [`evidence/`](evidence/) so the text and the images stay in sync.

## Troubleshooting

- **`ImagePullBackOff` for `openpath/*`**: run `./scripts/k8s-build.sh v1`; the manifests use `imagePullPolicy: IfNotPresent` and expect local images.
- **API pods crash before Postgres** (historical first-boot behaviour): the manifests now include a `wait-for-postgres` init container; `k8s-up.sh` also waits for the Postgres StatefulSet before migrating. Keep the Job out of the kustomize base so it never races on first apply.
- **Seed Job fails with `ENOTFOUND <project>.supabase.co`**: the configured Supabase project is unreachable/deleted. Login and seeding need a valid Supabase project; the default deploy skips seeding with `SEED=false`.
- **README's Supabase login on Minikube**: use `kubectl port-forward svc/web 3000:3000` so the origin remains `http://localhost:3000`, matching `NEXT_PUBLIC_APP_URL` and Supabase redirect settings. The NodePort still works for `/healthz` and `/api/health`.
