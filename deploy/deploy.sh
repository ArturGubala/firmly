#!/bin/sh
# Builds the backend locally and (re)starts it on the VPS.
#
#   sh deploy/deploy.sh user@your-vps
#
# The first time, also create ~/firmly/deploy/.env on the VPS (see deploy/.env.example).
set -eu

HOST="${1:?usage: sh deploy/deploy.sh user@host}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REMOTE_DIR="firmly"

cd "$ROOT"
sh ./gradlew :server:test :server:installDist

# Keeps the repo layout (server/…, deploy/…) on the VPS, so docker-compose.yml works unchanged.
# deploy/.env is not sent and not deleted.
ssh "$HOST" "mkdir -p $REMOTE_DIR"
rsync -azR --delete \
    server/Dockerfile \
    server/build/install/ \
    deploy/docker-compose.yml \
    deploy/Caddyfile \
    "$HOST:$REMOTE_DIR/"

ssh "$HOST" "cd $REMOTE_DIR/deploy && test -f .env && docker compose up -d --build && docker compose ps"
