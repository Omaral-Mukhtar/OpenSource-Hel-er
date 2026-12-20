# OpenSource-helper (OpenPath)

**An AI-guided platform that takes first-time developers from choosing a GitHub issue to a merged pull request.**

OpenSource-helper (product name **OpenPath**) connects to a developer's GitHub
account, learns their skills and experience level, and recommends the three
open-source issues that fit them best — with a short explanation of why each
one fits. After the developer selects an issue, the platform explains the
repository and the issue, links learning resources, and offers an AI guide
that answers questions **without ever writing the solution**. It follows the
issue through **In Progress → PR Open → Merged** by syncing with GitHub.
Developers and maintainers can also find active contributors and send
mentorship or recruitment requests. An Admin controls how much AI the platform
uses.

| | |
|---|---|
| **Repository** | <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er> |
| **Release** | [v1.0.0](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/releases/tag/v1.0.0) · [source zip](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/releases/download/v1.0.0/OpenSource-helper-v1.0.0.zip) |
| **Jira board** | [OpenSource-helper on Jira](https://omarsafd.atlassian.net/?continue=https%3A%2F%2Fomarsafd.atlassian.net%2Fwelcome%2Fsoftware%3FprojectId%3D10000&atlOrigin=eyJpIjoiZTRmMjczZWEwOTQzNDc5MDg3Mjk2YmVkNzI0ZmQ4OTMiLCJwIjoiamlyYS1zb2Z0d2FyZSJ9) |
| **Demo video** | [Combined team demo video (≤ 10 min)](TODO_ADD_DEMO_VIDEO_LINK) |
| **Course** | CSE454 — Advanced Software Engineering, Alamein International University |

[![ci](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/workflows/ci.yml)
[![docker](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/workflows/docker.yml/badge.svg?branch=main)](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/workflows/docker.yml)
[![guardrail-eval](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/workflows/guardrail.yml/badge.svg?branch=main)](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/workflows/guardrail.yml)

> **Demo video link:** replace `TODO_ADD_DEMO_VIDEO_LINK` with the final
> combined team video URL before Canvas submission (see `docs/PM4.md`).

---

## 1. Team members and owned services

| Member | GitHub | Services / FRs owned |
|---|---|---|
| **Omar Mokhtar Tabanga** | [@Omaral-Mukhtar](https://github.com/Omaral-Mukhtar) | FR-3 Manage CV Extraction<br>FR-9 Manage Repository Onboarding<br>FR-11 Manage AI Guide<br>FR-18 Manage Contributor Outreach |
| **Mohamed Abdelhady Mohamed** | [@Slim-Hady](https://github.com/Slim-Hady) | FR-4 Manage Issue Discovery<br>FR-5 Manage Issue Matching<br>FR-6 Manage Issue Selection<br>FR-15 Manage Public Contribution |
| **Sondous Adel Metwalli Ibrahim** | [@Sondous-Adel](https://github.com/Sondous-Adel) | FR-1 Manage Authentication<br>FR-7 Manage Saved Items<br>FR-8 Manage Progress<br>FR-13 Manage Notifications |
| **Abdullrahman Hany Mohamed Alkady** | [@abdullrahmanalkady-cmd](https://github.com/abdullrahmanalkady-cmd) | FR-2 Manage Developer Information<br>FR-16 Manage Gamification<br>FR-14 Manage Profile<br>FR-19 Manage Admin Dashboard |
| **Abdelrahman Ahmed Sayed Mohamed** | [@BeDo775](https://github.com/BeDo775) | FR-10 Manage Issue Onboarding<br>FR-12 Manage Learning Resources<br>FR-17 Manage Mentor & Contributor Search<br>FR-20 Manage AI Settings |

The same ownership maps to the design services under `services/`:
Account, Developer Profile, Issue Search, Contribution Tracking,
Onboarding & Learning, AI Guide, Community Recognition, Mentor Network,
Notification and Admin. See [`docs/pm/pm1/Docker & DB.md`](docs/pm/pm1/Docker%20%26%20DB.md).

---

## 2. Architecture diagrams

### System context (C4 level 0)

```mermaid
flowchart LR
  Dev["Developer"] --> W
  Mnt["Maintainer"] --> W
  Adm["Admin"] --> W

  subgraph SYS["OpenSource-helper (OpenPath)"]
    W["web — Next.js :3000<br/>UI + BFF proxy"]
    A["api — NestJS :4000<br/>guards · services · enqueue"]
    K["worker — BullMQ<br/>sync · notifications · CV · badges"]
    R[("Redis 7<br/>queues · cache · throttle")]
    P[("PostgreSQL 16<br/>Prisma schema")]
    W -->|"/api/* + Bearer token"| A
    A -->|"SQL"| P
    K -->|"SQL"| P
    A -->|"enqueue"| R
    K -->|"consume"| R
  end

  GH{{"GitHub API<br/>Octokit"}}
  SB{{"Supabase<br/>Auth · Storage"}}
  GM{{"Gemini<br/>LLM"}}
  EM{{"Resend<br/>email"}}
  CV{{"CV parser<br/>in-process"}}

  A -->|"HTTPS"| GH
  K -->|"HTTPS"| GH
  A -->|"JWKS · Storage"| SB
  K -->|"Storage"| SB
  A -->|"JSON schema"| GM
  K -->|"JSON schema"| GM
  A -->|"HTTPS"| EM
  K -->|"HTTPS"| EM
  A -->|"in-process"| CV
  K -->|"in-process"| CV
```

### Container view (C4 level 1)

```mermaid
flowchart TB
  Browser["Browser<br/>React 19 · TanStack Query"] --> Web["web<br/>Next.js 15 :3000<br/>UI + same-origin BFF /api/*"]
  Web -->|"Bearer access token"| API["api<br/>NestJS 11 :4000<br/>JWT/JWKS · RolesGuard · ownership"]
  API --> PG[("Postgres 16<br/>Prisma")]
  API --> Redis[("Redis 7<br/>BullMQ + cache")]
  Worker["worker<br/>8 BullMQ queues"] --> PG
  Worker --> Redis
  API --> Supabase["Supabase Auth + Storage"]
  Worker --> Supabase
  API --> GitHub["GitHub API"]
  Worker --> GitHub
  API --> Gemini["Gemini"]
  Worker --> Gemini
  API --> Email["Resend"]
  Worker --> Email
```

- **One database owner, worker shares it:** the worker is the same service as
  the API (ADR 0003). Redis is used for queues, caches and throttles only.
- **No business logic in Next:** `apps/web/app/api/[...path]/route.ts` only
  proxies to the API and attaches the user's access token.
- **Jobs never run in a request:** sync, CV extraction, notifications, badge
  evaluation and admin aggregates are BullMQ jobs with idempotency keys.

Detailed diagrams live in [`docs/engineering/diagrams/`](docs/engineering/diagrams/):

| Diagram | File |
|---|---|
| System context (L0) | [`00-context.md`](docs/engineering/diagrams/00-context.md) |
| Containers (L1) | [`01-containers.md`](docs/engineering/diagrams/01-containers.md) |
| Components (L2) | [`02-components-web.md`](docs/engineering/diagrams/02-components-web.md), [`02-components-api.md`](docs/engineering/diagrams/02-components-api.md), [`02-components-worker.md`](docs/engineering/diagrams/02-components-worker.md) |
| Classes (L3) | [`03-class-api.md`](docs/engineering/diagrams/03-class-api.md), [`03-class-web.md`](docs/engineering/diagrams/03-class-web.md) |
| ERD & data ownership | [`04-erd.md`](docs/engineering/diagrams/04-erd.md), [`data-model.md`](docs/engineering/data-model.md) |
| Redis keys | [`04-redis-keys.md`](docs/engineering/diagrams/04-redis-keys.md) |
| Traceability | [`05-traceability.md`](docs/engineering/diagrams/05-traceability.md) |
| Progress state machine | [`06-progress-state.md`](docs/engineering/diagrams/06-progress-state.md) |
| Collaboration / object design | [`07-object-contribution.md`](docs/engineering/diagrams/07-object-contribution.md), [`08-collaboration-contribution.md`](docs/engineering/diagrams/08-collaboration-contribution.md) |
| Sequence diagrams | [`sequences/`](docs/engineering/diagrams/sequences/) |

Runtime flows are in [`docs/engineering/architecture.md`](docs/engineering/architecture.md)
and [`docs/engineering/runtime-flows.md`](docs/engineering/runtime-flows.md).

---

## 3. Tech stack

| Layer | Technology | Notes |
|---|---|---|
| Monorepo | pnpm 9 workspaces, Node 22, TypeScript 5.9 | `apps/web`, `apps/api`, `packages/*`, `services/*` |
| Web | Next.js 15 App Router, React 19, Tailwind CSS, shadcn/ui, `motion`, TanStack Query, Zod | BFF proxy in `app/api/[...path]/route.ts`; Vitest |
| API | NestJS 11 (Express adapter), Prisma 6, Zod contracts | Jest unit + integration tests |
| Database | PostgreSQL 16 (Supabase in production) | Prisma migrations; one schema |
| Queue / cache | Redis 7, BullMQ 5 | 8 workers, idempotency keys, 3 retries + DLQ |
| Auth | Supabase Auth (email + GitHub OAuth), JWKS ES256 | Roles from `users.role`; ownership re-checked in services |
| AI | Google Gemini, server-side only | JSON-schema output, prompt + output guardrail + eval suite; per-user/feature limits |
| GitHub | Octokit REST | Provider token encrypted at rest with AES-256-GCM |
| Email / CV | Resend; in-process `unpdf` + `mammoth` | PDF/DOCX text extraction in worker |
| QA | Jest, Vitest, Supertest, JUnit 5 + Mockito, JaCoCo, SonarCloud | Java twin of the contribution state machine under `qa/java-domain` |
| Containers | Multi-stage Dockerfiles, Docker Compose | `web`, `api`, `worker` + 10 per-service PM1 containers |
| Kubernetes | Minikube, Kustomize, kube-prometheus-stack (Helm) | Deployments, probes, HPA-ready resources, Prometheus/Grafana/Alertmanager |
| CI/CD | GitHub Actions, Jenkinsfile mirror | Build, tests, SonarQube Quality Gate, GHCR, approval-gated EC2 deploy |
| Cloud | AWS EC2 (Ubuntu 24.04, Docker Compose) | Immutable `sha-<full SHA>` GHCR image tags |
| PM | Jira (Scrum), sprint docs | 62 stories, 219 points across 5 sprints |

---

## 4. Folder structure

```text
.
├── apps/
│   ├── web/                    Next.js UI, App Router routes, BFF proxy, healthz
│   ├── api/                    NestJS API, Prisma schema + migrations, metrics, worker bootstrap
│   │   └── src/modules/        auth, profile, cv, github, discovery, selection, onboarding,
│   │                           guide, progress, notifications, gamification, community, outreach,
│   │                           learning, admin, ai
│   └── worker/                 Worker Dockerfile
├── packages/
│   ├── contracts/              Zod request/response schemas (single source of API truth)
│   └── service-kit/            Shared runtime for the 10 PM1 design services (health, meta, tables)
├── services/                   10 per-service PM1 containers + Dockerfiles + service configs
├── deploy/
│   ├── k8s/base/               Kustomize: namespace, ConfigMap, Deployments, Services,
│   │                           Postgres StatefulSet, Redis, migrate/seed Jobs
│   ├── monitoring/             ServiceMonitor, PrometheusRule alerts, Grafana dashboard, Helm values
│   └── ec2/                    Provisioning, cloud-init, production compose + env template
├── qa/java-domain/             JUnit 5 + Mockito twin of the progress state machine, JaCoCo gate
├── db/init/                    10 databases + schemas for the PM1 per-service stack
├── docker/                     Postgres init for the main compose stack
├── supabase/                   RLS policies + SQL not owned by Prisma
├── scripts/                    k8s-*.sh, monitoring-*.sh, verify-env, smoke, seed, Jira CSV, checks
├── .github/workflows/          ci.yml, docker.yml, guardrail.yml, request-ec2-deploy.yml, deploy-ec2.yml
├── docs/                       requirements, sprints, design, ADRs, features, devops, qa, evidence
│   ├── engineering/diagrams/   context, containers, components, classes, ERD, sequences
│   ├── Sprints/                sprint plans, contracts, tests, reviews, velocity + burndown
│   ├── devops/                 Kubernetes, monitoring, EC2 runbooks + raw evidence
│   └── qa/                     JUnit/Mockito, SonarQube, Jenkins write-ups + screenshots
├── screenshots/                captured evidence images (CI, QA, K8s, monitoring, EC2)
├── docker-compose.yml          full demo stack (postgres, redis, migrate, api, worker, web)
├── docker-compose.services.yml PM1 10-service + Postgres stack
├── Jenkinsfile                 Jenkins mirror of the JUnit + SonarQube stages
├── sonar-project.properties    SonarCloud configuration + quality gate wait
├── Dockerfile.worker           Worker image (also apps/worker/Dockerfile)
├── README.md                   this file
└── AGENTS.md                   non-negotiable engineering contract
```

---

## 5. How to run the system

### 5.1 Docker Compose (quick start)

Prerequisites: Node 22, pnpm 9, Docker + Compose, and a free Supabase project
(see `dev/SETUP/01-supabase.md` in the full local setup notes). No paid service
or credit card is required.

```bash
cp .env.example .env            # fill in Supabase/Gemini/encryption values; never commit .env
pnpm install
pnpm verify:env                 # prints PASS/FAIL only, never values
docker compose up --build       # postgres + redis + migrate + api + worker + web
pnpm db:seed                    # demo accounts, skills, badges, learning content
```

Open <http://localhost:3000>. Seeded accounts (password is `SEED_PASSWORD`,
default `OpenSource!2026` — change it):

| Role | Email |
|---|---|
| Developer | `dev@osh.dev` |
| Maintainer | `maintainer@osh.dev` |
| Admin | `admin@osh.dev` |
| Opt-in mentor developer | `sam@osh.dev` |

The **golden path** (sign up → profile → three recommendations → select →
onboarding → AI guide refusal → progress → merged → admin usage) is in
[`docs/DEMO.md`](docs/DEMO.md).

For hot reload instead of containers:

```bash
./scripts/dev-services.sh up    # local Postgres + Redis
pnpm db:deploy && pnpm db:seed
pnpm dev                        # web :3000 + api :4000
pnpm dev:worker                 # worker (second terminal)
```

The per-service PM1 stack (10 services, one database each) runs with
`pnpm pm1:up` (`docker-compose.services.yml`); details are in
[`docs/pm/pm1/Docker & DB.md`](docs/pm/pm1/Docker%20%26%20DB.md).

### 5.2 Kubernetes (Minikube)

Prerequisites: Docker, `kubectl`, `minikube`, `helm`, and a populated `.env`.

```bash
# 1. Start a cluster with room for the app + monitoring stack
minikube start --driver=docker --cpus=4 --memory=6144 --addons=metrics-server

# 2. Build the web/api/worker images and load them into Minikube
./scripts/k8s-build.sh v1

# 3. Create the Secret from .env, apply manifests and run the migration Job
./scripts/k8s-up.sh
#    optional demo seed: SEED=true ./scripts/k8s-up.sh

# 4. Install Prometheus + Grafana + Alertmanager, ServiceMonitor, alerts and dashboard
./scripts/monitoring-up.sh

# 5. Open the app and dashboards (separate terminals)
kubectl -n openpath port-forward svc/web 3000:3000
kubectl -n monitoring port-forward svc/monitoring-grafana 3001:80
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-prometheus 9090:9090
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-alertmanager 9093:9093
```

| Resource | Configuration |
|---|---|
| Namespace | `openpath` |
| Deployments | `api` (2 replicas), `web` (1), `worker` (1), `redis` (1) |
| StatefulSet | `postgres` with 1 Gi PVC |
| Services | `api` ClusterIP :4000, `web` NodePort :30000 → :3000, `postgres` :5432, `redis` :6379 |
| Jobs | `prisma-migrate` (every deploy), `prisma-seed` (opt-in) |
| ConfigMap / Secret | `openpath-config` (non-secret), `openpath-secrets` (generated from `.env`, never committed) |
| Probes | API startup/liveness `/health`, readiness `/health/ready`; web `/healthz`; worker `:4001/health`; Postgres `pg_isready`; Redis `redis-cli ping` |

**Scaling, rolling update and rollback:**

```bash
# Scaling: 2 → 3 replicas and back
kubectl -n openpath scale deployment/api --replicas=3
kubectl -n openpath get pods -l app.kubernetes.io/name=api -o wide
kubectl -n openpath get endpoints api
kubectl -n openpath scale deployment/api --replicas=2

# Rolling update to v2 (APP_REVISION is baked into /health)
./scripts/k8s-build.sh v2
kubectl -n openpath annotate deployment/api kubernetes.io/change-cause="api v2 rolling update" --overwrite
kubectl -n openpath set image deployment/api api=openpath/api:v2
kubectl -n openpath rollout status deployment/api --timeout=180s
kubectl -n openpath rollout history deployment/api

# Rollback to v1
kubectl -n openpath rollout undo deployment/api
kubectl -n openpath rollout status deployment/api --timeout=180s
```

**Monitoring and alerts:** Grafana (`OpenPath — Application Overview`, uid
`openpath-overview`) shows API target status, ready replicas, request rate by
status/route, p95 latency, 5xx ratio, container CPU/memory, pod restarts and
replicas per deployment. Prometheus rules: `OpenPathApiDown`,
`OpenPathApiNoReadyReplicas`, `OpenPathApiHigh5xxRate`. To demonstrate an alert:

```bash
kubectl -n openpath scale deployment/api --replicas=0   # alerts fire after ~1-2 min
kubectl -n openpath scale deployment/api --replicas=2   # alerts resolve and targets recover
```

Runbooks and raw command evidence:
[`docs/devops/kubernetes.md`](docs/devops/kubernetes.md),
[`docs/devops/monitoring.md`](docs/devops/monitoring.md),
[`docs/devops/evidence/`](docs/devops/evidence/), screenshots `29`–`38` in
[`screenshots/`](screenshots/).

### 5.3 AWS EC2 through the approval-gated pipeline

Production uses immutable GHCR images on a single Ubuntu 24.04 EC2 instance:

1. `docker.yml` builds and pushes `web`, `api`, `worker` with
   `sha-<full 40-char commit SHA>` tags.
2. `request-ec2-deploy.yml` opens an issue
   `Deploy approval: sha-<full SHA>` after a successful `docker` run on `main`
   (or a manual `workflow_dispatch` for a chosen tag / rollback). It touches no
   infrastructure.
3. A collaborator with write access comments **`/approve`** (or **`/reject`**)
   on the issue.
4. `deploy-ec2.yml` verifies `author_association` (`OWNER`, `MEMBER` or
   `COLLABORATOR`), uploads `deploy/ec2/compose.yaml` and the production env
   over SSH, pulls `IMAGE_TAG`, runs `docker compose up -d --remove-orphans`,
   waits for `GET /api/health`, comments the result and closes the issue.
5. Rollback is the same flow with the previous `sha-<full SHA>` via
   `request-ec2-deploy` `workflow_dispatch` (or the documented SSH fallback).

Provisioning, secrets (`EC2_HOST`, `EC2_SSH_KEY`, `EC2_ENV_FILE`), Supabase
redirect URLs, verification and destroy commands:
[`docs/devops/ec2.md`](docs/devops/ec2.md). Verified approval issue: #12;
deploy run: [50388918218](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50388918218);
evidence: [`docs/devops/evidence/`](docs/devops/evidence/) `15`–`17`, screenshots
`39`–`44`.

---

## 6. CI/CD pipeline and stages

```mermaid
flowchart LR
  P["push / PR<br/>main"] --> CI["ci.yml"]
  P --> G["guardrail.yml<br/>(AI paths)"]
  CI --> L["lint-typecheck"]
  CI --> C["contracts"]
  CI --> TA["test-api (Jest)"]
  CI --> TW["test-web (Vitest)"]
  CI --> I["integration<br/>Postgres + Redis"]
  CI --> J["junit<br/>JUnit 5 + Mockito + JaCoCo gate"]
  CI --> DB["docker-build × 3<br/>(no push)"]
  J --> S["sonarqube<br/>SonarCloud Quality Gate"]
  TA --> S
  CI -->|"push to main / tag v*"| D["docker.yml<br/>publish web/api/worker"]
  D -->|"GHCR sha-full / main / 1.0.0 / latest"| R["request-ec2-deploy.yml<br/>opens approval issue"]
  R -->|"/approve by write collaborator"| E["deploy-ec2.yml<br/>SSH · pull · up · health check"]
  R -->|"/reject"| X["close issue, no deploy"]
```

| Workflow / stage | What it does | Gate / evidence |
|---|---|---|
| `.github/workflows/ci.yml` — `lint-typecheck` | pnpm install, Prisma generate, ESLint, TypeScript across workspace + service-kit build | fails on lint/type error |
| `ci.yml` — `contracts` | Vitest for `packages/contracts` Zod schemas | contract tests |
| `ci.yml` — `test-api` | Jest unit tests for the NestJS API | API unit tests |
| `ci.yml` — `test-web` | Vitest tests for web lib/helpers | web tests |
| `ci.yml` — `integration` | Postgres 16 + Redis 7 services, `prisma migrate deploy`, Supertest integration tests | ownership, roles, auth, progress, AI settings |
| `ci.yml` — `junit` | Maven `verify` on `qa/java-domain`: JUnit 5 + Mockito twin of the contribution state machine; publishes test + JaCoCo summary and artifact | **JaCoCo gate: ≥80% line, ≥70% branch** |
| `ci.yml` — `sonarqube` | Builds JaCoCo XML + API LCOV, runs SonarCloud scan (`sonar-project.properties`) with `-Dsonar.qualitygate.wait=true` | **SonarQube Quality Gate**; only on upstream `Omaral-Mukhtar/OpenSource-Hel-er` |
| `ci.yml` — `docker-build` | Builds `apps/web`, `apps/api`, `apps/worker` images (no push), matrix of 3 | image build proves Dockerfiles |
| `.github/workflows/guardrail.yml` | Runs the 15-case AI guardrail eval when AI/guide code or the eval doc changes | **100% refusal** on solution requests |
| `.github/workflows/docker.yml` | On `main`, tags `v*` or manual dispatch: matrix build and push to GHCR (`ghcr.io/omaral-mukhtar/opensource-hel-er/{web,api,worker}`) | tags: `sha-<full SHA>`, branch, semver (e.g. `1.0.0`), `latest` on main |
| `.github/workflows/request-ec2-deploy.yml` | After successful `docker` on `main` (or `workflow_dispatch` with `image_tag`): opens `Deploy approval: <tag>` issue | no infrastructure touched until approval |
| `.github/workflows/deploy-ec2.yml` | On `/approve` or `/reject` issue comment: verifies write permission, SSHes to EC2, uploads compose/env, pulls immutable tag, restarts stack, verifies `/api/health`, comments and closes issue | **manual approval gate**; environment `production`; evidence `docs/devops/evidence/16`–`17` |
| `Jenkinsfile` | Jenkins mirror of the JUnit + JaCoCo + SonarQube stages with JUnit/HTML reports | `docs/qa/jenkins.md` |
| SonarCloud | Analysis dashboard for Java + TypeScript with quality gate status | <https://sonarcloud.io/summary/overall?id=Omaral-Mukhtar_OpenSource-Hel-er> |

**Manual approval design note:** the `production` GitHub Environment exists.
Because adding a required reviewer needs repository admin rights, the primary
gate is the issue-comment workflow that verifies `author_association` in
`deploy-ec2.yml`; an admin can also add a required reviewer to `production` as
a second layer without changing the workflow.

**Pipeline evidence:**

- CI on `main` (all 10 jobs green, including the SonarQube Quality Gate): <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50563510912>
- Docker publish on `main`: <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50383636837>
- Approval request issue #12 and deploy run: <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50388918218>
- QA write-ups: [`docs/qa/sonarqube.md`](docs/qa/sonarqube.md),
  [`docs/qa/junit-mockito.md`](docs/qa/junit-mockito.md),
  [`docs/qa/jenkins.md`](docs/qa/jenkins.md),
  [`docs/PM2.md`](docs/PM2.md)
- K8s/monitoring/EC2 raw evidence: [`docs/devops/evidence/`](docs/devops/evidence/)

Local checks:

```bash
pnpm check                                            # lint + typecheck + contracts/api/web unit
pnpm --filter @osh/api test:integration -- --runInBand # integration (local osh_test DB)
pnpm guardrail:eval                                   # 15/15 refusal suite
mvn -B -f qa/java-domain/pom.xml verify               # JUnit 5 + Mockito + JaCoCo gate
pnpm smoke                                            # live web + api + roles
pnpm check:secrets                                    # before every push
```

---

## 7. Sprint velocity and final burndown

Scope: **62 stories, 219 story points** across five two-week sprints (Sprint 0
was setup, outside the 219 points).

| Sprint | Stories | Planned | Accepted | Actual velocity | Estimation error |
|---|---:|---:|---:|---:|---:|
| 0 — setup | 0 | 0 | 0 | 0 | 0 |
| 1 — foundation | 14 | 41 | 35* | 35* | 6* |
| 2 — discovery / matching | 13 | 46 | 46 | 46 | 0 |
| 3 — onboarding / guide / progress | 12 | 45 | 45 | 45 | 0 |
| 4 — sync / notifications / gamification / admin | 11 | 47 | 47 | 47 | 0 |
| 5 — community / public / learning / release | 12 | 40 | 40 | 40 | 0 |
| **Total** | **62** | **219** | **213*** | — | **6*** |

\* Sprint 1 is code-complete for all 14 stories; the 2026-10-29 review accepts
**35/41 points (12/14 stories)** because US-1.3 (password-reset email delivery)
and US-1.4 (real GitHub OAuth round-trip) depend on external provider checks
that are recorded as pending in `docs/Sprints/sprint1/03-review.md`. The other
four sprints were accepted as planned. Stories were delivered as vertical
slices; the "actual" values are acceptance-based, with elapsed time recorded in
`dev/build-log.md` and `docs/Sprints/velocity.md`.

![Sprint velocity and final burndown](docs/Sprints/burndown-velocity.png)

### Final burndown (all sprints, points remaining)

| Build day | Guideline remaining | Actual remaining |
|---:|---:|---:|
| 0 | 219 | 219 |
| 1 | 175 | 190 |
| 2 | 131 | 178 |
| 3 | 88 | 148 |
| 4 | 44 | 102 |
| 5 | 0 | 58 |
| 6 | 0 | 40 |
| 7 | 0 | 22 |
| 8 | 0 | 0 |

Full velocity analysis, estimation error and corrected plan:
[`docs/Sprints/velocity.md`](docs/Sprints/velocity.md). Sprint plans, API
contracts, test plans and reviews: [`docs/Sprints/`](docs/Sprints/). Jira
board: [OpenSource-helper on Jira](https://omarsafd.atlassian.net/?continue=https%3A%2F%2Fomarsafd.atlassian.net%2Fwelcome%2Fsoftware%3FprojectId%3D10000&atlOrigin=eyJpIjoiZTRmMjczZWEwOTQzNDc5MDg3Mjk2YmVkNzI0ZmQ4OTMiLCJwIjoiamlyYS1zb2Z0d2FyZSJ9).

---

## 8. Product rules and security

- **Roles:** Developer, Maintainer, Admin — enforced in `RolesGuard` and
  re-checked with ownership checks in every service.
- **AI guide guardrail (three layers):** system prompt + output post-filter
  (rejects code blocks/diffs/full implementations) + the 15-case eval suite.
  A prompt change without a passing eval is not done.
- **AI limits:** maximum tokens per user, temperature and usage limit are set
  by the Admin and enforced server-side before every provider call.
- **Progress is synced from GitHub:** In Progress → PR Open → Merged; events
  are idempotent and history keeps source `manual` / `sync`.
- **Opt-in public surfaces:** public profiles and mentor listings are opt-in;
  outreach recipients can accept, decline or block.
- **Secrets:** `SUPABASE_SERVICE_ROLE_KEY`, `GEMINI_API_KEY`,
  `GITHUB_CLIENT_SECRET`, `GITHUB_TOKEN_ENC_KEY` live only under `apps/api/**`
  and runtime secrets are never committed; GitHub provider tokens are
  AES-256-GCM encrypted at rest; JWTs are verified via JWKS; logs never contain
  tokens.
- **Uploads:** private Supabase Storage objects with size/type checks.

---

## 9. Documentation map

| Area | Where |
|---|---|
| Requirements (BR/CR, FR-1…20, NFR, user stories) | [`docs/requirements/`](docs/requirements/) |
| Use cases | [`docs/use-case/use-case-diagram.md`](docs/use-case/use-case-diagram.md) |
| Design system and screens | [`docs/design/design.md`](docs/design/design.md) |
| Architecture and ADRs | [`docs/engineering/`](docs/engineering/), [`decisions/`](docs/engineering/decisions/) |
| API contracts and conventions | [`docs/API.md`](docs/API.md), [`docs/Sprints/`](docs/Sprints/) |
| Feature docs (one per FR) | [`docs/features/README.md`](docs/features/README.md) |
| Demo script and accounts | [`docs/DEMO.md`](docs/DEMO.md) |
| Handbook (45-minute tour) | [`docs/HANDBOOK.md`](docs/HANDBOOK.md) |
| DevOps runbooks and evidence | [`docs/devops/README.md`](docs/devops/README.md) |
| QA (JUnit/Mockito, SonarQube, Jenkins) | [`docs/qa/`](docs/qa/), [`docs/PM2.md`](docs/PM2.md) |
| PM4 delivery checklist | [`docs/PM4.md`](docs/PM4.md) |
| Learning journal | [`docs/learning/journal.md`](docs/learning/journal.md) |
| Engineering contract | [`AGENTS.md`](AGENTS.md) |

---

## 10. Release v1.0.0

- **Tag:** [`v1.0.0`](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/releases/tag/v1.0.0)
- **Source zip:** [`OpenSource-helper-v1.0.0.zip`](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/releases/download/v1.0.0/OpenSource-helper-v1.0.0.zip)
- **Contents:** the complete monorepo at the tagged commit — applications,
  packages, per-service containers, Docker/Compose files, Kubernetes manifests,
  monitoring stack, EC2 provisioning and workflows, QA suites, tests, docs,
  evidence and screenshots.
- **Combined team demo video (≤ 10 min):** [link](TODO_ADD_DEMO_VIDEO_LINK)
  — each member explains their own part: features, code, CI/CD build → tests →
  SonarQube → GHCR, approval-gated EC2 deployment, Kubernetes scaling /
  rolling update / rollback and the Prometheus/Grafana dashboard.

---

## License and ownership

Course project, CSE454 — Advanced Software Engineering, Alamein International
University. Original specification kept as reference at
`OpenSource-helper_ Project Documentation-2.md`.
