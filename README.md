# Ticket Booking – Hệ thống bán vé sự kiện

Backend bán vé concert/sự kiện. Trọng tâm là **tính đúng khi nhiều người mua cùng lúc**: không bán lố vé, không tạo trùng đơn, không ghi nhận thanh toán hai lần, mỗi vé chỉ soát được một lần.

## Điểm kỹ thuật chính

| Vấn đề | Cách giải quyết |
|---|---|
| 200 người tranh 100 vé | Trừ vé bằng 1 câu `UPDATE ... SET available = available - :q WHERE available >= :q`. 0 dòng được cập nhật = hết vé. DB có thêm `CHECK (available_quantity >= 0)` |
| Bấm "Đặt vé" 2 lần / mạng gửi lại | Header `Idempotency-Key` + `UNIQUE (user_id, idempotency_key)`. Cùng key cùng nội dung → trả lại booking cũ; cùng key khác nội dung → `422` |
| Giữ chỗ mà không trả tiền | Booking `HELD` 10 phút. Job `@Scheduled` nhả vé hết hạn, dùng `FOR UPDATE SKIP LOCKED` để chạy được nhiều instance |
| VNPay gọi IPN nhiều lần | Kiểm chữ ký HMAC-SHA512, kiểm số tiền, `UNIQUE (provider, provider_txn_id)`. Đổi trạng thái bằng `UPDATE ... WHERE status = 'HELD'` nên chỉ một lần thắng |
| Thanh toán đến sau khi giữ chỗ đã hết hạn | Còn vé → trừ lại và `PAID`; hết vé → `REFUNDED` |
| Làm giả mã vé | Mã QR ký HMAC, sửa 1 ký tự là sai chữ ký |
| 2 cổng quét cùng 1 vé | `UPDATE tickets SET status = 'CHECKED_IN' WHERE id = ? AND status = 'ISSUED'` → đúng 1 cổng thành công |
| Gửi email trong transaction (rollback vẫn gửi, SMTP chậm làm treo giao dịch) | Transactional Outbox: ghi sự kiện cùng transaction nghiệp vụ, job gửi sau, retry backoff luỹ thừa, quá 5 lần thì dừng (dead letter) |
| Đăng nhập nhiều nơi, đổi quyền/khoá tài khoản | JWT access 15 phút + refresh token xoay vòng có phát hiện dùng lại; `token_version` để thu hồi mọi phiên ngay lập tức |

## Công nghệ

Java 21 · Spring Boot 4 · Spring Security (OAuth2 Resource Server, JWT HS256) · Spring Data JPA · PostgreSQL 17 · Flyway · Redis · MapStruct · ZXing (QR) · Spring Mail · Testcontainers · springdoc OpenAPI · Docker · GitHub Actions

## Chạy local

Cần: JDK 21, Docker.

```bash
cp .env.example .env      # điền các biến bên dưới
./run.sh                  # bật Postgres/Redis/Mailpit, nạp .env, chạy app
./run.sh stop             # tắt container (dữ liệu vẫn giữ)
```

| Biến | Ý nghĩa |
|---|---|
| `JWT_SECRET` | Khoá ký JWT, `openssl rand -base64 32` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Tài khoản ADMIN tạo lúc khởi động (mật khẩu ≥ 12 ký tự) |
| `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` | Tài khoản VNPay sandbox (https://sandbox.vnpayment.vn/devreg/) |
| `TICKET_SIGNING_SECRET` | Khoá ký mã QR vé, khác `JWT_SECRET` |

| Địa chỉ | Dùng để |
|---|---|
| http://localhost:8080/swagger-ui.html | Swagger UI |
| http://localhost:8025 | Mailpit: xem email gửi ra (vé QR, đặt lại mật khẩu, hoàn tiền) |
| http://localhost:8080/actuator/health | Health check |

### Test

```bash
./run-test.sh              # toàn bộ
./run-test.sh unit         # chỉ unit test, không cần Docker
./run-test.sh it           # chỉ integration test (Testcontainers, cần Docker)
./run-test.sh verify       # giống CI
./run-test.sh 'TicketIntegrationTest'   # 1 class
```

Có test đồng thời cho: nhiều người tranh vé, gửi trùng `Idempotency-Key`, 5 IPN cùng lúc, IPN đua với job hết hạn, 2 cổng quét cùng 1 vé.

## Kiến trúc

Modular monolith, chia package theo nghiệp vụ. Mỗi module chỉ mở một lớp public cho module khác gọi; không module nào đọc/ghi bảng của module khác.

```
com.ticketbooking
├── common/   lỗi (ProblemDetail, ErrorCode), bảo mật (JWT, SecurityConfig), outbox, phân trang
├── auth/     đăng ký, đăng nhập, refresh token, đổi/quên mật khẩu
├── user/     người dùng, role, quản trị tài khoản
├── admin/    thống kê cho admin
├── event/    địa điểm, thể loại, sự kiện, hạng vé, phân công staff, tồn kho vé
├── booking/  giữ chỗ, idempotency, job hết hạn
├── payment/  VNPay: tạo link có chữ ký, IPN
└── ticket/   phát hành vé QR, email, soát vé
```

Module giao tiếp qua lời gọi trực tiếp tới lớp public hoặc qua Spring event:

```
payment ──gọi──► BookingPayments      (booking trả được không? đánh dấu PAID)
booking ──gọi──► TicketInventory      (trừ / nhả vé)
event   ──phát─► EventCancelled       ──► booking: huỷ HELD, hoàn tiền PAID
booking ──phát─► BookingPaid          ──► ticket: phát hành vé + email
booking ──phát─► BookingRefunded      ──► payment: đánh dấu hoàn tiền; ticket: huỷ vé + email
```

Lược đồ DB, ràng buộc và vòng đời trạng thái: [docs/DATABASE.md](docs/DATABASE.md).

### Vòng đời booking

```
HELD ──IPN thành công──► PAID ──huỷ sự kiện──► REFUNDED
 │  ──user huỷ / huỷ sự kiện──► CANCELLED
 └─ ──hết 10 phút──► EXPIRED ──IPN muộn, còn vé──► PAID
                             ──IPN muộn, hết vé──► REFUNDED
```

## Vai trò

| Role | Có được bằng cách | Làm được gì |
|---|---|---|
| `CUSTOMER` | Tự đăng ký | Xem sự kiện, đặt vé, thanh toán, xem vé của mình |
| `ORGANIZER` | ADMIN cấp | Tạo/sửa/công bố/huỷ sự kiện **của mình**, phân công STAFF, soát vé |
| `STAFF` | ADMIN cấp | Xem sự kiện được phân công, soát vé của sự kiện đó |
| `ADMIN` | Tạo lúc khởi động từ `ADMIN_EMAIL`/`ADMIN_PASSWORD` | Quản lý user, địa điểm, thể loại, xem/huỷ mọi sự kiện, thống kê |

## API

Tiền tố chung: `/api/v1`. Trừ các API ghi "Công khai", mọi request cần header `Authorization: Bearer <accessToken>`.
API danh sách trả về trang `{content, page, size, totalElements, totalPages}`, nhận `?page=0&size=20&sort=field,asc`.

### 1. Xác thực & tài khoản

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| POST | `/auth/register` | Công khai | Đăng ký (luôn là CUSTOMER), trả cặp token. `201` |
| POST | `/auth/login` | Công khai | Đăng nhập, trả cặp token |
| POST | `/auth/refresh` | Công khai | Đổi refresh token lấy cặp mới; token cũ mất hiệu lực |
| POST | `/auth/logout` | Công khai | Thu hồi refresh token. `204` |
| POST | `/auth/forgot-password` | Công khai | Gửi email đặt lại mật khẩu. Luôn `204`, kể cả email không tồn tại |
| POST | `/auth/reset-password` | Công khai | Đặt mật khẩu mới bằng token trong email. `204` |
| GET | `/users/me` | Đã đăng nhập | Thông tin người dùng hiện tại |
| PUT | `/users/me` | Đã đăng nhập | Đổi họ tên |
| PUT | `/users/me/password` | Đã đăng nhập | Đổi mật khẩu, trả token mới; các máy khác bị đăng xuất |

```jsonc
// POST /auth/register
{ "email": "a@x.com", "password": "12345678", "fullName": "Nguyễn Văn A" }
// POST /auth/login
{ "email": "a@x.com", "password": "12345678" }
// → { "accessToken": "...", "refreshToken": "...", "tokenType": "Bearer", "expiresIn": 900 }
// POST /auth/refresh, /auth/logout
{ "refreshToken": "..." }
// PUT /users/me/password
{ "currentPassword": "12345678", "newPassword": "87654321" }
// POST /auth/forgot-password
{ "email": "a@x.com" }
// POST /auth/reset-password   (token lấy từ link trong Mailpit)
{ "token": "...", "newPassword": "newpass123" }
```

### 2. Danh mục & sự kiện công khai

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| GET | `/categories` | Công khai | Thể loại đang dùng (seed: CONCERT, FESTIVAL, THEATER, SPORT, WORKSHOP) |
| GET | `/venues?q=&city=` | Công khai | Địa điểm đang dùng |
| GET | `/venues/{id}` | Công khai | Chi tiết địa điểm |
| GET | `/events` | Công khai | Tìm sự kiện đã công bố |
| GET | `/events/{id}` | Công khai | Chi tiết sự kiện + hạng vé + số vé còn |

Tham số `GET /events`: `q`, `city`, `venueId`, `categoryCodes=CONCERT,FESTIVAL`, `priceFrom`, `priceTo`, `from`, `to` (ISO-8601, vd `2027-01-01T00:00:00Z`), `onlyAvailable=true`, `page`, `size`, `sort=startsAt,asc`.

### 3. Organizer – quản lý sự kiện

Quyền: `ORGANIZER`, chỉ thao tác trên sự kiện của chính mình (sự kiện của người khác → `404`).

| Method | Path | Mô tả |
|---|---|---|
| POST | `/organizer/events` | Tạo sự kiện (`DRAFT`), có thể kèm hạng vé. `201` |
| GET | `/organizer/events?status=&q=` | Sự kiện của tôi |
| GET | `/organizer/events/{id}` | Chi tiết |
| PUT | `/organizer/events/{id}` | Sửa (gửi kèm `version` để chống ghi đè → `409 CONCURRENT_MODIFICATION`) |
| DELETE | `/organizer/events/{id}` | Xoá, chỉ khi còn `DRAFT`. `204` |
| POST | `/organizer/events/{id}/publish` | Công bố (cần ≥ 1 hạng vé) |
| POST | `/organizer/events/{id}/cancel` | Huỷ: booking `HELD` → `CANCELLED`, `PAID` → `REFUNDED`, vé → `VOIDED`, gửi email hoàn tiền |
| POST | `/organizer/events/{id}/ticket-types` | Thêm hạng vé. `201` |
| PUT | `/organizer/events/{id}/ticket-types/{ticketTypeId}` | Sửa tên, giá, số vé tối đa mỗi đơn |
| PATCH | `/organizer/events/{id}/ticket-types/{ticketTypeId}/quantity` | Tăng/giảm tổng số vé (`delta`), không giảm dưới số đã bán |
| DELETE | `/organizer/events/{id}/ticket-types/{ticketTypeId}` | Xoá hạng vé chưa ai đặt. `204` |

```jsonc
// POST /organizer/events   (saleStartsAt < saleEndsAt <= startsAt; startsAt ở tương lai)
{
  "title": "Rock Night 2027",
  "description": "...",
  "venueId": "<id địa điểm>",
  "categoryIds": [1],
  "startsAt": "2027-06-01T12:00:00Z",
  "saleStartsAt": "2026-12-01T00:00:00Z",
  "saleEndsAt": "2027-05-31T00:00:00Z",
  "ticketTypes": [
    { "name": "VIP", "price": 1500000, "totalQuantity": 100, "maxPerOrder": 4 },
    { "name": "Thường", "price": 500000, "totalQuantity": 500, "maxPerOrder": 10 }
  ]
}
// PATCH .../quantity
{ "delta": 50 }
```

### 4. Phân công staff

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| GET | `/organizer/staff?q=` | ORGANIZER | Tìm tài khoản STAFF để phân công (tối đa 20) |
| GET | `/organizer/events/{id}/staff` | ORGANIZER (chủ sự kiện) | Danh sách staff của sự kiện |
| PUT | `/organizer/events/{id}/staff` | ORGANIZER (chủ sự kiện) | Thay toàn bộ danh sách: `{ "userIds": ["..."] }` |
| GET | `/staff/events` | STAFF | Sự kiện tôi được phân công |
| GET | `/staff/events/{id}` | STAFF | Chi tiết sự kiện được phân công |

### 5. Đặt vé

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| POST | `/bookings` | Đã đăng nhập | Giữ chỗ 10 phút. **Bắt buộc** header `Idempotency-Key` (1–64 ký tự). `201` tạo mới, `200` nếu gửi lại cùng key |
| GET | `/bookings/me` | Đã đăng nhập | Booking của tôi |
| GET | `/bookings/{id}` | Chủ booking | Chi tiết |
| POST | `/bookings/{id}/cancel` | Chủ booking | Huỷ booking đang `HELD`, nhả vé |

```jsonc
// POST /bookings   Header: Idempotency-Key: 5b1d...(uuid bất kỳ)
{ "eventId": "<id>", "items": [ { "ticketTypeId": "<id>", "quantity": 2 } ] }
```

### 6. Thanh toán VNPay

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| POST | `/bookings/{id}/payment-url` | Chủ booking | Tạo link VNPay có chữ ký: `{ "paymentUrl": "..." }` |
| GET | `/payments/vnpay/ipn` | Công khai (VNPay gọi) | Nhận kết quả thanh toán; an toàn nhờ kiểm chữ ký. Trả `{ RspCode, Message }` |
| GET | `/payments/vnpay/return` | Công khai | Trình duyệt quay về sau khi trả tiền. **Chỉ hiển thị**, không đổi dữ liệu |

Mã `RspCode` của IPN: `00` thành công · `01` không tìm thấy đơn · `02` đã xử lý trước đó · `04` sai số tiền · `97` sai chữ ký.

Thanh toán thật trên sandbox: VNPay phải gọi được IPN vào máy → `ngrok http 8080`, khai IPN URL `https://<ngrok>/api/v1/payments/vnpay/ipn` trong trang quản trị merchant sandbox, mở `paymentUrl`, chọn ngân hàng NCB và dùng thẻ test VNPay cung cấp.

### 7. Vé & soát vé

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| GET | `/tickets/me` | Đã đăng nhập | Vé của tôi (mỗi chỗ 1 vé, có `code` và `status`) |
| GET | `/tickets/{id}/qr` | Chủ vé | Ảnh QR (PNG). Vé của người khác → `404` |
| POST | `/checkin` | ORGANIZER (chủ sự kiện) hoặc STAFF được phân công | Soát vé: `{ "eventId": "...", "code": "..." }` |

Kết quả soát vé: `200` thành công · `409 ALREADY_CHECKED_IN` · `400 INVALID_TICKET` (mã giả/sửa) · `409 TICKET_WRONG_EVENT` · `409 TICKET_VOIDED` · `403` không có quyền với sự kiện.

### 8. Admin

Quyền: `ADMIN` (mọi đường dẫn `/admin/**`).

| Method | Path | Mô tả |
|---|---|---|
| GET | `/admin/stats` | Thống kê tổng quan (số user theo role, …) |
| GET | `/admin/users?q=&role=&enabled=` | Tìm user |
| PUT | `/admin/users/{id}/role` | Đổi role: `{ "role": "ORGANIZER" }` (thu hồi phiên của user đó) |
| PUT | `/admin/users/{id}/enabled` | Khoá/mở: `{ "enabled": false }` (thu hồi phiên ngay) |
| GET | `/admin/venues?q=&city=&active=` | Mọi địa điểm, kể cả đã ẩn |
| GET | `/admin/venues/{id}` | Chi tiết địa điểm |
| POST | `/admin/venues` | Tạo: `{ "name", "address", "city", "capacity" }`. `201` |
| PUT | `/admin/venues/{id}` | Sửa |
| PUT | `/admin/venues/{id}/active` | Ẩn/hiện: `{ "active": false }` |
| DELETE | `/admin/venues/{id}` | Xoá địa điểm chưa có sự kiện (đã có → `409 VENUE_IN_USE`). `204` |
| GET | `/admin/categories` | Mọi thể loại |
| POST | `/admin/categories` | Tạo: `{ "code": "COMEDY", "name": "Hài kịch" }`. `201` |
| PUT | `/admin/categories/{id}` | Đổi tên: `{ "name": "..." }` |
| PUT | `/admin/categories/{id}/active` | Ẩn/hiện |
| GET | `/admin/events?q=&status=&organizerId=&from=&to=` | Mọi sự kiện |
| GET | `/admin/events/{id}` | Chi tiết + thông tin organizer |
| POST | `/admin/events/{id}/cancel` | Huỷ sự kiện bất kỳ (xử lý booking/vé giống organizer huỷ) |

## Kịch bản test thủ công toàn luồng

1. **Admin**: đăng nhập bằng `ADMIN_EMAIL` → tạo địa điểm (`POST /admin/venues`).
2. **Tạo tài khoản**: đăng ký 4 user (organizer, staff, cust, cust2). Admin đổi role cho organizer → `ORGANIZER`, staff → `STAFF`. Đăng nhập lại để lấy token mới.
3. **Organizer**: tạo sự kiện có `saleStartsAt` trong quá khứ (để đang mở bán) → `publish`.
4. **Công khai**: `GET /events?q=...` thấy sự kiện; `GET /events/{id}` thấy số vé còn.
5. **Cust**: `POST /bookings` với `Idempotency-Key` → `201`, booking `HELD`; gửi lại y hệt → `200` cùng booking; đổi body giữ nguyên key → `422`.
6. **Cust**: `POST /bookings/{id}/payment-url` → mở link, trả bằng thẻ test (cần ngrok, xem mục 6) → booking `PAID`.
7. **Mailpit**: có email "Vé của bạn" kèm ảnh QR. `GET /tickets/me`, `GET /tickets/{id}/qr`; cust2 xem QR của cust → `404`.
8. **Phân công**: organizer `PUT /organizer/events/{id}/staff` thêm staff; staff `GET /staff/events`.
9. **Soát vé**: organizer hoặc staff `POST /checkin` → `200`; lặp lại → `409 ALREADY_CHECKED_IN`; sửa 1 ký tự của `code` → `400 INVALID_TICKET`; cust soát → `403`.
10. **Huỷ sự kiện**: organizer `POST /organizer/events/{id}/cancel` → booking `REFUNDED`, vé còn lại soát → `409 TICKET_VOIDED`, Mailpit có email hoàn tiền.
11. **Tài khoản**: đổi mật khẩu → refresh token cũ dùng lại bị `401`; quên mật khẩu → link trong Mailpit → đặt lại; admin khoá user → token user đó bị từ chối.

## Định dạng lỗi

Mọi lỗi trả về `application/problem+json` (RFC 9457) kèm mã nghiệp vụ `code`:

```json
{ "type": "about:blank", "title": "Conflict", "status": 409, "detail": "Không đủ vé", "code": "SOLD_OUT" }
```

Lỗi validation có thêm `errors` theo từng field (`code: VALIDATION_FAILED`). Danh sách mã: `common/error/ErrorCode.java`.

## Quy ước trong code

| Quy ước | Lý do |
|---|---|
| Người dùng hiện tại **chỉ lấy từ JWT**, không nhận userId từ URL/body | Chống IDOR, đặt hộ người khác |
| Mọi truy cập tài nguyên kiểm **quyền sở hữu**, có test cho trường hợp người khác truy cập | Organizer A không sửa được sự kiện của B |
| **Giá và tổng tiền do server tính**, client chỉ gửi `ticketTypeId` và số lượng | Không tin giá từ client |
| Đăng ký luôn là `CUSTOMER`, role khác do admin cấp | Không cho tự nâng quyền |
| Lỗi nghiệp vụ → `throw BusinessException(ErrorCode)` | Transaction rollback đúng, HTTP status đúng |
| Request DTO là `record` + Bean Validation; entity không ra khỏi tầng service | Không lộ/nhận entity trực tiếp |
| Schema chỉ đổi qua migration Flyway mới; Hibernate chỉ `validate` | Lịch sử schema rõ ràng, tái lập được |
| Không commit secret; cấu hình qua biến môi trường | |
| Thời gian lấy từ `Clock` được inject | Test được logic hết hạn |
| Ràng buộc quan trọng đặt cả ở DB (`CHECK`, `UNIQUE`) | Code có bug thì DB vẫn chặn |

## Hướng phát triển

- Load test (k6) và so sánh các chiến lược trừ vé: atomic UPDATE / `SELECT ... FOR UPDATE` / Redis Lua.
- Rate limit (token bucket) cho đặt vé và đăng nhập; cache API công khai bằng Redis.
- Log có mã request, metric nghiệp vụ, Prometheus + Grafana.
- Gọi API hoàn tiền thật của VNPay (hiện tại đánh dấu `REFUNDED` + gửi email).
- Báo cáo doanh thu cho organizer; lịch sử trạng thái booking.
- Frontend, deploy, CI chạy cho cả nhánh `develop`.
