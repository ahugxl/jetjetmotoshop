# Kiến trúc MotoShop hiện tại

Giao diện Spring MVC + Thymeleaf thay React từ 25/11/2026. Java 21, Spring Boot 4.0.10, Spring AI BOM 2.0.3. Chạy một server HTTP mặc định 8080; Supabase PostgreSQL/pgvector và MongoDB Atlas cloud, không Docker.

```mermaid
flowchart LR
  Browser[Trình duyệt] -->|HTML form + session + CSRF| MVC[controller / controller.admin]
  Browser -->|fetch SSE / tracking / gợi ý| API[api / api.admin]
  Client[REST client] -->|Bearer JWT| API
  MVC --> Service[service: nghiệp vụ, AI, tracking, gợi ý]
  API --> Service
  Service --> SQL[(Supabase PostgreSQL + pgvector)]
  Service --> Mongo[(MongoDB Atlas)]
  MVC --> Templates[templates và static]
  Templates --> Browser
```

## Cấu trúc theo lớp eshop

```text
backend/src/main/java/vn/motoshop/
  controller/         @Controller trả template
    admin/            Form quản trị
  api/                REST JSON/SSE
    admin/            REST quản trị
  dto/                DTO, request và ProductForm
  entity/             JPA và enum
  repository/         JPA repository
  document/           Mongo document
  mongo/              Mongo repository
  service/            Nghiệp vụ, tracking, gợi ý, AI, tools/advisor và giỏ web
  cart/               GuestCart @SessionScope
  security/           Web form/session, REST JWT, filters/guards/rate limiters
  exception/          ApiException
  config/             SQL/Mongo/OpenAPI/converter, properties và seed
backend/src/main/resources/
  templates/          fragments, shop, account, cart, order, admin, error
  static/             css, js, art và images
  db/                 Flyway hiện có, không thay vì đổi UI
```

## Luồng chính

1. `@Controller` gọi service, đưa dữ liệu vào `Model`, trả tên template. Form bind với `@ModelAttribute` vào JavaBean có getter/setter; Bean Validation và `BindingResult` trả form có lỗi, thành công redirect.
2. Web đăng nhập `formLogin`, session HttpOnly, CSRF form mặc định. API Bearer giữ policy cũ; fetch API bằng session web phải gửi CSRF cho thao tác ghi. Menu `sec:authorize` chỉ bổ sung cho kiểm tra quyền server.
3. Giỏ guest `@SessionScope`, từng dòng theo sản phẩm + màu. Đăng nhập redirect tới giỏ và gộp qua `CartService.merge`; chỉ xóa giỏ guest sau merge thành công. SQL giá/tồn kho/trạng thái là nguồn chính xác. Đơn snapshot tên/giá/màu; kho theo sản phẩm.
4. Mongo giữ mô tả/specs/màu, giỏ customer, review, bài viết, chat, consent/events/profiles. Không có transaction xuyên SQL/Mongo. Giữ cơ chế DRAFT → ACTIVE, bù kho và revision đang có.
5. JavaScript thuần dùng fetch + ReadableStream cho chat SSE; DOM textContent cho nội dung không tin cậy. Tracking có consent, UUID, queue/batch, dwell, IntersectionObserver, flush cuối trang. Guest dùng Beacon; phiên đăng nhập dùng fetch keepalive kèm CSRF.
6. Recommendation đọc hồ sơ rồi đối chiếu SQL. pgvector phục vụ semantic/RAG; provider/quota quyết định khả dụng AI thật. Không dùng embedding làm nguồn giá/tồn kho.

Chi tiết kiểm chứng và giới hạn tại [chuyển đổi Thymeleaf](thymeleaf-migration.md). Biên bản phase cũ mô tả các lần kiểm chứng trước chuyển đổi.

Từ 26/11/2026, toàn bộ lớp tracking/recommendation/AI đã gom theo lớp eshop; không còn ba package chức năng riêng. Xem layer-package-refactor.md và bảng di chuyển đầy đủ ở layer-package-move-plan.md.

Quy ước viết Java dễ trình bày theo mẫu: [java-style.md](java-style.md).

Cấu hình dùng application*.properties; chỉ giữ provider Gemini. Chi tiết: configuration.md.
