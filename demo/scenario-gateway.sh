#!/usr/bin/env bash
# Scénario de démonstration : réservation multimodale nominale, échec compensé, rejeu idempotent.
set -u
ROOT=$(cd "$(dirname "$0")/.." && pwd)
KEY=$(grep ^GATEWAY_API_KEY "$ROOT/.env" | cut -d= -f2)
BASE=${BASE:-http://localhost:8090/api/v1}
RUN=$(date +%s)                      # clés d'idempotence uniques à chaque exécution

pretty() { python3 -m json.tool 2>/dev/null || cat; }
book() {  # book <clé d'idempotence> <nombre de places>
  curl -s -X POST "$BASE/bookings" -H "X-API-Key: $KEY" -H "Content-Type: application/json" \
    -H "Idempotency-Key: $1" \
    -d "{\"railOfferId\":\"RAIL:RAIL-CAS-RAB-0900\",\"airOfferId\":\"AIR:AIR-CMN-ORY-1330\",\"carVehicleId\":\"CAR:CAR-PAR-PAR-0900\",\"seats\":$2}"
}
seats() {  # seats <origine> <destination>
  curl -s -H "X-API-Key: $KEY" "$BASE/search?origin=$1&destination=$2&date=2026-11-15" \
    | sed -n 's/.*"seatsAvailable":\([0-9]*\).*/\1/p' | head -1
}
stocks() { echo "  places restantes : rail=$(seats Casablanca Rabat) air=$(seats Casablanca Paris) voiture=$(seats Paris Paris)"; }

echo "== Stocks de départ =="; stocks

echo; echo "== 1. Réservation nominale (1 place) : tout confirmé =="
NOMINAL=$(book "nominal-$RUN" 1); echo "$NOMINAL" | pretty
stocks

echo; echo "== 2. Échec compensé (6 véhicules demandés, 5 disponibles) : tout annulé =="
book "echec-$RUN" 6 | pretty
stocks   # doit être identique à la ligne précédente : les étapes déjà engagées ont été compensées

echo; echo "== 3. Rejeu de la réservation nominale (même Idempotency-Key) : même sagaId, pas de doublon =="
book "nominal-$RUN" 1 | pretty
stocks   # inchangé