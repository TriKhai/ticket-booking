# Ticket Booking – Hệ thống bán vé sự kiện chịu tải cao

Backend bán vé concert/sự kiện, trọng tâm là **tính đúng khi nhiều người mua cùng lúc**: không bán lố vé, không tạo trùng đơn, không trừ tiền hai lần.

> Trạng thái: **Mốc 1 xong** (khung dự án + xác thực). Các mốc tiếp theo ở phần Roadmap.

## Công nghệ

Java 21 · Spring Boot 4 · Spring Security (OAuth2 Resource Server, JWT HS256) · Spring Data JPA · PostgreSQL 17 · Flyway · Redis · Testcontainers · springdoc OpenAPI · Docker · GitHub Actions

## Chạy local

```bash
docker compose up -d                      # Postgres, Redis, Mailpit
cp .env.example .env                      # điền JWT_SECRET (openssl rand -base64 32)
set -a && source .env && set +a
./mvnw spring-boot:run
```

Hoặc gọn hơn, sau khi đã có `.env`: `./run.sh` (tự bật container, nạp `.env`, chạy app); `./run.sh stop` để tắt container.

- Swagger UI: http://localhost:8080/swagger-ui.html
- Email gửi ra (Mailpit): http://localhost:8025
- Test: `./mvnw verify`. Integration test cần Docker; máy không có Docker sẽ tự bỏ qua, CI luôn chạy đủ.

## Cấu trúc

Modular monolith, chia package theo domain (không chia theo tầng):

```
com.ticketbooking
├── common/   error (ProblemDetail, ErrorCode), security (JWT, SecurityConfig), config
├── user/     User, Role
├── auth/     đăng ký, đăng nhập, refresh token xoay vòng, đăng xuất
├── event/    (Mốc 2) sự kiện, hạng vé
├── booking/  (Mốc 3) giữ chỗ, chống bán lố
├── payment/  (Mốc 4) VNPay sandbox, webhook idempotent
└── ticket/   (Mốc 5) vé QR, soát vé, email qua outbox
```

Toàn bộ lược đồ DB nằm trong `src/main/resources/db/migration` (V1: user/auth, V2: lõi đặt vé). Hibernate chỉ `validate`, không tự sửa schema.

## Quy ước bắt buộc (rút ra từ các project trước)

| Quy ước | Lý do |
|---|---|
| Người dùng hiện tại **chỉ lấy từ JWT** (`@AuthenticationPrincipal Jwt`), không nhận userId/username từ URL/body | Chống IDOR, đặt hộ người khác |
| Mọi truy cập tài nguyên phải kiểm tra **quyền sở hữu** (ORGANIZER chỉ sửa event của mình…) và có test cho trường hợp người khác truy cập | Ở Hospital, API hủy/xác nhận chưa kiểm tra |
| **Giá và tổng tiền do server tính**, client chỉ gửi `ticketTypeId` và số lượng | ToyCollect nhận giá từ client |
| Đăng ký luôn là `CUSTOMER`, role khác do admin cấp | ToyCollect cho client tự chọn role |
| Lỗi nghiệp vụ → `throw BusinessException(ErrorCode)`, **không** `catch` rồi `return false` | Để transaction rollback đúng, HTTP status đúng |
| Request DTO là `record` + Bean Validation (`@Valid`) | Không nhận entity trực tiếp |
| Schema chỉ đổi qua migration Flyway mới, không sửa migration đã chạy | Thay cho `ddl-auto: update` |
| Không commit secret; config qua biến môi trường | ToyCollect/Hospital từng commit secret |
| Log bằng SLF4J, không `System.out`, **không log mật khẩu/token** | |
| Thời gian lấy từ `Clock` được inject | Test được logic hết hạn |
| Ràng buộc quan trọng đặt cả ở DB (`CHECK`, `UNIQUE`) | Code có bug thì DB vẫn chặn |
| Mỗi tính năng có test; logic đồng thời có test nhiều thread | |

## Roadmap

- [x] **Mốc 1 – Nền tảng**: Flyway, ProblemDetail, JWT access 15 phút + refresh token xoay vòng có phát hiện dùng lại, chống dò email bằng timing, Testcontainers, CI, Dockerfile.
- [ ] **Mốc 2 – Sự kiện**: CRUD event/hạng vé cho ORGANIZER (kiểm tra sở hữu), API công khai có phân trang và lọc, chỉ mở bán trong khung `sale_starts_at`–`sale_ends_at`.
- [ ] **Mốc 3 – Giữ chỗ (trọng tâm)**:
  - `UPDATE ticket_types SET available_quantity = available_quantity - :q WHERE id = :id AND available_quantity >= :q` → 0 dòng = hết vé.
  - Booking `HELD` 10 phút, header `Idempotency-Key`, giới hạn `max_per_order`.
  - Job `@Scheduled` nhả vé hết hạn (`FOR UPDATE SKIP LOCKED` để chạy nhiều instance).
  - Test: 200 thread mua 100 vé → đúng 100 booking thành công, `available_quantity = 0`.
- [ ] **Mốc 4 – Thanh toán**: VNPay sandbox, IPN kiểm tra chữ ký và số tiền, idempotent theo `provider_txn_id`, xử lý trường hợp thanh toán đến sau khi giữ chỗ đã hết hạn.
- [ ] **Mốc 5 – Vé & thông báo**: mã QR ký HMAC, soát vé chỉ thành công 1 lần, email qua transactional outbox.
- [ ] **Mốc 6 – Hiệu năng**: k6 load test, so sánh 3 cách chống bán lố (pessimistic lock / atomic UPDATE / Redis Lua), rate limit (Bucket4j), cache danh sách sự kiện bằng Redis, Prometheus + Grafana.
- [ ] **Mốc 7 – Hoàn thiện**: deploy (VPS/Render), frontend React tối giản, ERD + sơ đồ kiến trúc + GIF demo trong README, bảng kết quả load test.

## API hiện có

| Method | Path | Mô tả |
|---|---|---|
| POST | `/api/v1/auth/register` | Đăng ký (luôn là CUSTOMER), trả cặp token |
| POST | `/api/v1/auth/login` | Đăng nhập |
| POST | `/api/v1/auth/refresh` | Đổi refresh token lấy cặp token mới (token cũ mất hiệu lực) |
| POST | `/api/v1/auth/logout` | Thu hồi refresh token |
| GET | `/api/v1/users/me` | Thông tin người dùng hiện tại |
