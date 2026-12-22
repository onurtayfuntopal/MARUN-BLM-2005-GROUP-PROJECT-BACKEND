#!/usr/bin/env bash
set -euo pipefail

BACKEND_DIR="$(cd "$(dirname "$0")" && pwd)"
FRONTEND_DIR="$(cd "${BACKEND_DIR}/../MARUN-BLM-2005-GROUP-PROJECT-FRONTEND" && pwd)"

if [[ ! -f "${BACKEND_DIR}/.env" ]]; then
  echo "Hata: ${BACKEND_DIR}/.env bulunamadı."
  echo "Önce şunu çalıştırın: cp .env.prod.example .env && nano .env"
  exit 1
fi

echo "==> Backend güncelleniyor..."
git -C "${BACKEND_DIR}" pull --ff-only

echo "==> Frontend güncelleniyor..."
git -C "${FRONTEND_DIR}" pull --ff-only

cd "${BACKEND_DIR}"

if [[ "${1:-}" == "--reset-demo" ]]; then
  echo "==> Demo verisi sıfırlanıyor (volume'lar siliniyor)..."
  docker compose -f docker-compose.yml -f docker-compose.prod.yml --profile app down -v
fi

echo "==> Servisler derleniyor ve başlatılıyor..."
docker compose -f docker-compose.yml -f docker-compose.prod.yml --profile app up -d --build --remove-orphans

echo "==> Durum:"
docker compose -f docker-compose.yml -f docker-compose.prod.yml --profile app ps
