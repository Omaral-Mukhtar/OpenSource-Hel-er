#!/usr/bin/env bash
# Create/update the openpath-secrets Secret from the local .env file.
# Secret values never touch Git or stdout. DATABASE_URL/DIRECT_URL point at the
# in-cluster postgres Service, not at localhost.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export PATH="$HOME/.local/bin:$PATH"
ENV_FILE="${ENV_FILE:-$ROOT/.env}"
NAMESPACE="${NAMESPACE:-openpath}"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing $ENV_FILE (copy .env.example and fill it first)" >&2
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

POSTGRES_USER="osh"
POSTGRES_DB="osh"
POSTGRES_PASSWORD="$(read_env POSTGRES_PASSWORD osh_dev_password)"
DATABASE_URL="postgresql://${POSTGRES_USER}:${POSTGRES_PASSWORD}@postgres:5432/${POSTGRES_DB}?schema=public"

kubectl create namespace "$NAMESPACE" --dry-run=client -o yaml | kubectl apply -f - >/dev/null

kubectl -n "$NAMESPACE" create secret generic openpath-secrets \
  --from-literal="POSTGRES_PASSWORD=${POSTGRES_PASSWORD}" \
  --from-literal="DATABASE_URL=${DATABASE_URL}" \
  --from-literal="DIRECT_URL=${DATABASE_URL}" \
  --from-literal="SEED_PASSWORD=$(read_env SEED_PASSWORD 'OpenSource!2026')" \
  --from-literal="NEXT_PUBLIC_SUPABASE_URL=$(read_env NEXT_PUBLIC_SUPABASE_URL)" \
  --from-literal="NEXT_PUBLIC_SUPABASE_ANON_KEY=$(read_env NEXT_PUBLIC_SUPABASE_ANON_KEY)" \
  --from-literal="SUPABASE_SERVICE_ROLE_KEY=$(read_env SUPABASE_SERVICE_ROLE_KEY)" \
  --from-literal="SUPABASE_JWKS_URL=$(read_env SUPABASE_JWKS_URL)" \
  --from-literal="GEMINI_API_KEY=$(read_env GEMINI_API_KEY)" \
  --from-literal="GITHUB_TOKEN_ENC_KEY=$(read_env GITHUB_TOKEN_ENC_KEY)" \
  --from-literal="EMAIL_PROVIDER_API_KEY=$(read_env EMAIL_PROVIDER_API_KEY)" \
  --dry-run=client -o yaml | kubectl apply -f - >/dev/null

echo "Secret openpath-secrets applied in namespace ${NAMESPACE} (values not printed)."
