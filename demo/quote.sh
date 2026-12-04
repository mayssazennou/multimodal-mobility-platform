#!/usr/bin/env bash
# Devis d'un voyage multimodal via la gateway (pricing-service).
ROOT=$(cd "$(dirname "$0")/.." && pwd)
KEY=$(grep ^GATEWAY_API_KEY "$ROOT/.env" | cut -d= -f2)
BASE=${BASE:-http://localhost:8090/api/v1}

quote() { curl -s -w '\n  -> HTTP %{http_code}\n' -X POST "$BASE/quotes" -H "X-API-Key: $KEY" \
            -H 'Content-Type: application/json' -d "$1"; }

echo "== 1. Train + avion + voiture : remise 3 modes, total 224162 attendu =="
quote '{"items":[{"offerId":"RAIL:RAIL-CAS-RAB-0900","origin":"Casablanca","destination":"Rabat","date":"2026-11-15","quantity":1},{"offerId":"AIR:AIR-CMN-ORY-1330","origin":"Casablanca","destination":"Paris","date":"2026-11-15","quantity":1},{"offerId":"CAR:CAR-PAR-PAR-0900","origin":"Paris","destination":"Paris","date":"2026-11-15","quantity":1}]}'
echo; echo "== 2. Train seul, 2 places : sous-total 16000, frais 320, total 16320 =="
quote '{"items":[{"offerId":"RAIL:RAIL-CAS-RAB-0900","origin":"Casablanca","destination":"Rabat","date":"2026-11-15","quantity":2}]}'
echo; echo "== 3. Liste vide : 400 attendu =="
quote '{"items":[]}'
echo; echo "== 4. Sans clé API : 401 attendu =="
curl -s -w '\n  -> HTTP %{http_code}\n' -X POST "$BASE/quotes" -H 'Content-Type: application/json' -d '{"items":[]}'
