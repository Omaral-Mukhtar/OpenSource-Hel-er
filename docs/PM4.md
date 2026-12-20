# PM4 — Final delivery checklist

**Course:** CSE454 Advanced Software Engineering · Alamein International University
**Project:** OpenSource-helper (OpenPath)
**Repository:** <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er>

This file maps every PM4 rubric item to a real artifact in the repository.
Anything marked **human** is still required before the Canvas submission.

## Part A — Final GitHub repository

### 1. Source code and release (30 marks)

| Item | Artifact | Status |
|---|---|---|
| Complete source code in the repository | `apps/web`, `apps/api`, `apps/worker`, `packages/*`, `services/*`, `qa/*` | done |
| All Dockerfiles | `apps/web/Dockerfile`, `apps/api/Dockerfile`, `apps/worker/Dockerfile`, `services/*/Dockerfile`, `Dockerfile.worker` | done |
| Pipelines | `.github/workflows/ci.yml`, `docker.yml`, `guardrail.yml`, `request-ec2-deploy.yml`, `deploy-ec2.yml`, `Jenkinsfile` | done |
| Kubernetes manifests | `deploy/k8s/base/*`, `deploy/monitoring/*`, `scripts/k8s-*.sh`, `scripts/monitoring-*.sh` | done |
| Tagged release `v1.0.0` | <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/releases/tag/v1.0.0> | done |
| Release source zip | <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/releases/download/v1.0.0/OpenSource-helper-v1.0.0.zip> | done |
| Repository link | <https://github.com/Omaral-Mukhtar/OpenSource-Hel-er> | done |

### 2. README (20 marks)

[`README.md`](../README.md) contains:

- [x] Project title and description
- [x] Team members and services / FRs they own
- [x] Architecture diagrams (system context + containers inline, links to L2/L3/ERD/sequence diagrams)
- [x] Tech stack
- [x] Folder structure
- [x] How to run with Docker Compose and Kubernetes (Minikube), plus EC2 deployment
- [x] CI/CD pipeline and every stage (build, tests, SonarQube, GHCR publish, approval-gated EC2 deploy, Jenkins mirror)
- [x] Final sprint velocity and burndown for all sprints (`docs/Sprints/burndown-velocity.png`, `docs/Sprints/velocity.md`)
- [x] Link to the Jira board
- [ ] Link to the combined team demo video — replace `TODO_ADD_DEMO_VIDEO_LINK` in `README.md` (**human**)

## Part B — Final demo video (50 marks)

Target: **10 minutes maximum**, one combined team video, voice-over in English.
Each member explains their own part.

| Time | Segment | Owner | What to show |
|---|---|---|---|
| 0:00–0:30 | Intro and problem | Team | Title, what OpenSource-helper does, roles |
| 0:30–1:30 | Auth, profile, CV, notifications | Sondous + Abdullrahman | Sign in, profile completeness, CV upload/extraction, notifications |
| 1:30–2:30 | Discovery, ranking, selection, public profile | Mohamed | Filters, three recommendations with reasons, select issue, public profile |
| 2:30–3:30 | Onboarding, AI guide, learning, outreach | Omar + Abdelrahman | Repo/issue onboarding, AI guide refusal (no solution code), learning resources, contributor search + outreach |
| 3:30–4:30 | Progress, sync, admin AI settings | Sondous + Abdullrahman | Progress board, PR Open → Merged, admin usage and AI token/temperature limits |
| 4:30–6:00 | CI/CD pipeline | Mohamed / DevOps owner | Push a new commit → `ci` jobs (lint, contracts, unit, integration, JUnit/Mockito, SonarQube Quality Gate) → `docker` publishes to GHCR → approval issue → `/approve` → `deploy-ec2` health check |
| 6:00–7:30 | Kubernetes | DevOps owner | `kubectl get all`, probes, scale API 2→3, rolling update to v2, `rollout undo` to v1 |
| 7:30–8:30 | Monitoring | DevOps owner | Grafana dashboard, Prometheus targets, alert firing when API scaled to 0 and resolving afterwards |
| 8:30–9:30 | Code walkthrough | Each member (brief) | Point to their module/service and one test or design decision |
| 9:30–10:00 | Close | Team | Summary and links |

### Evidence already captured

| Rubric | Evidence |
|---|---|
| CI pipeline and tests | [main CI run 50563510912](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50563510912) (all 10 jobs green), `.github/workflows/ci.yml`, `screenshots/`, `docs/qa/screenshots/` |
| SonarQube | <https://sonarcloud.io/summary/overall?id=Omaral-Mukhtar_OpenSource-Hel-er>; [sonarqube job](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50563510912/job/156018485458); `docs/qa/sonarqube.md` |
| GHCR images | `ghcr.io/omaral-mukhtar/opensource-hel-er/{web,api,worker}`; `docker` run 50383636837 |
| Kubernetes scaling / rolling update / rollback | `docs/devops/kubernetes.md`, `docs/devops/evidence/01`–`07`, `screenshots/29`–`33` |
| Prometheus / Grafana dashboard and alert | `docs/devops/monitoring.md`, `docs/devops/evidence/08`–`13`, `screenshots/34`–`38` |
| Approval-gated EC2 deployment | `docs/devops/ec2.md`, `docs/devops/evidence/14`–`17`, `screenshots/39`–`44`, issue #12, run 50388918218 |

### Remaining human actions before submission

- [ ] Record and upload the combined team demo video (≤ 10 min), one section per member.
- [ ] Replace `TODO_ADD_DEMO_VIDEO_LINK` in `README.md` and in the `v1.0.0` release notes with the video link.
- [ ] `git tag -f v1.0.0` is already done; if README changes after the release, run a quick `git push origin main --tags` (or edit the release description only).
- [ ] Every member submits the same three links on Canvas: repository link, release zip link, demo video link.
