# Ticket Booking – Sơ đồ CSDL tổng quan (PostgreSQL)

> Đây là **lược đồ đích** sau khi làm xong các mốc trong `TASKS.md`.
> - Bảng đánh dấu ✅ đã có (V1, V2).
> - Bảng đánh dấu 🆕 sẽ thêm khi làm task tương ứng (cột "Task" ở bảng dưới).
>
> Ảnh render sẵn: [`docs/erd.png`](erd.png). Mermaid bên dưới tự hiển thị trên GitHub và trong VS Code (Markdown Preview Mermaid Support).

```mermaid
erDiagram
    users ||--o{ refresh_tokens : "có"
    users ||--o{ events : "tổ chức (organizer_id)"
    users ||--o{ event_staff : "được phân công"
    events ||--o{ event_staff : "có nhân viên soát vé"
    venues ||--o{ events : "diễn ra tại"
    events ||--o{ event_categories : ""
    categories ||--o{ event_categories : ""
    events ||--|{ ticket_types : "có hạng vé"
    users ||--o{ bookings : "đặt"
    events ||--o{ bookings : "thuộc"
    bookings ||--|{ booking_items : "gồm"
    ticket_types ||--o{ booking_items : "được giữ"
    bookings ||--o{ payments : "thanh toán (nhiều lần thử)"
    bookings ||--o{ tickets : "phát hành"
    ticket_types ||--o{ tickets : "loại vé"
    bookings ||--o{ booking_status_history : "lịch sử (trigger)"

    users {
        uuid id PK
        varchar email UK "lowercase"
        varchar password_hash
        varchar full_name
        varchar role "CUSTOMER|ORGANIZER|STAFF|ADMIN"
        boolean enabled
        int token_version "🆕 1 phiên đăng nhập"
        timestamptz created_at
        timestamptz updated_at
    }
    refresh_tokens {
        uuid id PK
        uuid user_id FK
        char64 token_hash UK "SHA-256, không lưu token gốc"
        timestamptz expires_at
        timestamptz revoked_at
        timestamptz created_at
    }
    venues {
        uuid id PK "🆕"
        varchar name
        varchar address
        varchar city
        int capacity
    }
    categories {
        smallint id PK "🆕"
        varchar code UK "CONCERT, FESTIVAL..."
        varchar name
    }
    event_categories {
        uuid event_id PK,FK "🆕 bảng nối N:N"
        smallint category_id PK,FK
    }
    events {
        uuid id PK
        uuid organizer_id FK
        uuid venue_id FK "🆕 thay cột venue text"
        varchar title
        text description
        varchar poster_key "🆕 key ảnh trên MinIO/S3"
        timestamptz starts_at
        timestamptz sale_starts_at
        timestamptz sale_ends_at
        varchar status "DRAFT|PUBLISHED|CANCELLED"
        bigint version "optimistic lock"
        timestamptz created_at
        timestamptz updated_at
    }
    event_staff {
        uuid event_id PK,FK "🆕 bảng nối N:N"
        uuid user_id PK,FK "role STAFF"
        timestamptz assigned_at
    }
    ticket_types {
        uuid id PK
        uuid event_id FK
        varchar name "UNIQUE(event_id,name)"
        numeric price "VND"
        int total_quantity
        int available_quantity "CHECK 0..total"
        int max_per_order
        bigint version
    }
    bookings {
        uuid id PK
        uuid user_id FK
        uuid event_id FK
        varchar status "HELD|PAID|EXPIRED|CANCELLED|REFUNDED"
        numeric total_amount "server tự tính"
        timestamptz hold_expires_at "partial index khi HELD"
        varchar idempotency_key "UNIQUE(user_id,key)"
        char64 request_hash "🆕 cùng key khác body → 422"
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }
    booking_items {
        uuid booking_id PK,FK
        uuid ticket_type_id PK,FK
        int quantity
        numeric unit_price "giá chốt lúc giữ chỗ"
    }
    payments {
        uuid id PK
        uuid booking_id FK
        varchar provider "VNPAY"
        varchar provider_txn_id "UNIQUE(provider,txn_id)"
        numeric amount
        varchar status "SUCCEEDED|FAILED|REFUNDED"
        jsonb raw_payload
        timestamptz created_at
    }
    tickets {
        uuid id PK
        uuid booking_id FK
        uuid ticket_type_id FK
        varchar code UK "nội dung QR ký HMAC"
        varchar status "ISSUED|CHECKED_IN|VOIDED"
        timestamptz checked_in_at
        timestamptz created_at
    }
    booking_status_history {
        bigint id PK "🆕 ghi bằng TRIGGER"
        uuid booking_id FK
        varchar old_status
        varchar new_status
        timestamptz changed_at
    }
    outbox_events {
        bigint id PK
        varchar aggregate_type
        uuid aggregate_id
        varchar event_type "TICKETS_ISSUED..."
        jsonb payload
        int attempts "🆕 retry"
        text last_error "🆕"
        timestamptz next_attempt_at "🆕 backoff"
        timestamptz created_at
        timestamptz published_at "NULL = chưa gửi"
    }
```

`outbox_events` cố ý **không có FK** tới `bookings`, vì `aggregate_id` có thể trỏ tới nhiều loại aggregate. Bảng này là hàng đợi, không phải dữ liệu nghiệp vụ.

---

## 1. Các nhóm bảng

| Nhóm | Bảng | Vai trò |
|---|---|---|
| Tài khoản | `users`, `refresh_tokens` | Đăng nhập JWT, refresh token xoay vòng, phân quyền |
| Danh mục | `venues`, `categories`, `event_categories` | Địa điểm, thể loại (dùng để lọc/tìm kiếm) |
| Sự kiện | `events`, `ticket_types`, `event_staff` | Organizer tạo sự kiện + hạng vé, phân công STAFF soát vé |
| Đặt vé | `bookings`, `booking_items`, `booking_status_history` | Giữ chỗ 10 phút, chống bán lố, lịch sử trạng thái |
| Thanh toán & vé | `payments`, `tickets` | IPN VNPay idempotent, vé QR, check-in |
| Hạ tầng | `outbox_events` | Gửi email bất đồng bộ (Transactional Outbox) |

## 2. Các loại quan hệ (khóa học, buổi 1–2)

| Kiểu | Ví dụ trong dự án | Cách ánh xạ |
|---|---|---|
| **1 : N** | `venues → events`, `events → ticket_types`, `bookings → tickets` | FK ở phía N. Phải tự tạo index cho FK, vì Postgres không tự tạo |
| **N : N** | `events ↔ categories`, `events ↔ users(STAFF)` | Bảng nối, PK ghép 2 cột. `event_staff` có thêm `assigned_at` → nên map thành entity riêng, không dùng `@ManyToMany` |
| **N : N có thuộc tính** | `bookings ↔ ticket_types` qua `booking_items` (`quantity`, `unit_price`) | Bảng nối là một thực thể thật (`@EmbeddedId`) |
| **1 : 1** (tuỳ chọn) | `users ↔ organizer_profiles` (tên công ty, MST, tài khoản nhận tiền) | Dùng chung PK (`@MapsId`). Chỉ làm nếu muốn có ví dụ 1:1 để trả lời phỏng vấn |

## 3. Ràng buộc then chốt (nói được khi phỏng vấn)

| Ràng buộc | Chặn lỗi gì |
|---|---|
| `CHECK (available_quantity BETWEEN 0 AND total_quantity)` | Bán lố, kể cả khi code có bug |
| `UNIQUE (user_id, idempotency_key)` | Bấm "Đặt vé" 2 lần ra 2 booking |
| `UNIQUE (provider, provider_txn_id)` | VNPay gọi IPN lặp lại → ghi 2 payment |
| `UNIQUE (code)` ở `tickets` | Trùng mã QR |
| `CHECK (sale_starts_at < sale_ends_at AND sale_ends_at <= starts_at)` | Lịch bán vé vô lý |
| Partial index `bookings(hold_expires_at) WHERE status='HELD'` | Job nhả vé quét nhanh mà index vẫn nhỏ |
| Partial index `outbox_events(id) WHERE published_at IS NULL` | Publisher chỉ quét các dòng chưa gửi |

## 4. Thứ tự migration Flyway

Flyway **không cho chèn số nhỏ hơn số đã chạy** (mặc định `outOfOrder=false`). Vì vậy hãy đánh số theo đúng thứ tự bạn làm task:

| Version | File | Task | Nội dung |
|---|---|---|---|
| V1 ✅ | `V1__users_and_auth.sql` | Mốc 1 | `users`, `refresh_tokens` |
| V2 ✅ | `V2__booking_core.sql` | Mốc 1 | events → outbox_events |
| V3 | `V3__catalog.sql` | 2.1b | `venues`, `categories`, `event_categories`; `events.venue_id`, `events.poster_key`; bỏ cột `events.venue` |
| V4 | `V4__event_indexes.sql` | 2.3 | Index cho tìm kiếm và cho các FK |
| V5 | `V5__event_staff.sql` | 2.5 | `event_staff`; thêm `STAFF` vào CHECK role |
| V6 | `V6__users_token_version.sql` | 2.6 | `users.token_version` (giới hạn 1 phiên) |
| V7 | `V7__booking_request_hash.sql` | 3.3 | `bookings.request_hash` |
| V8 | `V8__outbox_retry.sql` | 5.3 | `attempts`, `last_error`, `next_attempt_at` |
| V9 | `V9__history_and_reports.sql` | 6.7 | `booking_status_history` + trigger, view/function báo cáo |

Nếu làm khác thứ tự này thì cứ lấy số kế tiếp. **Không bao giờ sửa** một migration đã chạy (Flyway sẽ báo checksum mismatch), mà viết migration mới.

## 5. Vòng đời trạng thái

```mermaid
stateDiagram-v2
    [*] --> HELD : POST /bookings (trừ vé)
    HELD --> PAID : IPN hợp lệ (UPDATE ... WHERE status='HELD')
    HELD --> EXPIRED : job hết hạn (nhả vé)
    HELD --> CANCELLED : user huỷ (nhả vé)
    EXPIRED --> PAID : IPN đến muộn, còn vé
    EXPIRED --> REFUNDED : IPN đến muộn, hết vé
    PAID --> REFUNDED : organizer huỷ sự kiện
```

```mermaid
stateDiagram-v2
    [*] --> ISSUED : booking PAID
    ISSUED --> CHECKED_IN : soát vé (UPDATE ... WHERE status='ISSUED')
    ISSUED --> VOIDED : hoàn tiền
```
