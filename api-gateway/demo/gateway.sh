#!/usr/bin/env bash
# Démo de la gateway : authentification, recherche agrégée, validation, panne partielle.
# Prérequis : docker compose up -d (la gateway est publiée sur le port 8090 de l'hôte).
# Variables optionnelles : BASE (URL de la gateway), KEY (clé API).

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BASE=${BASE:-http://localhost:8090}

# Clé : variable KEY, sinon GATEWAY_API_KEY du .env, sinon valeur de dev par défaut
KEY=${KEY:-$(grep -s '^GATEWAY_API_KEY=' "$ROOT/.env" | cut -d= -f2)}
KEY=${KEY:-dev-key}

pretty() {
  if command -v jq >/dev/null 2>&1; then
    jq .
  elif command -v python3 >/dev/null 2>&1; then
    python3 -m json.tool
  else
    cat
  fi
}

# search ORIGINE DESTINATION DATE  → appel avec la bonne clé
search() {
  curl -s -H "X-API-Key: $KEY" "$BASE/api/v1/search?origin=$1&destination=$2&date=$3" | pretty
}

# code HTTP seul, avec une clé donnée (vide = aucun en-tête)
status() {
  local key_header=()
  [ -n "$1" ] && key_header=(-H "X-API-Key: $1")
  curl -s -o /dev/null -w "  -> HTTP %{http_code}\n" "${key_header[@]}" "$BASE/api/v1/search?origin=$2&destination=$3&date=$4"
}

echo "== 1. Sans clé API : 401 attendu =="
status "" Casablanca Rabat 2026-11-15

echo "== 2. Mauvaise clé : 401 attendu =="
status "mauvaise-cle" Casablanca Rabat 2026-11-15

echo "== 3. Casablanca -> Rabat (rail) =="
search Casablanca Rabat 2026-11-15

echo "== 4. Casablanca -> Paris (air) =="
search Casablanca Paris 2026-11-15

echo "== 5. Paris -> Paris (autopartage) =="
search Paris Paris 2026-11-15

echo "== 6. Date invalide : 400 attendu =="
status "$KEY" A B demain

echo "== 7. Paramètre manquant : 400 attendu =="
curl -s -o /dev/null -w "  -> HTTP %{http_code}\n" -H "X-API-Key: $KEY" "$BASE/api/v1/search?origin=A&date=2026-11-15"

echo
echo "== Panne partielle (à faire à la main) =="
echo "  docker compose stop rail-bridge   # ou air-bridge, ou carshare-service"
echo "  puis relancer ce script : les recherches 3 à 5 restent en HTTP 200,"
echo "  \"unavailable\" contient le mode arrêté (RAIL, AIR ou CAR) et les autres offres sont renvoyées."
echo "  docker compose start rail-bridge  # pour remettre le service"
