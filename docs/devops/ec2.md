# Automated deployment to AWS EC2

## Flow

```text
push/merge to main
   └── docker.yml: build & push web/api/worker to GHCR
         tags: sha-<full commit SHA>, main, latest
              │  workflow_run (completed, success, branch main)
              ▼
   deploy-ec2.yml ──► job "Deploy to EC2" enters environment "production"
              │            ⏸ waits for a required reviewer approval
              ▼ (after manual approval)
   SSH to EC2 (ubuntu@ElasticIP)
      ├── upload deploy/ec2/compose.yaml and /opt/openpath/.env (chmod 600)
      ├── docker login ghcr.io (if GHCR_TOKEN set)
      ├── IMAGE_TAG=sha-<sha> docker compose pull
      ├── docker compose up -d --remove-orphans
      └── retry GET http://<host>:3000/api/health until healthy
```

A manual `workflow_dispatch` with `image_tag` runs the same approval-gated job with any previous SHA tag, which is the rollback path.

## Files

| File | Purpose |
|---|---|
| `deploy/ec2/provision.sh` | One-off AWS CLI provisioning: key pair, security group, Ubuntu 24.04 LTS instance, Elastic IP, writes `~/.openpath/ec2/provision-output.env` |
| `deploy/ec2/user-data.sh` | Cloud-init: Docker Engine + Compose plugin, `ubuntu` in docker group, `/opt/openpath`, 2 GiB swap, fail2ban |
| `deploy/ec2/compose.yaml` | EC2 stack pulling immutable GHCR images (`${IMAGE_PREFIX}/<service>:${IMAGE_TAG}`); only web port 3000 is published |
| `deploy/ec2/env.production.example` | Template for the `EC2_ENV_FILE` secret (no real values) |
| `deploy/ec2/render-env.sh` | Generates the mode-600 production `.env` from the local `.env` + Elastic IP (random Postgres password if none, never prints secrets) |
| `.github/workflows/docker.yml` | Publishes `type=sha,format=long` tag in addition to branch/latest tags |
| `.github/workflows/deploy-ec2.yml` | Approval-gated EC2 deployment workflow |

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

## 3. Configure the GitHub `production` environment and secrets

In the upstream repository (`Omaral-Mukhtar/OpenSource-Hel-er`), a repository **admin** must create the environment (GitHub returns `403 Must have admin rights to Repository` for write-only collaborators): **Settings → Environments → New environment → `production`**:

1. Add yourself as a **Required reviewer** (this creates the manual approval gate).
2. Optionally limit deployment branches to `main`.
3. Add environment secrets (Settings → Environments → production → Environment secrets):

| Secret | Value |
|---|---|
| `EC2_HOST` | Elastic IP from `provision-output.env` |
| `EC2_USER` | `ubuntu` (optional; defaults to `ubuntu`) |
| `EC2_SSH_KEY` | full contents of `openpath-deploy.pem` (including BEGIN/END lines) |
| `EC2_ENV_FILE` | full contents of the production `.env` (multi-line), e.g. `gh secret set EC2_ENV_FILE --env production --repo Omaral-Mukhtar/OpenSource-Hel-er < ~/.openpath/ec2/production.env` |
| `GHCR_USER` | GitHub username (optional; defaults to the workflow actor) |
| `GHCR_TOKEN` | PAT with `read:packages` if the GHCR packages are private; omit if packages are public |

Secrets are only exposed to the `Deploy to EC2` job after the environment reviewer approves. The workflow never echoes them (`EC2_ENV_FILE` is piped over SSH stdin into a `umask 077` file; GHCR token is piped to `docker login --password-stdin`).

## 4. Trigger a deployment

- **Automatic**: merge to `main` (or run the `docker` workflow via `workflow_dispatch`) and wait for `docker` to finish. `deploy-ec2.yml` starts via `workflow_run`, then pauses at **Waiting for review**. Open the run → **Review deployments** → approve `production` → the job SSHes to EC2.
- **Manual**: Actions → `deploy-ec2` → Run workflow → optional `image_tag` (for example `sha-<40-char SHA>`; empty means the current commit). Approve when prompted.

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

Run `deploy-ec2` via `workflow_dispatch` with the previous successful `sha-<full SHA>` as `image_tag`, approve `production`, and the same pull/up/health-check path runs. Emergency SSH fallback (images remain in the local Docker cache until pruned):

```bash
ssh -i ~/.openpath/ec2/openpath-deploy.pem ubuntu@<ELASTIC_IP>
cd /opt/openpath
IMAGE_TAG=sha-<previous-sha> docker compose -f compose.yaml up -d --remove-orphans
curl -fsS http://127.0.0.1:3000/api/health
```

## Verification checklist

- [ ] `aws sts get-caller-identity` succeeds and `deploy/ec2/provision.sh` completes; save `provision-output.env` output (redact key material).
- [ ] GitHub `production` environment shows the required reviewer and the six secrets (values hidden).
- [ ] `docker` workflow run pushes `sha-<full SHA>` tags for web, api and worker.
- [ ] `deploy-ec2` run pauses at "Waiting for review"; approval screenshot captured.
- [ ] After approval, job succeeds; `docker compose ps` on EC2 shows postgres, redis, api, worker and web healthy.
- [ ] `http://<ELASTIC_IP>:3000/api/health` returns `{"status":"ok","service":"osh-api",...}` and the web login page loads.
- [ ] Rollback `workflow_dispatch` with the previous tag completes and the health endpoint is green.
- [ ] Evidence screenshots added under `screenshots/` and referenced here.

## Current status

The provisioning script, compose stack and approval-gated workflow are implemented and validated locally (YAML parse, `docker compose config`, shell syntax).

- PR [#11](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/pull/11) was merged to upstream `main` at merge commit `06594ec75f81b9d4a48a14b02c05eb8be5201ef0`.
- The upstream [`docker` run 50383636837](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50383636837) succeeded and published the three images with full-SHA tag `sha-06594ec75f81b9d4a48a14b02c05eb8be5201ef0`.
- The upstream [`deploy-ec2` run 50384091287](https://github.com/Omaral-Mukhtar/OpenSource-Hel-er/actions/runs/50384091287) ran its preflight guard and succeeded with all deployment steps skipped (`##[notice]Create the production environment with a required reviewer and configure EC2_HOST, EC2_SSH_KEY and EC2_ENV_FILE to enable deployment.`); see [`evidence/14-ec2-approval-gate.txt`](evidence/14-ec2-approval-gate.txt).
- **Approval-gate setup needs a repository admin on upstream**: the available collaborator token has `write` permission but not `admin`, so creating the `production` environment with required reviewer returned `403 Must have admin rights to Repository` (recorded in the same evidence file). Until an admin creates the environment with a required reviewer and adds `EC2_HOST`, `EC2_SSH_KEY` and `EC2_ENV_FILE`, the `deploy-ec2` job keeps skipping with that notice instead of failing the pipeline.
- **Live AWS provisioning and deployment are pending a refreshed AWS session** (local CLI returned `ExpiredToken`) and the admin setup above; no EC2 instance or cost was created.

When ready:

1. A repo admin creates the `production` environment with a required reviewer (branch policy: `main`).
2. Run `provision.sh` → `render-env.sh <ELASTIC_IP>` and add the `production` environment secrets.
3. Run `deploy-ec2` (`workflow_dispatch` or push to `main` after a docker run) and approve the `production` deployment.

Then fill in the verification checklist and screenshots. Expected new screenshots: `39-ec2-approval-gate.png`, `40-ec2-deploy-success.png`, `41-ec2-live-app.png`.

## Destroy to stop charges

```bash
source ~/.openpath/ec2/provision-output.env
aws ec2 release-address --allocation-id "$(aws ec2 describe-addresses --filters Name=instance-id,Values=$INSTANCE_ID --query 'Addresses[0].AllocationId' --output text)"
aws ec2 terminate-instances --instance-ids "$INSTANCE_ID"
aws ec2 wait instance-terminated --instance-ids "$INSTANCE_ID"
aws ec2 delete-security-group --group-name openpath-ec2
aws ec2 delete-key-pair --key-name openpath-deploy
```
