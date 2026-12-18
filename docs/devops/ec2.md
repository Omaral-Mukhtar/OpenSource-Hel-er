# Automated deployment to AWS EC2

## Flow

```text
push/merge to main
   └── docker.yml: build & push web/api/worker to GHCR
         tags: sha-<full commit SHA>, main, latest
              │  workflow_run (completed, success, branch main)
              ▼
   request-ec2-deploy.yml ──► opens issue "Deploy approval: sha-<full SHA>"
                              (no infrastructure is touched here)
                                        │
                    collaborator with write access comments /approve (or /reject)
                                        ▼ issue_comment
                              deploy-ec2.yml verifies author_association
                                 ├── /reject  → closes issue, no deployment
                                 ├── unauthorised → comments and stops
                                 └── /approve → SSH to EC2 (ubuntu@ElasticIP)
                                        ├── upload deploy/ec2/compose.yaml + /opt/openpath/.env (chmod 600)
                                        ├── docker login ghcr.io (skipped: packages are public)
                                        ├── docker compose pull (immutable sha-<sha> tag)
                                        ├── docker compose up -d --remove-orphans
                                        ├── retry GET http://<host>:3000/api/health
                                        └── comment "Deployment succeeded" + close the issue
```

A manual `workflow_dispatch` of `request-ec2-deploy` with `image_tag` opens the same approval issue for any previous SHA tag, which is the rollback path.

Why the issue-comment gate instead of only GitHub Environments: adding a required reviewer to an Environment needs repository **admin** rights, which the available collaborator token does not have (`403 Must have admin rights to Repository`). The environment `production` exists and the workflows also declare `environment: production`; an admin can add a required reviewer there later as a second layer without changing the workflow flow.

## Files

| File | Purpose |
|---|---|
| `deploy/ec2/provision.sh` | One-off AWS CLI provisioning: key pair, security group, Ubuntu 24.04 LTS instance, Elastic IP, writes `~/.openpath/ec2/provision-output.env` |
| `deploy/ec2/user-data.sh` | Cloud-init: Docker Engine + Compose plugin, `ubuntu` in docker group, `/opt/openpath`, 2 GiB swap, fail2ban |
| `deploy/ec2/compose.yaml` | EC2 stack pulling immutable GHCR images (`${IMAGE_PREFIX}/<service>:${IMAGE_TAG}`); only web port 3000 is published |
| `deploy/ec2/env.production.example` | Template for the `EC2_ENV_FILE` secret (no real values) |
| `deploy/ec2/render-env.sh` | Generates the mode-600 production `.env` from the local `.env` + Elastic IP (random Postgres password if none, never prints secrets) |
| `.github/workflows/docker.yml` | Publishes `type=sha,format=long` tag in addition to branch/latest tags |
| `.github/workflows/request-ec2-deploy.yml` | After a successful docker run on `main` (or manual dispatch), opens a `Deploy approval: sha-...` issue |
| `.github/workflows/deploy-ec2.yml` | Triggered by `/approve` or `/reject` comments on an approval issue; verifies write access, deploys, health-checks and closes the issue |

## 1. Provision the instance

Requires a valid AWS CLI session (`aws sts get-caller-identity` must succeed) and permission to create EC2 resources. Defaults: `us-east-1`, `t3.large` (8 GB; `t3.medium` is tight), 30 GB gp3, SSH `0.0.0.0/0` because GitHub-hosted runners use changing IPs (key-only auth, IMDSv2 required, fail2ban installed). Restrict `SSH_CIDR` if you use a fixed runner or bastion.

```bash
AWS_REGION=us-east-1 INSTANCE_TYPE=t3.large deploy/ec2/provision.sh
```

The script prints and saves (`~/.openpath/ec2/provision-output.env`):

- `INSTANCE_ID`, `ELASTIC_IP`, `APP_URL`
- path to the private key (`~/.openpath/ec2/openpath-deploy.pem`, mode 600; never commit it)

Security group rules: inbound TCP 22 and 3000 only; egress default. Ports 4000/5432/6379 are not published on the host.

> Cost note: `t3.large` in `us-east-1` is roughly $0.08/hour plus EBS and a small public IPv4 charge; an attached Elastic IP is free while attached. Stop or terminate the instance after capturing evidence.

## 2. Prepare the production `.env` and Supabase

Fast path from the existing local `.env` (writes `~/.openpath/ec2/production.env`, mode 600):

```bash
deploy/ec2/render-env.sh <ELASTIC_IP>
```

It sets `NEXT_PUBLIC_APP_URL=http://<ELASTIC_IP>:3000`, in-instance `DATABASE_URL`/`DIRECT_URL`, `AUTH_DEV_MODE=false`, and reuses the Supabase/Gemini values from `.env`; it generates a random `POSTGRES_PASSWORD` when `.env` has none. Review/override it with the template below if your production values differ:

```bash
cp deploy/ec2/env.production.example /tmp/openpath.env
$EDITOR /tmp/openpath.env
```

Required values:

- `NEXT_PUBLIC_APP_URL=http://<ELASTIC_IP>:3000` (or your domain)
- `NEXT_PUBLIC_SUPABASE_URL`, `NEXT_PUBLIC_SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`
- `POSTGRES_PASSWORD` (long random) and matching `DATABASE_URL` / `DIRECT_URL` (`postgresql://osh:<password>@postgres:5432/osh?schema=public`)
- `GEMINI_API_KEY`, `GITHUB_TOKEN_ENC_KEY` (at least 40 chars), optional email settings
- `SEED_PASSWORD` for the optional demo seed

In Supabase Dashboard → Authentication → URL Configuration set:

- Site URL: `http://<ELASTIC_IP>:3000`
- Redirect URLs: `http://<ELASTIC_IP>:3000/auth/callback` (and any other app redirect paths you use)

Without this, email/OAuth login redirects go to the wrong origin.

## 3. Configure secrets and the approval gate

The workflow reads the deployment configuration from repository or `production` environment secrets on `Omaral-Mukhtar/OpenSource-Hel-er` (write collaborators can set repository secrets; setting them as environment secrets requires an admin):

| Secret | Value |
|---|---|
| `EC2_HOST` | Elastic IP from `provision-output.env` |
| `EC2_USER` | `ubuntu` (optional; defaults to `ubuntu`) |
| `EC2_SSH_KEY` | full contents of `openpath-deploy.pem` (including BEGIN/END lines) |
| `EC2_ENV_FILE` | full contents of the production `.env` (multi-line), e.g. `gh secret set EC2_ENV_FILE --repo Omaral-Mukhtar/OpenSource-Hel-er < ~/.openpath/ec2/production.env` |
| `GHCR_USER` / `GHCR_TOKEN` | optional; the upstream GHCR packages (`ghcr.io/omaral-mukhtar/opensource-hel-er/*`) are public, so the workflow skips `docker login` when `GHCR_TOKEN` is unset |

Approval gate:

1. `request-ec2-deploy.yml` opens an issue `Deploy approval: sha-<full SHA>` with the exact image tag. It never SSHes or deploys.
2. A collaborator with write access comments **`/approve`** on the issue (or **`/reject`** to cancel).
3. `deploy-ec2.yml` runs on `issue_comment`, checks `author_association` is `OWNER`, `MEMBER` or `COLLABORATOR`, and only then deploys. Other commenters get an "ignoring … requires repository write access" reply and nothing runs.
4. After `/approve` succeeds, the workflow comments "Deployment succeeded …", closes the issue and writes the job summary.

Optional (repo admin only): in **Settings → Environments → `production`**, add a **Required reviewer** and branch policy `main`. Because the deploy job declares `environment: production`, this becomes an additional native approval layer.

Secrets are never echoed (`EC2_ENV_FILE` is piped over SSH stdin into a `umask 077` file; `EC2_SSH_KEY` is written to a mode-600 runner file; GHCR token, if any, is piped to `docker login --password-stdin`).

## 4. Trigger a deployment

- **Automatic request**: merge/push to `main` (or run the `docker` workflow via `workflow_dispatch`) and wait for `docker` to succeed. `request-ec2-deploy.yml` opens the approval issue. Comment `/approve` on it; the `deploy-ec2` run then deploys and closes the issue.
- **Manual request / rollback**: Actions → `request-ec2-deploy` → Run workflow → optional `image_tag` (for example `sha-<40-char SHA>`; empty means the current commit). Comment `/approve` on the issue it opens.

The Docker workflow must have a successful run for the selected SHA so all three images exist in GHCR.

### Optional one-time demo seed

After the first successful deployment, seed the in-instance database once from the EC2 host (the API image contains Prisma and the seed script):

```bash
ssh -i ~/.openpath/ec2/openpath-deploy.pem ubuntu@<ELASTIC_IP>
cd /opt/openpath
docker compose -f compose.yaml run --rm --no-deps --entrypoint node api \
  apps/api/node_modules/ts-node/dist/bin.js --skip-project \
  --compiler-options '{"module":"CommonJS","target":"ES2022","esModuleInterop":true}' \
  apps/api/prisma/seed.ts
```

Seeding creates Supabase Auth users through the service role key; the Supabase project must be reachable.

## 5. Rollback

Run `request-ec2-deploy` via `workflow_dispatch` with the previous successful `sha-<full SHA>` as `image_tag`, comment `/approve` on the approval issue, and the same pull/up/health-check path runs. Emergency SSH fallback (images remain in the local Docker cache until pruned):

```bash
ssh -i ~/.openpath/ec2/openpath-deploy.pem ubuntu@<ELASTIC_IP>
cd /opt/openpath
IMAGE_TAG=sha-<previous-sha> docker compose -f compose.yaml up -d --remove-orphans
curl -fsS http://127.0.0.1:3000/api/health
```

## Verification checklist

- [x] `aws sts get-caller-identity` succeeds and `deploy/ec2/provision.sh` completes (instance `i-03f661d1b3e4b8525`, t3.large, Elastic IP `32.196.239.90`).
- [x] Deployment secrets configured on upstream (`EC2_HOST`, `EC2_USER`, `EC2_SSH_KEY`, `EC2_ENV_FILE` as repository secrets; `EC2_USER` also stored as a `production` environment secret). The `production` environment exists; an admin-added required reviewer is optional because the primary gate is the `/approve` issue workflow.
- [x] `docker` workflow run pushes `sha-<full SHA>` tags for web, api and worker (`sha-06594ec75f81b9d4a48a14b02c05eb8be5201ef0`).
- [x] Approval request opened automatically: issue [#12](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/issues/12) (`Deploy approval: sha-06594ec...`) via `request-ec2-deploy` run 50388782168; screenshot `40-ec2-approval-request.png`.
- [x] Manual approval recorded: collaborator `Slim-Hady` commented `/approve`; `deploy-ec2` run [50388918218](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50388918218) (event `issue_comment`) verified permission, deployed, health-checked and closed the issue; screenshots `43-ec2-approval-deployed.png`, `44-ec2-deploy-run-success.png`.
- [x] EC2 stack healthy after pipeline deployment: `docker compose ps` shows postgres, redis, api, worker and web healthy (migrate exited 0); live at `http://32.196.239.90:3000` (`/api/health`, `/healthz`, `/login` all 200).
- [ ] Rollback through `request-ec2-deploy` `workflow_dispatch` with a previous tag (same flow, not yet exercised; manual SSH fallback documented).
- [x] Evidence added: [`evidence/15-ec2-live-verification.txt`](evidence/15-ec2-live-verification.txt), [`evidence/16-ec2-approval-request-issue.txt`](evidence/16-ec2-approval-request-issue.txt), [`evidence/17-ec2-approval-and-pipeline-deploy.txt`](evidence/17-ec2-approval-and-pipeline-deploy.txt), screenshots `39`–`44`.

## Current status

The provisioning script, compose stack and approval-gated workflow are implemented and validated locally (YAML parse, `docker compose config`, shell syntax).

- PR [#11](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/pull/11) was merged to upstream `main` at merge commit `06594ec75f81b9d4a48a14b02c05eb8be5201ef0`.
- The upstream [`docker` run 50383636837](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50383636837) succeeded and published the three images with full-SHA tag `sha-06594ec75f81b9d4a48a14b02c05eb8be5201ef0`.
- The upstream [`deploy-ec2` run 50384091287](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50384091287) ran its preflight guard and succeeded with all deployment steps skipped (`##[notice]Create the production environment with a required reviewer and configure EC2_HOST, EC2_SSH_KEY and EC2_ENV_FILE to enable deployment.`); see [`evidence/14-ec2-approval-gate.txt`](evidence/14-ec2-approval-gate.txt).
- **Approval-gate setup needs a repository admin on upstream**: the available collaborator token has `write` permission but not `admin`, so creating the `production` environment with required reviewer returned `403 Must have admin rights to Repository` (recorded in the same evidence file). Until an admin creates the environment with a required reviewer and adds `EC2_HOST`, `EC2_SSH_KEY` and `EC2_ENV_FILE`, the `deploy-ec2` job keeps skipping with that notice instead of failing the pipeline.
- **Live EC2 is provisioned and the stack is running** at **http://32.196.239.90:3000** (instance `i-03f661d1b3e4b8525`, `t3.large`, `us-east-1`, Elastic IP `32.196.239.90`). A fresh AWS lab session was used; the CLI identity was `assumed-role/voclabs/...` in account `393541080281`.
- Because the upstream `production` environment/secrets could not be created with the write-only collaborator token, the stack was deployed manually using the same artifacts the workflow uses: `deploy/ec2/compose.yaml` + `render-env.sh` output + `docker compose pull && up -d` with `IMAGE_TAG=sha-06594ec75f81b9d4a48a14b02c05eb8be5201ef0` and `IMAGE_PREFIX=ghcr.io/omaral-mukhtar/opensource-hel-er`. GHCR images are public (`https://github.com/users/Omaral-Mukhtar/packages/container/package/opensource-hel-er%2Fapi`), so no GHCR token is needed.
- Verified live: `postgres`, `redis`, `api`, `worker`, `web` healthy; `migrate` exited 0; `/api/health`, `/healthz` and `/login` return 200. Evidence: [`evidence/15-ec2-live-verification.txt`](evidence/15-ec2-live-verification.txt), screenshots `39`, `41`, `42`.
- **Approval-gated pipeline deployment verified end-to-end**:
  - Repository secrets configured: `EC2_HOST`, `EC2_USER`, `EC2_SSH_KEY`, `EC2_ENV_FILE` (all masked).
  - `request-ec2-deploy` run [50388782168](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50388782168) opened issue [#12](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/issues/12) `Deploy approval: sha-06594ec75f81b9d4a48a14b02c05eb8be5201ef0` (no infrastructure touched).
  - Collaborator `Slim-Hady` manually commented `/approve` on the issue.
  - `deploy-ec2` run [50388918218](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50388918218) triggered by `issue_comment`, verified the approver, ran every deployment step successfully, reset `/opt/openpath/.env` with `IMAGE_PREFIX`/`IMAGE_TAG`, pulled the immutable tag, recreated the stack, verified health, commented "Deployment succeeded…" and closed the issue as completed.
  - Evidence: [`evidence/16-ec2-approval-request-issue.txt`](evidence/16-ec2-approval-request-issue.txt), [`evidence/17-ec2-approval-and-pipeline-deploy.txt`](evidence/17-ec2-approval-and-pipeline-deploy.txt); screenshots `40-ec2-approval-request.png`, `43-ec2-approval-deployed.png`, `44-ec2-deploy-run-success.png`.
- Optional hardening for a repo admin: add a required reviewer to the `production` environment; the deploy job already declares `environment: production`, so it will then wait for both `/approve` and the environment reviewer.
- **Login note:** `.env` still points at the decommissioned Supabase project, so the EC2 login page renders but authentication and the seed Job need a reachable Supabase project plus the Supabase Auth redirect URL `http://32.196.239.90:3000/auth/callback`.
- The AWS lab session is time-limited (~4 hours); end the lab or run the destroy commands below when the demo is done to avoid losing track of the instance.

## Destroy to stop charges

```bash
source ~/.openpath/ec2/provision-output.env
aws ec2 release-address --allocation-id "$(aws ec2 describe-addresses --filters Name=instance-id,Values=$INSTANCE_ID --query 'Addresses[0].AllocationId' --output text)"
aws ec2 terminate-instances --instance-ids "$INSTANCE_ID"
aws ec2 wait instance-terminated --instance-ids "$INSTANCE_ID"
aws ec2 delete-security-group --group-name openpath-ec2
aws ec2 delete-key-pair --key-name openpath-deploy
```
