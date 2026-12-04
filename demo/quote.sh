#!/usr/bin/env bash
# Devis d'un voyage multimodal via la gateway (pricing-service).
ROOT=$(cd "$(dirname "$0")/.." && pwd)
KEY=$(grep ^GATEWAY_API_KEY "$ROOT/.env" | cut -d= -f2)
BASE=${BASE:-http://localhost:8090/api/v1}

quote() { curl -s -w '\n  -> HTTP %{http_code}\n' -X POST "$BASE/quotes" -H "X-API-Key: $KEY" \
            -H 'Content-Type: application/json' -d "$1"; }

echo "== 1. Train + avion + voiture : remise 3 modes, total 224162 attendu =="
quote '{"items":[{"mode":"RAIL","amountMinor":8000,"quantity":1},{"mode":"AIR","amountMinor":160000,"quantity":1},{"mode":"CAR","amountMinor":60000,"quantity":1}]}'
echo; echo "== 2. Train seul, 2 places : sous-total 16000, frais 320, total 16320 =="
quote '{"items":[{"mode":"RAIL","amountMinor":8000,"quantity":2}]}'
echo; echo "== 3. Liste vide : 400 attendu =="
quote '{"items":[]}'
echo; echo "== 4. Sans clé API : 401 attendu =="
curl -s -w '\n  -> HTTP %{http_code}\n' -X POST "$BASE/quotes" -H 'Content-Type: application/json' -d '{"items":[]}'
