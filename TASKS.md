# Ticket Booking – Giao task & hướng dẫn code (Mốc 2 → 7)

> File này để **bạn tự code**. Mỗi task có: mục tiêu, file cần tạo, gợi ý cách làm (code khung các chỗ khó), **bẫy hay gặp**, test bắt buộc và tiêu chí xong (DoD). Cuối mỗi mốc có **dòng CV thu được** và **câu hỏi phỏng vấn** của mốc đó.
>
> Hiện trạng: Mốc 1 xong (auth, ProblemDetail, Flyway V1+V2, Testcontainers, CI, Dockerfile). Các package `event/ booking/ payment/ ticket/` mới có `package-info.java`. Schema V2 đã có đủ bảng: `events, ticket_types, bookings, booking_items, payments, tickets, outbox_events`.
>
> **Sơ đồ CSDL tổng quan** (lược đồ đích sau khi làm xong mọi mốc): [`docs/DATABASE.md`](docs/DATABASE.md) · ảnh [`docs/erd.png`](docs/erd.png).

### Đã gộp dự án tổng kết khóa Java Backend

Dự án tổng kết của khóa (`deep_learning/be-java`: Project 2 → 3 → 4 quản lý tòa nhà, cộng phần CSDL) được chuyển thành task ngay trong dự án này. Như vậy học xong khóa là có luôn một dự án CV, không phải làm 2 dự án riêng. Các task có nguồn từ khóa học được đánh dấu *(khóa – buổi N)*.

| Nội dung khóa học | Trong dự án tổng kết (tòa nhà) | Task tương ứng ở đây |
|---|---|---|
| Quan hệ 1:1, 1:N, N:N, ERD (buổi 1–2) | district, building, rentarea, renttype | 2.1b danh mục `venues`/`categories` + [`docs/DATABASE.md`](docs/DATABASE.md) |
| 3-layer, MVC, `@ControllerAdvice` (buổi 8–10) | BuildingAPI → Service → Repository | Đã có từ Mốc 1. Áp dụng lại cho mọi module + 2.4 |
| Git flow (buổi 10–11) | Nhánh `Project-2-SpringDataJPA` | Mục 0 |
| ModelMapper, Builder, MapUtil (buổi 13–14) | `BuildingSearchBuilder`, `ConvertBuildingDTO` | 2.3 tìm kiếm động + 2.4 converter |
| JPA, Spring Profiles, `@OneToMany`/`@ManyToMany`, FetchType, Cascade (buổi 15–17, 28) | Entity tòa nhà + diện tích thuê | 2.1, 2.1b, mục 0 |
| Spring Data JPA, Custom Repository (buổi 18–19) | `BuildingRepositoryCustom` + `Impl` | 2.3 |
| Tìm kiếm / thêm / sửa / xoá, nhúng FE (buổi 21–28) | JSP + Bootstrap + jQuery Ajax | 2.2, 2.3, 7.3 (trang quản trị, tuỳ chọn) |
| Spring Security + JWT (buổi 29–30, 37) | Đăng nhập, phân quyền MANAGER/STAFF | Đã có từ Mốc 1 + 2.6 giới hạn 1 phiên |
| Giao tòa nhà/khách hàng cho nhân viên (N:N) | `assignmentbuilding` | 2.5 phân công STAFF soát vé cho sự kiện |
| Reflection, Generic, Annotation (buổi 31–32) | `@TableJDBC`, `@ColumnJDBC`, `SimpleJdbcRepository<T>` | 6.6 mini JDBC mapper cho báo cáo |
| CSDL: index, trigger, stored procedure, CTE, window function, transaction | | 2.3 (index), 3.x (transaction), 6.7 (báo cáo + trigger) |
| CSDL: Redis, object storage | | 6.3–6.4 (Redis), 7.2 (ảnh poster lên MinIO/S3) |

Phần giao khách hàng cho nhân viên kèm giao dịch chăm sóc khách hàng **không đưa vào**. Nó không khớp nghiệp vụ bán vé và làm loãng trọng tâm (chống bán lố). Kỹ thuật của nó (bảng nối N:N + phân quyền theo phân công) đã có ở task 2.5.

---

## 0. Trước khi bắt đầu (làm 1 lần)

- [ ] **`git init` + đẩy lên GitHub ngay.** Thư mục hiện chưa là git repo. Người tuyển dụng sẽ xem lịch sử commit: mỗi task nên là 1 nhánh `feature/m2-event-crud`… → PR → merge (CI xanh), theo Git flow ở dưới. Commit nhỏ, message dạng `feat(booking): atomic reserve with conditional UPDATE`.
- [ ] Thêm dependency còn thiếu: `application.yml` đã expose `prometheus` nhưng `pom.xml` **chưa có** `io.micrometer:micrometer-registry-prometheus` → thêm ngay (scope runtime).
- [ ] Tạo bean `Clock` **có thể chỉnh được trong test** (dùng cho test hết hạn giữ chỗ):
  ```java
  // src/test/java/com/ticketbooking/support/MutableClock.java
  public class MutableClock extends Clock {
      private volatile Instant now;  private final ZoneId zone = ZoneOffset.UTC;
      public MutableClock(Instant start) { this.now = start; }
      public void advance(Duration d) { now = now.plus(d); }
      @Override public Instant instant() { return now; }
      @Override public ZoneId getZone() { return zone; }
      @Override public Clock withZone(ZoneId z) { return this; }
  }
  ```
  Trong integration test: `@TestConfiguration` khai báo `@Bean @Primary Clock clock()` trả `MutableClock`.
- [ ] Viết sẵn helper test `TestAuth` (đăng ký user, lấy access token; tạo ORGANIZER bằng cách update DB trực tiếp trong test) để các mốc sau dùng lại.
- [ ] **Git flow** *(khóa – buổi 10–11)*:
  - Nhánh `main` (bản phát hành, có tag `v0.2.0`…) và `develop` (tích hợp).
  - Mỗi task là một nhánh `feature/m2-catalog` tách từ `develop`, xong thì PR vào `develop`.
  - Xong một mốc thì tạo `release/0.x` → merge vào `main` + tag. Sửa gấp thì dùng `hotfix/*` tách từ `main`.
  - Bật branch protection cho `main` và `develop`: phải có CI xanh mới được merge.
- [ ] **Spring Profiles** *(khóa – buổi 15)*:
  - Tách `application.yml` (chung), `application-dev.yml` (log SQL, Swagger bật, Mailpit), `application-test.yml` (đã có), `application-prod.yml` (log JSON, Swagger tắt, mọi secret lấy từ env).
  - Chạy bằng `SPRING_PROFILES_ACTIVE=dev`.
  - Repo khóa học đặt tên `uat`/`pro`; ở đây dùng `dev`/`prod` cho chuẩn.
- [ ] **Quy tắc đánh số Flyway**: xem bảng thứ tự migration trong [`docs/DATABASE.md`](docs/DATABASE.md#4-thứ-tự-migration-flyway). Không chèn số nhỏ hơn số đã chạy, và không sửa migration đã chạy.

**Quy ước trong README là luật** — đọc lại bảng "Quy ước bắt buộc" trước mỗi task. Mọi PR tự kiểm: user lấy từ JWT? có kiểm tra sở hữu? giá do server tính? có test?

---

## Mốc 2 – Sự kiện & hạng vé

### Task 2.0 – Cấp quyền ORGANIZER (Admin)
Đăng ký luôn là CUSTOMER, nên cần đường để có ORGANIZER/ADMIN.
- **Bootstrap admin**: `common/config/AdminBootstrap implements ApplicationRunner` – nếu có env `ADMIN_EMAIL`, `ADMIN_PASSWORD` và chưa tồn tại user đó thì tạo user role ADMIN. Thêm 2 biến vào `.env.example`. Cần thêm factory `User.newAdmin(...)` (giữ constructor private).
- **API**: `PUT /api/v1/admin/users/{id}/role` body `{ "role": "ORGANIZER" }` (đã được `hasRole("ADMIN")` chặn trong `SecurityConfig`). Thêm method `changeRole` trong `User`.
- **Bẫy**: JWT đang chứa `roles` → đổi role xong, access token cũ vẫn mang role cũ tới 15 phút. Chấp nhận được (TTL ngắn) nhưng **phải giải thích được**; nếu hạ quyền/khoá user thì thu hồi luôn refresh token (`revokeAllForUser`).
- **Test**: CUSTOMER gọi API admin → 403; ADMIN đổi role → user login lại có role mới.

### Task 2.1 – Entity `Event`, `TicketType`
- `event/Event.java`, `event/TicketType.java`, `EventStatus { DRAFT, PUBLISHED, CANCELLED }`. Map **đúng từng cột của V2** (Hibernate đang `validate`, sai tên/kiểu là app không khởi động).
- `@Version private long version;` cho `Event`.
- `TicketType`: quan hệ `@ManyToOne(fetch = LAZY) Event event` hoặc chỉ giữ `UUID eventId` (đơn giản, tránh N+1 — khuyên dùng). `price` là `BigDecimal` (NUMERIC(12,0), VND).
- Logic nghiệp vụ đặt **trong entity** (rich domain): `event.publish(now)`, `event.cancel()`, `event.isOnSale(now)`, `event.assertOwnedBy(userId)`.
- **Bẫy lớn (ghi nhớ cho Mốc 3)**: `available_quantity` sẽ bị trừ bằng `UPDATE` trực tiếp. Nếu organizer load `TicketType` rồi `save()` → Hibernate ghi đè `available_quantity` cũ → **mất số vé đã bán**. Cách xử lý:
  1. Đánh dấu `@Column(name="available_quantity", insertable = true, updatable = false)` — entity không bao giờ ghi đè cột này; mọi thay đổi số lượng đi qua câu UPDATE riêng; **và**
  2. Câu UPDATE đặt vé cũng tăng `version = version + 1` nếu bạn dùng `@Version` cho `TicketType` → lần save cũ của organizer sẽ ném `OptimisticLockException` (→ map thành 409).

### Task 2.1b – Danh mục: địa điểm & thể loại *(khóa – buổi 1–2, 16–17, 28)*
Đây là phần giống district/renttype của dự án tòa nhà. Nó cho bạn đủ cả 1:N lẫn N:N để luyện JPA.

- **Migration `V3__catalog.sql`**:
  ```sql
  CREATE TABLE venues (
      id UUID PRIMARY KEY, name VARCHAR(200) NOT NULL, address VARCHAR(300) NOT NULL,
      city VARCHAR(100) NOT NULL, capacity INT CHECK (capacity > 0)
  );
  CREATE TABLE categories (
      id SMALLINT PRIMARY KEY, code VARCHAR(30) NOT NULL UNIQUE, name VARCHAR(100) NOT NULL
  );
  INSERT INTO categories VALUES (1,'CONCERT','Hòa nhạc'),(2,'FESTIVAL','Lễ hội'),
                                (3,'THEATER','Kịch'),(4,'SPORT','Thể thao'),(5,'WORKSHOP','Hội thảo');
  CREATE TABLE event_categories (
      event_id    UUID     NOT NULL REFERENCES events (id) ON DELETE CASCADE,
      category_id SMALLINT NOT NULL REFERENCES categories (id),
      PRIMARY KEY (event_id, category_id)
  );
  -- Chưa có dữ liệu thật nên thay cột text bằng FK được luôn
  ALTER TABLE events DROP COLUMN venue;
  ALTER TABLE events ADD COLUMN venue_id UUID NOT NULL REFERENCES venues (id);
  ALTER TABLE events ADD COLUMN poster_key VARCHAR(300);   -- dùng ở task 7.2
  ```
- **Entity và quan hệ**:
  - `Event` → `@ManyToOne(fetch = LAZY) Venue venue`. Mặc định `@ManyToOne` là **EAGER**, và đó là nguồn N+1 kinh điển.
  - `Event` ↔ `Category`: `@ManyToMany` + `@JoinTable(name = "event_categories")`, dùng `Set<Category>` (không dùng `List`: Hibernate xoá hết rồi chèn lại cả bảng nối khi sửa).
  - Category là dữ liệu tham chiếu, ít đổi → có thể `@Cacheable` (Mốc 6).
- **Cascade** *(buổi 28)*:
  - `Event` → `TicketType` dùng `cascade = ALL, orphanRemoval = true` nếu bạn map `@OneToMany`. Khi đó xoá event DRAFT thì xoá luôn hạng vé.
  - **Không** cascade REMOVE sang `Venue`/`Category` (xoá event mà mất luôn địa điểm dùng chung là bug).
  - Event đã PUBLISHED **không cho xoá**, chỉ được `cancel`. Ràng buộc FK từ `bookings` sẽ chặn ở tầng DB nếu code quên.
- **API danh mục**:
  - ADMIN: `POST/PUT /api/v1/admin/venues`.
  - Công khai: `GET /api/v1/venues`, `GET /api/v1/categories`.
  - Body tạo event (Task 2.2) nhận `venueId` + `categoryIds` (≤ 3). Id không tồn tại → 400, không để lỗi FK thành 500.
- **Bẫy**:
  - Trả entity có quan hệ LAZY ra JSON → `LazyInitializationException` hoặc vòng lặp vô hạn. Luôn trả DTO.
  - `spring.jpa.open-in-view: false` đã được đặt sẵn, nên mọi quan hệ LAZY phải được nạp xong trong service (fetch join / `@EntityGraph`). Giải thích được vì sao tắt nó: nếu bật, connection bị giữ suốt lúc render response, và lỗi N+1 bị che đi.
- **Câu hỏi**: `FetchType` mặc định của từng loại quan hệ? `persist`/`merge`/`remove`/`find` khác nhau thế nào *(buổi 17)*? `@ManyToMany` khi nào nên thay bằng entity bảng nối riêng?

### Task 2.2 – API cho ORGANIZER
`event/OrganizerEventController` – `@PreAuthorize("hasRole('ORGANIZER')")`, prefix `/api/v1/organizer/events`.

| Method | Path | Ghi chú |
|---|---|---|
| POST | `/` | Tạo event (DRAFT) kèm danh sách hạng vé; `organizerId` lấy từ `jwt.getSubject()` |
| GET | `/` | Event của chính mình (phân trang) |
| PUT | `/{id}` | Sửa thông tin; chỉ khi DRAFT, hoặc PUBLISHED nhưng chưa mở bán |
| POST | `/{id}/publish` | DRAFT → PUBLISHED, phải có ≥ 1 hạng vé, `sale_starts_at` > now |
| POST | `/{id}/cancel` | → CANCELLED (Mốc 4 sẽ xử lý hoàn tiền) |
| POST | `/{id}/ticket-types` | Thêm hạng vé (chỉ khi chưa mở bán) |
| PATCH | `/{id}/ticket-types/{ttId}/quantity` | Tăng/giảm tổng vé (xem dưới) |

- **Kiểm tra sở hữu**: `event.getOrganizerId().equals(currentUserId)` nếu không → **404** (không phải 403, để không lộ event tồn tại – tuỳ bạn chọn nhưng phải nhất quán và giải thích được).
- Đổi số lượng an toàn khi đang bán:
  ```sql
  UPDATE ticket_types
     SET total_quantity = total_quantity + :delta,
         available_quantity = available_quantity + :delta,
         version = version + 1
   WHERE id = :id AND available_quantity + :delta >= 0
  ```
  0 dòng → `ErrorCode.QUANTITY_BELOW_SOLD` (409).
- Đổi giá khi đã có người giữ chỗ: không ảnh hưởng vì `booking_items.unit_price` đã chốt giá.
- DTO là `record` + `@Valid`: `@NotBlank title`, `@Future startsAt`, `@Positive totalQuantity`, `@PositiveOrZero price`, `@Max(10) maxPerOrder`. Kiểm tra chéo (`saleStartsAt < saleEndsAt <= startsAt`) bằng method `@AssertTrue boolean isValidTimeline()` trong record — DB cũng có `CHECK`, nhưng báo lỗi 400 đẹp hơn lỗi constraint.
- Thêm `ErrorCode`: `EVENT_NOT_EDITABLE`, `INVALID_STATUS_TRANSITION`, `QUANTITY_BELOW_SOLD`, `CONCURRENT_MODIFICATION` (409). Map `ObjectOptimisticLockingFailureException` → 409 trong `GlobalExceptionHandler`.

### Task 2.3 – API công khai
`event/PublicEventController` – `GET /api/v1/events` (đã `permitAll` trong SecurityConfig).
- Chỉ trả `PUBLISHED`. Lọc: `q` (title ILIKE), `from`, `to` (starts_at), `venue`. Sắp xếp `startsAt` mặc định.
- Phân trang bằng `Pageable`, **giới hạn size tối đa** (`spring.data.web.pageable.max-page-size: 50`) để không bị kéo cả bảng.
- Trả DTO `EventSummary` (không trả entity), kèm `minPrice`, `onSale` (tính bằng `Clock`). `GET /api/v1/events/{id}` trả chi tiết + hạng vé + `available_quantity`.
- Tránh N+1 khi lấy hạng vé: 1 query lấy event page, 1 query `findByEventIdIn(ids)` rồi group trong Java.

**Tìm kiếm động nhiều tiêu chí** *(khóa – Project 2, buổi 13–14, 18–19)*. Đây đúng là bài "tìm tòa nhà theo 15 tham số", đổi sang sự kiện:

| Tham số | Lọc theo |
|---|---|
| `q` | title ILIKE |
| `city`, `venueId` | `venues.city`, `events.venue_id` |
| `categoryCodes` (nhiều giá trị) | `EXISTS` trong `event_categories` |
| `from`, `to` | `events.starts_at` |
| `priceFrom`, `priceTo` | Có ít nhất 1 hạng vé trong khoảng giá |
| `onlyAvailable` | Còn hạng vé `available_quantity > 0` |
| `organizerId` | `events.organizer_id` |

Cách làm theo đúng cấu trúc khóa học:
1. **Builder pattern**: `EventSearchCriteria` là class bất biến có `EventSearchCriteria.builder()…build()` (viết tay Builder 1 lần cho hiểu, sau đó mới được dùng Lombok `@Builder`).
   - Controller nhận `@RequestParam Map<String, String> params` + `@RequestParam(required=false) List<String> categoryCodes`.
   - Một `EventSearchCriteriaConverter` dùng `MapUtil.getObject(params, "priceFrom", Long.class)` để chuyển sang criteria.
   - Nhắc lại bài học: param không có key → `null`, có key nhưng rỗng → `""`. `MapUtil` phải coi cả hai là "không lọc".
2. **Custom repository**: `EventRepositoryCustom` (interface) + `EventRepositoryImpl` (tên phải kết thúc bằng `Impl` để Spring Data tự ghép) + `EventRepository extends JpaRepository<Event, UUID>, EventRepositoryCustom`.
3. Trong `Impl`, viết **2 phiên bản** để so sánh (khi phỏng vấn rất hay được hỏi):
   - **(a) Native SQL bằng `StringBuilder`** như khóa học: tách `joinClause()`, `whereSimple()` (so sánh bằng), `whereSpecial()` (khoảng giá, EXISTS). **Bắt buộc dùng tham số bind** (`:city`, `setParameter`) – nối chuỗi giá trị trực tiếp vào SQL là **SQL injection**. Khóa học có thể nối chuỗi cho nhanh, còn dự án CV thì không được.
   - **(b) Specification / Criteria API** (`JpaSpecificationExecutor<Event>`): mỗi tiêu chí là một `Specification`, ghép bằng `.and()`.
   - Giữ (b) làm mặc định. Phiên bản (a) để trong test, chứng minh 2 cách ra cùng kết quả.
4. Lọc giá/còn vé dùng `EXISTS (SELECT 1 FROM ticket_types tt WHERE tt.event_id = e.id AND …)` thay cho `JOIN`. JOIN sẽ nhân bản dòng event (cần `DISTINCT`) và làm sai `count` khi phân trang.
5. Sắp xếp: chỉ cho phép whitelist `startsAt|createdAt|title`. Nhận tên cột từ client rồi nối vào `ORDER BY` cũng là SQL injection.

- Thêm migration **`V4__event_indexes.sql`** (Postgres **không tự tạo index cho FK**):
  ```sql
  CREATE INDEX idx_events_status_starts ON events (status, starts_at);
  CREATE INDEX idx_events_venue         ON events (venue_id);
  CREATE INDEX idx_ticket_types_event   ON ticket_types (event_id);
  CREATE INDEX idx_event_categories_cat ON event_categories (category_id);  -- PK (event_id, category_id) không phục vụ lọc theo category
  CREATE EXTENSION IF NOT EXISTS pg_trgm;
  CREATE INDEX idx_events_title_trgm ON events USING gin (title gin_trgm_ops);  -- cho ILIKE '%q%'
  ```
  Chạy `EXPLAIN ANALYZE` trước và sau khi thêm index, rồi dán kết quả vào README. Đây là bằng chứng cho phần "Index (B1–B3)" của khóa CSDL.

### Task 2.4 – Converter / mapping DTO *(khóa – buổi 13)*
- Package `event/mapper`: `EventMapper` chuyển `Event` → `EventSummary`/`EventDetail` và `CreateEventRequest` → `Event`.
- Khóa học dùng **ModelMapper** (dựa trên reflection, lỗi khi chạy). Ở đây nên dùng **MapStruct** (sinh code lúc compile, sai tên field thì báo lỗi compile, nhanh hơn). Muốn đúng tinh thần khóa thì làm thử ModelMapper cho 1 DTO rồi chuyển sang MapStruct, và ghi lý do chuyển vào README.
- Quy tắc: controller không gọi repository, entity không bao giờ ra khỏi tầng service. Thêm **ArchUnit** test (Mốc 7) để giữ luật này.
- `GlobalExceptionHandler` (`@RestControllerAdvice`) đã có. Mọi lỗi nghiệp vụ mới chỉ cần thêm `ErrorCode`, **không** `try/catch` rồi trả `ResponseEntity` lỗi trong controller (đúng bài "lỗi mà vẫn trả 200" của buổi 8).

### Task 2.5 – Phân công nhân viên soát vé (N:N) *(khóa – phân công tòa nhà cho nhân viên)*
Giống `assignmentbuilding` của dự án tòa nhà: một sự kiện có nhiều STAFF, một STAFF làm cho nhiều sự kiện.
- **Migration `V5__event_staff.sql`**:
  ```sql
  ALTER TABLE users DROP CONSTRAINT users_role_check;   -- tên mặc định Postgres đặt; kiểm bằng \d users
  ALTER TABLE users ADD CONSTRAINT users_role_check
      CHECK (role IN ('CUSTOMER', 'ORGANIZER', 'STAFF', 'ADMIN'));
  CREATE TABLE event_staff (
      event_id    UUID        NOT NULL REFERENCES events (id) ON DELETE CASCADE,
      user_id     UUID        NOT NULL REFERENCES users (id),
      assigned_at TIMESTAMPTZ NOT NULL,
      PRIMARY KEY (event_id, user_id)
  );
  CREATE INDEX idx_event_staff_user ON event_staff (user_id);
  ```
- Bảng nối có thêm cột `assigned_at` nên map thành **entity riêng** `EventStaff` với `@EmbeddedId EventStaffId`, không dùng `@ManyToMany`.
- **API** (ORGANIZER chủ event):
  - `GET /api/v1/organizer/events/{id}/staff`.
  - `PUT /api/v1/organizer/events/{id}/staff` body `{ "userIds": [...] }`. Đây là kiểu "gán lại toàn bộ" như màn giao tòa nhà của khóa học: tính phần thêm/bớt so với hiện tại, rồi insert/delete trong 1 transaction.
  - User không phải STAFF → 400.
  - STAFF: `GET /api/v1/staff/events` – các sự kiện mình được phân công.
- Task 5.2 (soát vé) sẽ dùng bảng này: chỉ ORGANIZER chủ event **hoặc** STAFF có trong `event_staff` mới được check-in.
- **Test**: STAFF chưa được phân công gọi check-in → 403/404. Gán lại danh sách thì bỏ đúng người bị bớt.

### Task 2.6 – Giới hạn 1 phiên đăng nhập *(khóa CSDL – buổi 24)*
Yêu cầu: đăng nhập ở thiết bị mới thì phiên cũ bị đá ra.
- **Migration `V6__users_token_version.sql`**: `ALTER TABLE users ADD COLUMN token_version INT NOT NULL DEFAULT 0;`
- Mỗi lần login:
  - `UPDATE users SET token_version = token_version + 1`.
  - Thu hồi mọi refresh token cũ (`revokeAllForUser`).
  - Đưa `tv` (token_version) vào claim của access token.
- Kiểm tra access token cũ: JWT vốn stateless, nên cần một bước kiểm tra `tv` trong claim == `token_version` hiện tại.
  - Đọc DB mỗi request thì tốn. Nên cache `userId → token_version` trong Redis (Mốc 6) hoặc Caffeine với TTL ngắn.
  - Chỗ gắn: một `OncePerRequestFilter` đặt sau `BearerTokenAuthenticationFilter`, hoặc một `JwtAuthenticationConverter` tuỳ biến.
- Cho bật/tắt bằng `app.auth.single-session: true`. Làm như vậy vì đây là trade-off: chặt chẽ hơn nhưng mất tính stateless.
- Đổi role / khoá user (Task 2.0) cũng tăng `token_version` → token cũ mất hiệu lực **ngay**, không phải chờ 15 phút. Vậy là giải quyết luôn bẫy đã nêu ở 2.0.
- **Test**: login A → login B → token của A gọi API → 401. Refresh token của A → 401.
- **Câu hỏi**: Làm sao thu hồi JWT khi nó stateless (blacklist, token version, TTL ngắn)? Mỗi cách tốn gì?

### Test Mốc 2 (bắt buộc)
- ORGANIZER A sửa event của ORGANIZER B → 404/403. CUSTOMER gọi API organizer → 403.
- Publish event không có hạng vé → 409. Event DRAFT không xuất hiện ở API công khai.
- Giảm số lượng xuống dưới số đã bán → 409.
- Organizer sửa hạng vé đồng thời với một lượt đặt vé → không mất số đã bán (test sau khi làm Mốc 3).
- Tìm kiếm: mỗi tham số lọc đúng khi dùng một mình; kết hợp nhiều tham số; tham số rỗng `?city=` không lọc; event có 3 hạng vé trong khoảng giá chỉ xuất hiện 1 lần và `totalElements` đúng.
- Cài đặt (a) native SQL và (b) Specification trả cùng kết quả trên cùng bộ dữ liệu.
- Truyền `q = "' OR 1=1 --"` và `sort = "title; DROP TABLE events"` → không lỗi 500, không rò dữ liệu.

**DoD**: CI xanh, Swagger hiển thị đủ endpoint, README cập nhật bảng API.

**Dòng CV**: *Thiết kế REST API quản lý sự kiện/hạng vé với phân quyền theo vai trò và kiểm tra quyền sở hữu tài nguyên (chống IDOR), phân trang và lọc động, ràng buộc toàn vẹn ở cả tầng DB (CHECK/UNIQUE) và tầng ứng dụng.* + *Tìm kiếm sự kiện đa tiêu chí (từ khoá, thành phố, thể loại, thời gian, khoảng giá, còn vé) bằng custom repository (Criteria API, Builder pattern), tối ưu bằng index B-tree/GIN trigram, đo bằng `EXPLAIN ANALYZE`; giới hạn 1 phiên đăng nhập bằng token version.*

**Câu hỏi phỏng vấn cần chuẩn bị**:
- IDOR là gì, bạn chống thế nào? Trả 403 hay 404 khi truy cập tài nguyên của người khác?
- `@Version` hoạt động thế nào, khác gì pessimistic lock?
- Vì sao Postgres không tự index FK? Offset pagination chậm ở trang sâu thì làm gì (keyset pagination)?
- Native query, JPQL và Criteria API khác nhau thế nào? *(buổi 18–19)*
- Chống SQL injection khi build câu truy vấn động ra sao, kể cả `ORDER BY`?
- Vì sao `ILIKE '%q%'` không dùng được B-tree index? Trigram index là gì?
- Builder pattern giải quyết vấn đề gì so với constructor 15 tham số?
- ModelMapper khác MapStruct thế nào?

---

## Mốc 3 – Giữ chỗ & chống bán lố (TRỌNG TÂM CV)

### Task 3.1 – Entity & repository
- `booking/Booking`, `booking/BookingItem` (khóa chính ghép → `@EmbeddedId` hoặc `@IdClass`), `BookingStatus { HELD, PAID, EXPIRED, CANCELLED, REFUNDED }`.
- Transition hợp lệ viết trong entity, nhưng **thay đổi trạng thái khi có tranh chấp phải bằng UPDATE có điều kiện** (xem 3.4).

### Task 3.2 – Trừ vé nguyên tử
`booking/InventoryRepository` (hoặc trong `TicketTypeRepository`):
```java
@Modifying(flushAutomatically = true, clearAutomatically = true)
@Query(value = """
    UPDATE ticket_types
       SET available_quantity = available_quantity - :qty, version = version + 1
     WHERE id = :id AND available_quantity >= :qty
    """, nativeQuery = true)
int tryReserve(UUID id, int qty);   // 1 = thành công, 0 = hết vé

@Modifying(...) @Query(... "SET available_quantity = available_quantity + :qty ...")
int release(UUID id, int qty);
```
- **Vì sao đúng?** Trong Postgres, câu UPDATE khoá dòng; transaction thứ 2 chờ, sau khi T1 commit thì **đánh giá lại điều kiện WHERE trên bản mới nhất** (READ COMMITTED re-check) → không bao giờ âm; nếu code sai thì `CHECK (available_quantity BETWEEN 0 AND total_quantity)` vẫn chặn.
- **Đơn nhiều hạng vé**: sắp xếp item theo `ticketTypeId` trước khi trừ → mọi transaction khoá theo cùng thứ tự → **tránh deadlock**. Một item trả 0 → ném `BusinessException(SOLD_OUT)` → transaction rollback → các item đã trừ trước đó được hoàn tự động.
- `clearAutomatically = true` để entity trong persistence context không còn giữ số cũ.

### Task 3.3 – API đặt vé
`POST /api/v1/bookings`, header **`Idempotency-Key`** (bắt buộc, UUID/≤64 ký tự), body:
```json
{ "eventId": "...", "items": [ { "ticketTypeId": "...", "quantity": 2 } ] }
```
Luồng trong `BookingService.hold(userId, key, request)` (`@Transactional`):
1. Validate: items không rỗng, không trùng `ticketTypeId`, mỗi `quantity` 1..`max_per_order`; tất cả ticketType thuộc đúng `eventId`.
2. Event phải `PUBLISHED` và `isOnSale(clock.instant())`.
3. (Tuỳ chọn, nên làm) Giới hạn mỗi user tối đa N vé/event tính cả các booking HELD+PAID trước đó.
4. Trừ vé (3.2) theo thứ tự id.
5. **Server tự tính tiền**: `total = Σ price × qty` đọc từ DB; lưu `unit_price` vào `booking_items`.
6. Tạo Booking `HELD`, `hold_expires_at = now + 10 phút` (đưa vào config `app.booking.hold-ttl: 10m`).
7. Trả `201` + `{ bookingId, status, totalAmount, holdExpiresAt, items }`.

**Idempotency – phần dễ làm sai nhất:**
- Đầu service: `findByUserIdAndIdempotencyKey` → có rồi thì trả lại booking đó (HTTP 200, không trừ vé lần 2).
- Hai request cùng key chạy song song đều qua bước kiểm tra → request thứ 2 dính `UNIQUE (user_id, idempotency_key)` khi flush. **Trong Postgres, sau lỗi constraint thì transaction hiện tại bị abort**, không đọc tiếp được. Cách làm:
  - Gọi `bookingRepository.saveAndFlush()` **ngay sau khi trừ vé** để lỗi xảy ra trong service;
  - Bọc ở một lớp ngoài **không transactional** (`BookingFacade`): `catch (DataIntegrityViolationException e)` → mở transaction mới đọc booking theo key và trả về. Vé đã trừ ở request thua bị rollback cùng transaction của nó → không thất thoát.
- Cùng key nhưng body khác → nên trả **422**. Cần lưu hash body: thêm migration **`V7__booking_request_hash.sql`** (`ALTER TABLE bookings ADD COLUMN request_hash CHAR(64)`), hash SHA-256 của JSON đã chuẩn hoá (items sắp xếp).

Các API khác:
| Method | Path | Ghi chú |
|---|---|---|
| GET | `/api/v1/bookings/me` | Booking của tôi, phân trang |
| GET | `/api/v1/bookings/{id}` | Chỉ chủ booking (người khác → 404) |
| POST | `/api/v1/bookings/{id}/cancel` | Chỉ khi HELD → CANCELLED + nhả vé |

### Task 3.4 – Job nhả vé hết hạn
`booking/HoldExpiryJob` – `@Scheduled(fixedDelayString = "${app.booking.expiry-scan:15s}")`, bật `@EnableScheduling`.
```sql
-- lấy 1 lô, khoá dòng, bỏ qua dòng instance khác đang xử lý
SELECT id FROM bookings
 WHERE status = 'HELD' AND hold_expires_at < :now
 ORDER BY hold_expires_at
 LIMIT 100
 FOR UPDATE SKIP LOCKED
```
Với mỗi booking (cùng transaction): `UPDATE bookings SET status='EXPIRED', updated_at=:now WHERE id=:id AND status='HELD'` → nếu 1 dòng mới `release` từng item. Điều kiện `AND status='HELD'` là thứ **chặn race với thanh toán** đến cùng lúc (Mốc 4): bên nào UPDATE trước thắng, bên sau nhận 0 dòng.
- Index partial `idx_bookings_held_expiry` trong V2 đã phục vụ đúng câu này — nói được điều đó khi phỏng vấn.
- Lô nhỏ + transaction ngắn; vòng lặp tới khi lô rỗng. Dùng `Clock`, không `Instant.now()`.
- Cancel của user cũng dùng cùng hàm `releaseIfHeld(bookingId, newStatus)`.

### Task 3.5 – Test đồng thời (thứ đáng giá nhất của dự án)
`BookingConcurrencyIT` (Testcontainers):
```java
int threads = 200, stock = 100;
// chuẩn bị: event PUBLISHED đang mở bán, 1 hạng vé total=100, max_per_order=1, 200 user khác nhau
ExecutorService pool = Executors.newFixedThreadPool(64);
CountDownLatch start = new CountDownLatch(1);
List<Future<Boolean>> results = ...; // mỗi task: start.await(); gọi bookingService.hold(...) ; true nếu OK, false nếu SOLD_OUT
start.countDown();
// assert: đúng 100 true, 100 false
// assert: available_quantity == 0, count(bookings HELD) == 100, Σ quantity booking_items == 100
```
Các test khác:
- Cùng user, cùng `Idempotency-Key`, 10 thread song song → **đúng 1 booking**, vé chỉ trừ 1 lần.
- Đơn 2 hạng vé, hạng thứ 2 hết → hạng thứ nhất được hoàn (available không đổi).
- `MutableClock.advance(11 phút)` → chạy job → booking `EXPIRED`, vé trả lại. Chạy job ở 2 thread cùng lúc → không nhả 2 lần (tổng vé không vượt `total`).
- Đặt khi chưa mở bán / event DRAFT / quá `max_per_order` → lỗi đúng mã.
- Ghi chú HikariCP: pool mặc định 10 connection, 200 thread sẽ xếp hàng — đó là hành vi đúng; có thể chỉnh `connection-timeout` trong profile test.

**DoD**: test 200/100 xanh trên CI **ổn định** (chạy 10 lần liên tiếp không flaky), README thêm mục "Chống bán lố hoạt động thế nào" + sơ đồ trạng thái booking (Mermaid).

**Dòng CV**: *Hiện thực luồng giữ chỗ chống bán lố bằng UPDATE có điều kiện nguyên tử + ràng buộc CHECK ở PostgreSQL, khoá theo thứ tự để tránh deadlock; Idempotency-Key chống tạo đơn trùng; job nhả vé hết hạn dùng `FOR UPDATE SKIP LOCKED` chạy an toàn nhiều instance. Kiểm chứng bằng test 200 luồng tranh 100 vé: 0 vé bán lố.*

**Câu hỏi phỏng vấn**:
1. So sánh 3 cách chống bán lố: `SELECT … FOR UPDATE`, optimistic lock (`@Version` + retry), atomic conditional UPDATE. Khi nào cái nào tốt hơn? (Mốc 6 bạn sẽ có số liệu thật để trả lời.)
2. READ COMMITTED của Postgres xử lý 2 UPDATE cùng dòng thế nào? Nếu dùng REPEATABLE READ thì sao (lỗi serialization, phải retry)?
3. Deadlock xảy ra khi nào trong đơn nhiều hạng vé, bạn tránh thế nào?
4. `SKIP LOCKED` khác `NOWAIT` thế nào? Vì sao hợp cho job queue?
5. Idempotency-Key: lưu ở đâu, bao lâu, xử lý 2 request trùng key đến cùng lúc thế nào? Vì sao không dùng `catch` trong cùng transaction với Postgres?
6. Vì sao giữ chỗ 10 phút? Bot giữ hết vé rồi không trả tiền thì sao (giới hạn vé/user, rate limit, CAPTCHA, hàng đợi ảo)?
7. Một sự kiện hot có 1 dòng `ticket_types` bị hàng nghìn request tranh nhau (hot row) → giải pháp (Redis, chia nhỏ tồn kho thành nhiều bucket, hàng đợi)?

---

## Mốc 4 – Thanh toán VNPay sandbox

Đăng ký tài khoản sandbox VNPay để có `vnp_TmnCode`, `vnp_HashSecret`. Đọc kỹ tài liệu tích hợp (tham số, cách ký, bảng mã `RspCode`). Đưa vào config `app.payment.vnpay.*` (secret qua env, không commit).

### Task 4.1 – Trừu tượng cổng thanh toán
```java
public interface PaymentGateway {
    String createPaymentUrl(Booking booking, String clientIp);
    VerifiedCallback verify(Map<String, String> params);   // kiểm chữ ký, parse kết quả
}
```
`VnpayGateway` (thật) + `FakePaymentGateway` (chỉ profile test) → test được toàn bộ luồng mà không gọi mạng.

### Task 4.2 – Tạo link thanh toán
`POST /api/v1/bookings/{id}/payment-url` (chủ booking, booking phải `HELD` và chưa hết hạn).
- Tham số: `vnp_Amount = totalAmount × 100`, `vnp_TxnRef = bookingId` (hoặc mã ngắn hơn có map), `vnp_CreateDate`, **`vnp_ExpireDate = hold_expires_at`** (giờ GMT+7, format `yyyyMMddHHmmss`), `vnp_ReturnUrl`, `vnp_IpAddr`.
- Ký: sắp xếp tham số theo tên, URL-encode, nối `k=v&…`, **HMAC-SHA512** với `HashSecret` → `vnp_SecureHash`.

### Task 4.3 – IPN (server-to-server) – nơi quyết định booking PAID
`GET /api/v1/payments/vnpay/ipn` → phải `permitAll` trong SecurityConfig (VNPay không có JWT).
Thứ tự kiểm tra (trả JSON `{RspCode, Message}` theo tài liệu VNPay):
1. Chữ ký sai → `97`. So sánh bằng `MessageDigest.isEqual` (constant-time).
2. Không tìm thấy booking → `01`.
3. **Số tiền khác `total_amount × 100` → `04`** (chống sửa tiền).
4. Đã xử lý rồi → `02` (idempotent).
5. Hợp lệ → xử lý trong 1 transaction:
   - Insert `payments` (`provider='VNPAY'`, `provider_txn_id = vnp_TransactionNo`, `raw_payload` JSONB – map bằng `@JdbcTypeCode(SqlTypes.JSON)`). **UNIQUE (provider, provider_txn_id)** đảm bảo VNPay gọi lại nhiều lần chỉ ghi 1 lần.
   - `UPDATE bookings SET status='PAID' WHERE id=:id AND status='HELD'`:
     - 1 dòng → thành công, sang Mốc 5 phát hành vé + ghi outbox.
     - 0 dòng và booking đang `EXPIRED` → **thanh toán đến muộn**: thử `tryReserve` lại; còn vé → PAID; hết vé → đánh dấu cần hoàn tiền (`REFUNDED` + ghi outbox gửi email xin lỗi; refund API của VNPay có thể làm sau, ghi rõ trong README).
   - `vnp_ResponseCode != 00` → payment `FAILED`, booking giữ nguyên `HELD` (cho thử lại tới khi hết hạn).
- **Return URL** (trình duyệt quay về) chỉ dùng để hiển thị, **không bao giờ** đổi trạng thái theo return URL.
- Test local IPN: dùng `ngrok`/`cloudflared` để VNPay sandbox gọi được máy bạn.

### Task 4.4 – Huỷ sự kiện → hoàn tiền
Organizer `cancel` event đã có booking PAID → các booking chuyển `REFUNDED` (hoặc trạng thái chờ hoàn) + ghi outbox email. Làm ở mức "đánh dấu + thông báo" là đủ cho portfolio.

### Test Mốc 4
- Chữ ký sai → 97, không đổi trạng thái. Sai số tiền → 04.
- Gọi IPN 5 lần song song cùng giao dịch → 1 payment, booking PAID 1 lần.
- IPN đến sau khi job đã EXPIRED: còn vé → PAID; hết vé → REFUNDED.
- IPN và job hết hạn chạy cùng lúc → đúng 1 bên thắng, tổng vé không lệch.

**Dòng CV**: *Tích hợp cổng thanh toán VNPay (sandbox): ký/kiểm HMAC-SHA512, kiểm tra số tiền, xử lý IPN idempotent theo mã giao dịch, giải quyết tình huống thanh toán đến sau khi giữ chỗ đã hết hạn.*

**Câu hỏi**: Return URL và IPN khác gì, tin cái nào? Webhook gọi lặp thì sao? Vì sao phải kiểm số tiền dù chữ ký đúng? Constant-time compare để làm gì? Thanh toán thành công nhưng server sập trước khi commit → VNPay gọi lại IPN, hệ thống bạn xử lý ra sao? Có cần job đối soát (query transaction status) không?

---

## Mốc 5 – Vé QR, soát vé, email qua Outbox

### Task 5.1 – Phát hành vé
Khi booking → PAID (cùng transaction ở 4.3): tạo `quantity` dòng `tickets` cho mỗi item, status `ISSUED`.
- `code` = `base64url(ticketId bytes) + "." + base64url(HMAC-SHA256(secret, ticketId))` cắt 16 byte → không đoán/làm giả được, kiểm offline được. Secret riêng `app.ticket.signing-secret` (khác JWT secret).
- `GET /api/v1/tickets/me`, `GET /api/v1/tickets/{id}/qr` → ảnh PNG QR (thư viện **ZXing** `com.google.zxing:javase`), chỉ chủ vé.

### Task 5.2 – Soát vé
`POST /api/v1/checkin` body `{ "code": "..." }`, quyền ORGANIZER **của chính event đó** hoặc STAFF **được phân công** cho event đó (`EXISTS` trong `event_staff`, Task 2.5).
1. Kiểm HMAC → sai: `INVALID_TICKET`.
2. `UPDATE tickets SET status='CHECKED_IN', checked_in_at=:now WHERE id=:id AND status='ISSUED'` → 0 dòng: đọc lại để trả `ALREADY_CHECKED_IN` (kèm giờ đã vào) hoặc `VOIDED`.
3. Kiểm vé thuộc event của organizer đang soát.
- **Test**: 2 cổng quét cùng 1 vé song song → đúng 1 thành công.

### Task 5.3 – Transactional Outbox
Vấn đề: gửi email trong transaction → email đã gửi nhưng DB rollback (hoặc ngược lại DB commit mà email lỗi).
- Khi PAID/REFUNDED/… chỉ **insert `outbox_events`** cùng transaction (`event_type = 'TICKETS_ISSUED'`, `payload` JSONB gồm bookingId, email, danh sách mã vé).
- `OutboxPublisher` `@Scheduled`: `SELECT … WHERE published_at IS NULL ORDER BY id LIMIT 50 FOR UPDATE SKIP LOCKED` → gửi qua `JavaMailSender` (Mailpit ở dev) → set `published_at`.
- Migration **`V8__outbox_retry.sql`**: thêm `attempts INT NOT NULL DEFAULT 0`, `last_error TEXT`, `next_attempt_at TIMESTAMPTZ`; lỗi thì tăng attempts + backoff luỹ thừa, quá 5 lần thì dừng (dead letter) và log.
- Đây là **at-least-once** → có thể gửi trùng email; giải thích và (tuỳ chọn) chống trùng ở phía nhận bằng id sự kiện.
- Email HTML có ảnh QR nhúng (inline attachment).

**Dòng CV**: *Phát hành vé điện tử mã QR ký HMAC, soát vé chống quét trùng đồng thời; gửi email bất đồng bộ bằng Transactional Outbox (at-least-once, retry có backoff, `SKIP LOCKED`).*

**Câu hỏi**: Dual-write problem là gì? Outbox khác gì gửi email trong `@TransactionalEventListener(AFTER_COMMIT)`? At-least-once vs exactly-once? Khi nào thay polling bằng CDC (Debezium) / Kafka? Vì sao QR không chỉ là UUID trần?

---

## Mốc 6 – Hiệu năng & quan sát (tạo SỐ LIỆU cho CV)

### Task 6.1 – 3 chiến lược chống bán lố có thể hoán đổi
```java
public interface InventoryStrategy { void reserve(List<Item> sortedItems); void release(...); }
```
- `PessimisticLockStrategy`: `SELECT … FOR UPDATE` rồi kiểm và trừ trong Java.
- `AtomicUpdateStrategy`: câu UPDATE có điều kiện (Mốc 3).
- `RedisLuaStrategy`: tồn kho đặt trong Redis (`stock:{ticketTypeId}`), script Lua kiểm-và-trừ nguyên tử; DB ghi booking sau. Phải xử lý: nạp tồn kho vào Redis khi publish, **trả lại Redis khi DB lỗi / hết hạn**, và job đối soát Redis ↔ DB. (Giữ `CHECK` ở DB làm lưới an toàn cuối.)
- Chọn bằng `app.booking.inventory-strategy=atomic|pessimistic|redis` (`@ConditionalOnProperty`).
- Bonus: optimistic lock + retry để thấy nó tệ thế nào khi tranh chấp cao.

### Task 6.2 – Load test bằng k6
Thư mục `loadtest/`: `seed.sql` (1 event, 1.000 vé, 5.000 user + token sẵn), `booking-spike.js`:
```js
export const options = { scenarios: { spike: { executor: 'ramping-arrival-rate',
  startRate: 50, timeUnit: '1s', preAllocatedVUs: 500,
  stages: [{ target: 1000, duration: '30s' }, { target: 1000, duration: '60s' }] } } };
```
Đo cho **mỗi chiến lược**: throughput (req/s), p50/p95/p99, tỉ lệ lỗi 5xx, số vé bán ra vs tồn kho (phải = 1.000, **0 bán lố**), số deadlock/timeout. Chạy app bằng Docker với giới hạn CPU/RAM cố định để công bằng. Ghi bảng vào README:

| Chiến lược | Req/s | p95 (ms) | p99 (ms) | Lỗi 5xx | Bán lố |
|---|---|---|---|---|---|
| Pessimistic lock | … | … | … | … | 0 |
| Atomic UPDATE | … | … | … | … | 0 |
| Redis Lua | … | … | … | … | 0 |

Kèm 1–2 câu phân tích (vì sao cái nhanh nhất nhanh, cái giá phải trả là gì). **Đừng bịa số — chạy thật, chụp ảnh Grafana.**

### Task 6.3 – Rate limit
Bucket4j + Redis (proxy manager Lettuce) – khoá theo `userId` cho `POST /bookings` (vd. 5 req/10s) và theo IP cho `/auth/login` (chống brute force). Vượt → **429** + header `Retry-After`, `ErrorCode.RATE_LIMITED`. Test bằng MockMvc.

### Task 6.4 – Cache
`@Cacheable("events")` cho chi tiết/ danh sách sự kiện công khai (Redis, TTL 30–60s), `@CacheEvict` khi organizer sửa/publish. **Không cache `available_quantity`** lâu (hoặc tách riêng, TTL vài giây) — giải thích trade-off tính tươi của dữ liệu.

### Task 6.5 – Quan sát
- `docker-compose.yml` thêm Prometheus + Grafana (provision sẵn datasource + dashboard JSON trong repo).
- Metric tự định nghĩa bằng Micrometer: `bookings_held_total`, `bookings_sold_out_total`, `bookings_expired_total`, `payments_ipn_total{result}`, timer cho `BookingService.hold`. Dashboard: RPS, p95, Hikari pool active/pending, JVM.
- Log có `traceId` (Micrometer Tracing) + log dạng JSON ở profile prod.

### Task 6.6 – Mini JDBC mapper: Reflection + Generic + Annotation *(khóa – buổi 31–32, repo `Project-Annotation`)*
Khóa học tự viết `@TableJDBC`, `@ColumnJDBC`, `SimpleJdbcRepository<T>` và `ResultSetMapper` để hiểu ORM làm gì bên dưới. Ở đây dùng lại ý tưởng đó cho **truy vấn báo cáo chỉ đọc** (Task 6.7). Báo cáo là chỗ JPA vụng về nhất, nên có lý do thật để viết.
- Package `common/jdbc`:
  ```java
  @Retention(RUNTIME) @Target(RECORD_COMPONENT)  // hoặc FIELD nếu dùng class
  public @interface SqlColumn { String value(); }

  public final class RowMapperFactory {
      // Cache theo Class<T>: reflection chậm, chỉ phân tích mỗi kiểu 1 lần
      private static final Map<Class<?>, RowMapper<?>> CACHE = new ConcurrentHashMap<>();
      public static <T extends Record> RowMapper<T> of(Class<T> type) { ... }
      // Dùng type.getRecordComponents() → tên cột từ @SqlColumn (không có thì snake_case của tên field)
      // → đọc rs.getObject(col, component.getType()) → gọi canonical constructor
  }

  public class ReportQuery {                      // bọc NamedParameterJdbcTemplate
      public <T extends Record> List<T> list(String sql, Map<String, ?> params, Class<T> type) { ... }
  }
  ```
- Dùng: `reportQuery.list(SALES_BY_TICKET_TYPE_SQL, Map.of("eventId", id), TicketTypeSales.class)`.
- **Bẫy**:
  - Cột thiếu hoặc sai kiểu → ném lỗi rõ ràng nêu tên cột và tên field, không để `NullPointerException`.
  - `BigDecimal`/`Instant` cần chuyển kiểu (`rs.getObject(col, OffsetDateTime.class).toInstant()`).
  - Tham số SQL **luôn** bind, không nối chuỗi.
- **Test** (không cần Spring): record có `@SqlColumn` map đúng; thiếu cột thì báo lỗi đúng tên; gọi 2 lần chỉ phân tích reflection 1 lần.
- **Câu hỏi**: Reflection dùng ở đâu trong Spring (DI, `@Autowired`, Jackson, Hibernate)? Vì sao chậm và cách giảm (cache, `MethodHandle`)? Type erasure là gì, vì sao phải truyền `Class<T>`? Retention SOURCE/CLASS/RUNTIME khác gì?

### Task 6.7 – Báo cáo cho organizer & trigger *(khóa CSDL – CTE, window function, view, trigger, stored procedure)*
- **API** `GET /api/v1/organizer/events/{id}/report` (chủ event), trả:
  - Doanh thu và số vé bán theo hạng vé, tỉ lệ lấp đầy.
  - Doanh thu theo ngày + **lũy kế** (`SUM(...) OVER (ORDER BY day)`).
  - Top 5 khách mua nhiều nhất (`DENSE_RANK() OVER (ORDER BY total DESC)`).
  - Tỉ lệ chuyển đổi HELD → PAID, số booking hết hạn.
  - Viết bằng CTE (`WITH paid AS (...), daily AS (...)`), chạy qua `ReportQuery` (6.6).
- **Migration `V9__history_and_reports.sql`**:
  ```sql
  CREATE TABLE booking_status_history (
      id BIGSERIAL PRIMARY KEY,
      booking_id UUID NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
      old_status VARCHAR(20), new_status VARCHAR(20) NOT NULL,
      changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
  );
  CREATE INDEX idx_booking_history_booking ON booking_status_history (booking_id);

  CREATE FUNCTION trg_booking_status_history() RETURNS trigger AS $$
  BEGIN
      IF TG_OP = 'INSERT' OR NEW.status IS DISTINCT FROM OLD.status THEN
          INSERT INTO booking_status_history (booking_id, old_status, new_status)
          VALUES (NEW.id, CASE WHEN TG_OP = 'UPDATE' THEN OLD.status END, NEW.status);
      END IF;
      RETURN NEW;
  END $$ LANGUAGE plpgsql;

  CREATE TRIGGER booking_status_history
      AFTER INSERT OR UPDATE OF status ON bookings
      FOR EACH ROW EXECUTE FUNCTION trg_booking_status_history();

  -- View cho báo cáo: doanh thu đã thanh toán theo hạng vé
  CREATE VIEW v_ticket_type_sales AS
  SELECT tt.event_id, tt.id AS ticket_type_id, tt.name, tt.total_quantity,
         COALESCE(s.sold, 0)    AS sold,
         COALESCE(s.revenue, 0) AS revenue
    FROM ticket_types tt
    LEFT JOIN (
         SELECT bi.ticket_type_id,
                SUM(bi.quantity)                 AS sold,
                SUM(bi.quantity * bi.unit_price) AS revenue
           FROM booking_items bi
           JOIN bookings b ON b.id = bi.booking_id
          WHERE b.status = 'PAID'
          GROUP BY bi.ticket_type_id
    ) s ON s.ticket_type_id = tt.id;
  ```
  - **Bẫy ở view** (hỏi phỏng vấn rất hay): cách viết "ngây thơ" là `ticket_types LEFT JOIN booking_items LEFT JOIN bookings ON … AND b.status='PAID'` rồi `SUM(bi.quantity)`. Nó **vẫn cộng cả vé của booking HELD/EXPIRED**, vì điều kiện nằm trong `ON` của LEFT JOIN không loại dòng `booking_items`. Còn chuyển điều kiện xuống `WHERE` thì hạng vé chưa bán được vé nào biến mất khỏi kết quả. Bản trên lọc `PAID` trong subquery trước rồi mới LEFT JOIN, nên tránh được cả hai.
  - Test bắt buộc: 1 hạng vé có 1 booking HELD + 1 booking PAID → `sold` chỉ tính booking PAID. 1 hạng vé chưa bán → vẫn có dòng với `sold = 0`.
  - Vì sao trigger hợp ở đây: lịch sử trạng thái được ghi **dù trạng thái đổi bằng JPA hay bằng câu UPDATE native** (Mốc 3–4 đổi trạng thái bằng UPDATE có điều kiện, nên entity listener của JPA sẽ bỏ sót).
  - Cái giá của trigger: logic ẩn khỏi code Java, khó test, và làm chậm UPDATE nóng. Ghi rõ trade-off này trong README.
- **Stored procedure / function**: chỉ viết 1 cái để biết cách gọi, ví dụ `fn_event_fill_rate(event_id) RETURNS NUMERIC`, gọi bằng `@Query(value = "SELECT fn_event_fill_rate(:id)", nativeQuery = true)`. Không chuyển nghiệp vụ chính vào stored procedure. Giải thích được vì sao (khó version, khó test, khó đổi DB).
- **Test**: booking HELD → PAID sinh đúng 2 dòng lịch sử; số liệu báo cáo khớp với dữ liệu seed tính tay.
- **Câu hỏi**: CTE và subquery khác nhau thế nào, CTE có bị materialize không (Postgres 12+)? `ROW_NUMBER`/`RANK`/`DENSE_RANK` khác gì? View và materialized view? Khi nào dùng trigger, khi nào không?

**Dòng CV**: *Load test bằng k6 (tới ~1.000 req/s): so sánh 3 chiến lược chống bán lố (pessimistic lock / atomic UPDATE / Redis Lua) — [điền số: X req/s, p95 Y ms], 0 vé bán lố; thêm rate limiting (Bucket4j + Redis), cache Redis và giám sát Prometheus/Grafana.* + *Báo cáo doanh thu cho organizer bằng CTE/window function qua mini JDBC mapper tự viết (Reflection + Generic + Annotation); lịch sử trạng thái đơn ghi bằng trigger PostgreSQL.*

**Câu hỏi**: Vì sao p99 quan trọng hơn trung bình? Connection pool nên đặt bao nhiêu (công thức HikariCP, vì sao to quá lại chậm)? Redis làm tồn kho thì nguồn sự thật ở đâu, Redis sập thì sao? Token bucket vs sliding window? Cache invalidation khó ở chỗ nào?

---

## Mốc 7 – Hoàn thiện để "trình làng"

- [ ] **Deploy**: Render/Railway/Fly.io hoặc VPS (Docker Compose + Caddy để có HTTPS). Postgres managed. Profile `prod`: không bật Swagger công khai (hoặc bảo vệ), log JSON, `JWT_SECRET` từ secret store. Thêm job CD trong GitHub Actions: build image → push GHCR → deploy.
- [ ] **7.1 – Frontend tối giản (React + Vite + TypeScript)**: danh sách sự kiện → chi tiết → chọn vé → đếm ngược 10 phút giữ chỗ → chuyển VNPay → trang "Vé của tôi" hiện QR; trang soát vé cho organizer (dùng camera quét QR – thư viện `html5-qrcode`). Access token trong bộ nhớ, refresh token trong cookie `HttpOnly` **hoặc** giải thích rõ lựa chọn của bạn. Tự sinh `Idempotency-Key` mỗi lần bấm "Đặt vé" (giữ nguyên key khi retry).
- [ ] **7.2 – Ảnh poster sự kiện lên object storage** *(khóa CSDL – buổi 24)*:
  - Dùng **MinIO** trong `docker-compose` (API giống S3) với AWS SDK v2 `S3Client`/`S3Presigner`. Lên prod đổi endpoint sang S3/R2 là xong.
  - Luồng presigned URL: `POST /api/v1/organizer/events/{id}/poster-upload-url` → server trả URL PUT có hạn 5 phút + `key` (`events/{id}/{uuid}.webp`). Trình duyệt upload thẳng lên MinIO, file **không đi qua** server Java. Sau đó gọi `PUT /…/poster { key }` để lưu `events.poster_key`.
  - Kiểm tra: content-type chỉ `image/jpeg|png|webp`, kích thước ≤ 2 MB (điều kiện trong presigned policy hoặc kiểm `HEAD` object sau khi upload), `key` phải có prefix đúng `events/{id}/` (chống gán ảnh của event khác).
  - API công khai trả `posterUrl` (public bucket qua CDN, hoặc presigned GET).
  - **Câu hỏi**: vì sao không lưu ảnh trong DB (BLOB) hay trên ổ đĩa server? Presigned URL an toàn ở chỗ nào?
- [ ] **7.3 – Trang quản trị server-side (tuỳ chọn, đúng Project 3 của khóa)** *(buổi 21–28)*:
  - Khóa học nhúng FE vào BE bằng JSP + `<form:form>` + Bootstrap + jQuery Ajax. Bản hiện đại tương đương là **Thymeleaf**.
  - Làm trang `/admin` cho ORGANIZER: bảng sự kiện có ô tìm kiếm (gọi lại API tìm kiếm 2.3), form thêm/sửa event + hạng vé, nút xoá event DRAFT. Ajax bằng `fetch` hoặc jQuery tới chính REST API.
  - Bẫy: trang server-side dùng session/cookie, còn API dùng JWT → cần 2 `SecurityFilterChain` (`@Order`): `/admin/**` form login + CSRF bật, `/api/**` stateless JWT + CSRF tắt.
  - Chỉ làm nếu muốn ôn lại Project 3. Nếu thời gian ít thì bỏ, frontend React (ở trên) đáng giá hơn cho CV.
  - **Câu hỏi**: SSR khác CSR thế nào? Forward khác redirect? `@ModelAttribute` khác `@RequestBody`? Vì sao form login cần CSRF còn API JWT trong header thì không?
- [ ] **README**: sơ đồ kiến trúc, ERD (copy từ [`docs/DATABASE.md`](docs/DATABASE.md)), sơ đồ trạng thái booking/ticket, sequence diagram luồng đặt vé–thanh toán, bảng load test, GIF demo, link deploy, link Swagger.
- [ ] Quét bảo mật: `mvn dependency-check` hoặc Dependabot; thêm **ArchUnit** test để giữ ranh giới module (vd. `booking` không truy cập trực tiếp repository của `payment`) — điểm cộng khi nói "modular monolith".
- [ ] Đo coverage bằng JaCoCo, gắn badge CI + coverage vào README.

**Dòng CV**: *Triển khai bằng Docker + GitHub Actions CI/CD lên [nền tảng], frontend React tối giản; tài liệu hoá kiến trúc (ERD, sequence diagram) và kết quả load test.*

---

## Thứ tự làm & ước lượng

| Mốc | Ước lượng | Ưu tiên cho CV |
|---|---|---|
| 2 – Sự kiện (2.0–2.3) | 3–4 ngày | Bắt buộc (nền) |
| 2 – Phần khóa học (2.1b, tìm kiếm động, 2.4–2.6) | 4–5 ngày | Cao – đây là phần **nghiệm thu khóa học**, đồng thời là bài tìm kiếm/JPA hay bị hỏi |
| 3 – Giữ chỗ | 5–7 ngày | **Cao nhất** – làm kỹ, viết README kỹ |
| 4 – VNPay | 4–5 ngày | Cao (thực tế, nhà tuyển dụng VN thích) |
| 5 – Vé & outbox | 3–4 ngày | Cao (outbox là điểm phân biệt) |
| 6 – Hiệu năng (6.1–6.5) | 4–6 ngày | **Cao** – tạo con số |
| 6 – Phần khóa học (6.6 mini JDBC, 6.7 báo cáo + trigger) | 3–4 ngày | Trung bình – đúng nội dung buổi 31–32 và phần SQL nâng cao |
| 7 – Hoàn thiện (deploy, 7.1 React, 7.2 poster) | 4–7 ngày | Cần để có link demo. 7.3 Thymeleaf là tuỳ chọn |

Nếu còn đang học khóa: làm Mốc 2 đầy đủ (kể cả phần khóa học) trước, vì nó khớp tiến độ Project 2–4. Hết thời gian thì ưu tiên: **2 → 3 → 6.2 (load test 1 chiến lược) → 5.3 outbox → 4 → 7 (README + deploy)**. Một dự án làm sâu Mốc 3 + có số load test thật mạnh hơn nhiều so với làm nông cả 7 mốc.

---

## Câu hỏi lý thuyết của khóa – trả lời bằng ví dụ trong dự án này

Các câu dưới đây lấy từ đề "Lý thuyết 01/02" và ghi chú buổi học (`be-java/*.docx`). Khi phỏng vấn, đừng trả lời như sách: luôn kèm "trong dự án vé, mình…".

| Câu hỏi | Gợi ý trả lời gắn với dự án |
|---|---|
| Maven giải quyết vấn đề gì so với dynamic project? `mvn clean install` làm gì? | Khai báo dependency trong `pom.xml`, tự tải cả dependency bắc cầu, cố định version qua `spring-boot-starter-parent` (BOM). Dự án dùng `./mvnw` để CI và máy ai cũng cùng phiên bản Maven |
| Starter là gì, dependency không ghi version thì lấy version ở đâu? | Từ `dependencyManagement` của parent. Ví dụ `spring-boot-starter-data-jpa` kéo Hibernate + HikariCP đúng cặp version |
| Spring Boot 2 ↔ Spring 5, Boot 3 ↔ Spring 6, Boot 4 ↔ Spring 7 – khác gì khi code? | Khóa học dùng Boot 2 + JDK 8, còn dự án này dùng **Boot 4 + Java 21**: `jakarta.*` thay `javax.*` (từ Boot 3), cần Java 17+, `ProblemDetail` cho lỗi, `record` làm DTO. Code mẫu cũ của khóa (`javax.persistence`, `WebSecurityConfigurerAdapter`) không chép sang được |
| SOAP vs REST? Vì sao dùng web service? | API REST JSON dùng chung cho web React, trang soát vé, và cả VNPay gọi IPN |
| JDBC có nhược điểm gì mà sinh ra JPA? ORM giải quyết gì? | Code lặp (mở/đóng connection, map ResultSet tay) – chính là cái mình tự làm lại ở 6.6. Nhưng ORM không phải lúc nào cũng tốt hơn: câu trừ vé (3.2) và báo cáo (6.7) mình viết SQL thẳng |
| 3-layer, SOLID, DI: `@Autowired` field vs constructor? | Dự án inject qua constructor (`final` field): test được không cần Spring, không bị `null`. Dependency Inversion: `PaymentGateway` là interface, có `VnpayGateway` và `FakePaymentGateway` |
| `@ControllerAdvice` để làm gì? Lỗi mà vẫn trả 200? | `GlobalExceptionHandler` + `ErrorCode` → mọi lỗi ra đúng HTTP status theo chuẩn `ProblemDetail` (RFC 9457) |
| `String` vs `StringBuilder` vs `StringBuffer` | Build câu SQL động ở 2.3 dùng `StringBuilder` (không cần thread-safe vì là biến cục bộ) |
| Forward vs redirect, SSR vs CSR | Luồng VNPay: return URL là redirect về FE. Trang 7.3 là SSR, React là CSR |
| `@RequestParam` vs `@RequestBody` vs `@PathVariable` | Tìm kiếm dùng param, tạo booking dùng body, `/{id}` dùng path. Thêm cả `@RequestHeader("Idempotency-Key")` |
| Transaction, ACID, isolation level | Toàn bộ Mốc 3–4: READ COMMITTED + UPDATE có điều kiện, `SKIP LOCKED` |
| Index B-tree, khi nào index không được dùng | `EXPLAIN ANALYZE` ở 2.3: `ILIKE '%q%'` không dùng B-tree → GIN trigram. Partial index cho job hết hạn |
| Chuẩn hoá / khử chuẩn hoá | `booking_items.unit_price` cố ý lặp giá (khử chuẩn hoá có chủ đích) để chốt giá tại lúc mua. `bookings.total_amount` lưu sẵn thay vì tính lại |

---

## Mẫu mục CV khi xong (điền số thật)

**Ticket Booking – Hệ thống bán vé sự kiện chịu tải cao** — *Backend Developer (cá nhân)* | Java 21, Spring Boot, Spring Security (JWT), Spring Data JPA, PostgreSQL, Redis, MinIO (S3), Flyway, Testcontainers, Docker, GitHub Actions, k6 | [GitHub] · [Demo]
- Xây dựng backend bán vé theo kiến trúc **modular monolith**; xác thực JWT + **refresh token xoay vòng phát hiện token bị đánh cắp**, chống dò email bằng timing, phân quyền 4 vai trò, kiểm tra sở hữu tài nguyên, giới hạn 1 phiên đăng nhập.
- Thiết kế CSDL 14 bảng (1:N, N:N, ràng buộc CHECK/UNIQUE, partial index); **tìm kiếm sự kiện đa tiêu chí** bằng custom repository + Criteria API, tối ưu bằng index GIN trigram (đo bằng `EXPLAIN ANALYZE`); báo cáo doanh thu bằng CTE/window function.
- Thiết kế luồng giữ chỗ **chống bán lố** bằng UPDATE nguyên tử + ràng buộc CHECK, khoá theo thứ tự tránh deadlock, **Idempotency-Key**, job nhả vé `FOR UPDATE SKIP LOCKED`; test **200 luồng tranh 100 vé – 0 vé bán lố**.
- Tích hợp **VNPay** (HMAC-SHA512, IPN idempotent, xử lý thanh toán đến muộn); phát hành **vé QR ký HMAC**, soát vé chống quét trùng; email qua **Transactional Outbox**.
- **Load test k6**: so sánh 3 chiến lược khoá tồn kho, đạt **[X] req/s, p95 [Y] ms**; rate limit Bucket4j, cache Redis, giám sát **Prometheus/Grafana**; CI/CD GitHub Actions, integration test với Testcontainers ([Z]% coverage).

> Khi xong hết, nói "cv cho ticket-booking" để mình review code thật và viết `PROJECT_CV.md` (5 mục như các dự án khác) với số liệu thật.
