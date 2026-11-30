#!/bin/bash
set -e
SCRIPT="node C:/Users/PcVIP/Projects/autonomous-software-factory/scripts/architecture.mjs"
DRAFTS=/c/Users/PcVIP/.software-factory/architecture/adr-drafts

declare -a TITLES=(
  "Use Spring Boot (Java) for the backend API"
  "Use PostgreSQL with Flyway migrations as the primary store"
  "Expose a versioned REST API (JSON over HTTPS)"
  "Authentication: Spring Security + BCrypt + short-lived access JWT with refresh token rotation"
  "PWA stack: React + Vite with vite-plugin-pwa"
  "Android client: Kotlin + Jetpack Compose with MVVM"
  "Deploy the backend + Postgres on Railway (or Render) with Docker + GitHub Actions CI"
  "Observability v1: structured stdout logs + Spring Actuator; defer metrics and tracing"
)

declare -a FILES=(
  "01-backend-framework.json"
  "02-database.json"
  "03-api-protocol.json"
  "04-auth.json"
  "05-pwa.json"
  "06-mobile.json"
  "07-hosting.json"
  "08-observability.json"
)

for i in "${!TITLES[@]}"; do
  TITLE="${TITLES[$i]}"
  FILE="${FILES[$i]}"
  DRAFT="$DRAFTS/$FILE"

  ID=$($SCRIPT adr-create "$TITLE" | tr -d '\r\n ')
  NUMBER=$(cat /c/Users/PcVIP/.software-factory/architecture/adrs/$ID.json | python -c "import json,sys;print(json.load(sys.stdin)['number'])")

  echo "Created $ID (ADR-$NUMBER): $TITLE"

  # Patch the draft with the real id + number
  OUT="$DRAFTS/_commit_$FILE"
  python -c "
import json,sys
d=json.load(open('$DRAFT'))
d['id']='$ID'
d['number']=$NUMBER
json.dump(d,open('$OUT','w'),indent=2)
"

  $SCRIPT adr-set "$OUT"
done

echo "---"
$SCRIPT adr-list
