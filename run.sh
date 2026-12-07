#!/usr/bin/env bash
# Chạy app ở local: bật Postgres/Redis/Mailpit → nạp .env → chạy Spring Boot.
# Dùng: ./run.sh            (Ctrl+C để dừng app; container vẫn chạy)
#       ./run.sh stop       (tắt container, dữ liệu DB vẫn giữ)
set -euo pipefail
cd "$(dirname "$0")"

if [[ "${1:-}" == "stop" ]]; then
  docker compose stop
  exit 0
fi

if [[ ! -f .env ]]; then
  echo "Chưa có .env. Chạy: cp .env.example .env  rồi điền JWT_SECRET (openssl rand -base64 32)" >&2
  exit 1
fi

echo "==> Bật Postgres, Redis, Mailpit..."
docker compose up -d --wait

echo "==> Nạp biến môi trường từ .env"
set -a
source .env
set +a

echo "==> Chạy app: Swagger http://localhost:8080/swagger-ui.html | Mailpit http://localhost:8025"
exec ./mvnw spring-boot:run "$@"
