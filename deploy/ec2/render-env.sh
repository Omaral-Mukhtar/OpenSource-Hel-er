#!/usr/bin/env bash
# Render the EC2 production .env from the local .env and an Elastic IP.
# Writes a mode-600 file (default ~/.openpath/ec2/production.env) without
# printing secret values; upload it as the EC2_ENV_FILE GitHub secret.
# Usage: deploy/ec2/render-env.sh <elastic-ip>
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PUBLIC_IP="${1:?usage: deploy/ec2/render-env.sh <elastic-ip>}"
ENV_FILE="${ENV_FILE:-$ROOT/.env}"
OUT="${OUT:-$HOME/.openpath/ec2/production.env}"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing $ENV_FILE" >&2
  exit 1
fi

read_env() {
  local key="$1" default="${2:-}" value
  value="$(grep -E "^${key}=" "$ENV_FILE" | tail -n 1 | cut -d= -f2- || true)"
  value="${value%$'\r'}"
  if [[ "$value" == \"*\" && "$value" == *\" ]]; then value="${value:1:${#value}-2}"; fi
  if [[ "$value" == \'*\' && "$value" == *\' ]]; then value="${value:1:${#value}-2}"; fi
  printf '%s' "${value:-$default}"
}

for key in NEXT_PUBLIC_SUPABASE_URL NEXT_PUBLIC_SUPABASE_ANON_KEY SUPABASE_SERVICE_ROLE_KEY; do
  if [[ -z "$(read_env "$key")" ]]; then
    echo "Missing ${key} in ${ENV_FILE}; login cannot work without it." >&2
    exit 1
  fi
done

POSTGRES_USER="osh"
POSTGRES_DB="osh"
POSTGRES_PASSWORD="$(read_env POSTGRES_PASSWORD)"
if [[ -z "$POSTGRES_PASSWORD" ]]; then
  POSTGRES_PASSWORD="$(openssl rand -hex 24)"
fi
ENCODED_PASSWORD="$(python3 -c 'import sys, urllib.parse; print(urllib.parse.quote(sys.argv[1], safe=""))' "$POSTGRES_PASSWORD")"
DATABASE_URL="postgresql://${POSTGRES_USER}:${ENCODED_PASSWORD}@postgres:5432/${POSTGRES_DB}?schema=public"

umask 077
mkdir -p "$(dirname "$OUT")"
cat > "$OUT" <<EOF
NODE_ENV=production
PORT=4000
API_URL=http://api:4000
NEXT_PUBLIC_APP_URL=http://${PUBLIC_IP}:3000
LOG_LEVEL=$(read_env LOG_LEVEL info)
NEXT_PUBLIC_SUPABASE_URL=$(read_env NEXT_PUBLIC_SUPABASE_URL)
NEXT_PUBLIC_SUPABASE_ANON_KEY=$(read_env NEXT_PUBLIC_SUPABASE_ANON_KEY)
SUPABASE_SERVICE_ROLE_KEY=$(read_env SUPABASE_SERVICE_ROLE_KEY)
SUPABASE_JWKS_URL=$(read_env SUPABASE_JWKS_URL)
STORAGE_BUCKET=$(read_env STORAGE_BUCKET cvs)
POSTGRES_USER=${POSTGRES_USER}
POSTGRES_DB=${POSTGRES_DB}
POSTGRES_PASSWORD=${POSTGRES_PASSWORD}
DATABASE_URL=${DATABASE_URL}
DIRECT_URL=${DATABASE_URL}
REDIS_URL=redis://redis:6379
WORKER_CONCURRENCY=$(read_env WORKER_CONCURRENCY 2)
WORKER_HEALTH_PORT=4001
GEMINI_API_KEY=$(read_env GEMINI_API_KEY)
GEMINI_MODEL=$(read_env GEMINI_MODEL gemini-2.5-flash)
AI_MAX_TOKENS_PER_USER=$(read_env AI_MAX_TOKENS_PER_USER 20000)
AI_TEMPERATURE=$(read_env AI_TEMPERATURE 0.4)
AI_USAGE_LIMIT_USD=$(read_env AI_USAGE_LIMIT_USD 5)
GITHUB_TOKEN_ENC_KEY=$(read_env GITHUB_TOKEN_ENC_KEY)
EMAIL_PROVIDER_API_KEY=$(read_env EMAIL_PROVIDER_API_KEY)
EMAIL_FROM=$(read_env EMAIL_FROM 'OpenSource-helper <onboarding@resend.dev>')
GITHUB_PUBLIC_FALLBACK=$(read_env GITHUB_PUBLIC_FALLBACK true)
AUTH_DEV_MODE=false
ENABLE_SCHEDULER=true
SEED_PASSWORD=$(read_env SEED_PASSWORD 'OpenSource!2026')
EOF
chmod 600 "$OUT"
echo "Wrote ${OUT} (mode 600) for ${PUBLIC_IP}:3000 (demo HTTP endpoint)"
echo "Upload it as the production environment secret: gh secret set EC2_ENV_FILE --env production --repo Omaral-Mukhtar/OpenSource-Hel-er < ${OUT}"
