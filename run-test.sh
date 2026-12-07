#!/usr/bin/env bash
# Chạy test. Không cần .env hay docker compose: integration test tự bật
# Postgres/Redis bằng Testcontainers (cần Docker đang chạy, không có thì bị bỏ qua).
#
# Dùng: ./run-test.sh                       chạy toàn bộ test
#       ./run-test.sh unit                  chỉ unit test (không cần Docker, nhanh)
#       ./run-test.sh it                    chỉ integration test (cần Docker)
#       ./run-test.sh verify                giống CI: ./mvnw -B verify
#       ./run-test.sh AuthServiceTest       chạy 1 class
#       ./run-test.sh 'AuthServiceTest#login*'   chạy method theo tên/pattern
#       ./run-test.sh 'Auth*,User*'         nhiều class, phân cách bằng dấu phẩy
# Tham số thêm sau đối số đầu được chuyển thẳng cho Maven, vd: ./run-test.sh unit -o
set -euo pipefail
cd "$(dirname "$0")"

# Class dùng Testcontainers = integration test
IT_PATTERN='*IntegrationTest,TicketBookingApplicationTests'
UNIT_PATTERN='!*IntegrationTest,!TicketBookingApplicationTests'

check_docker() {
  if ! docker info >/dev/null 2>&1; then
    echo "!! Docker chưa chạy: các integration test sẽ bị BỎ QUA (skipped)." >&2
  fi
}

mode="${1:-all}"
[[ $# -gt 0 ]] && shift

case "$mode" in
  all)
    check_docker
    exec ./mvnw test "$@"
    ;;
  unit)
    exec ./mvnw test -Dtest="$UNIT_PATTERN" -Dsurefire.failIfNoSpecifiedTests=false "$@"
    ;;
  it)
    check_docker
    exec ./mvnw test -Dtest="$IT_PATTERN" -Dsurefire.failIfNoSpecifiedTests=false "$@"
    ;;
  verify)
    check_docker
    exec ./mvnw -B verify "$@"
    ;;
  -h|--help|help)
    sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
    ;;
  *)
    # Coi là tên class / pattern của Surefire
    check_docker
    exec ./mvnw test -Dtest="$mode" -Dsurefire.failIfNoSpecifiedTests=false "$@"
    ;;
esac
