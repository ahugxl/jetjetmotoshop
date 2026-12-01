# Dọn phần không còn dùng sau Thymeleaf - 26/11/2026

## Đã xóa

11 REST controller trùng với các form/trang Thymeleaf:

- api/ArticleController.java
- api/CartController.java
- api/ConsultationController.java
- api/OrderController.java
- api/ReferenceController.java
- api/ReviewController.java
- api/admin/AdminArticleController.java
- api/admin/AdminOrderController.java
- api/admin/AdminProductController.java
- api/admin/AdminUserController.java
- api/admin/TrackingAnalyticsController.java

Đã bỏ PATCH /api/me trùng form hồ sơ; GET /api/me giữ cho HTTP client xác minh token. Bỏ CartRequests.Quantity và helper JWT không còn được test bán hàng dùng.

Đã xóa bốn package-info.java chỉ ghi “khung package” trong security/tracking/ai/recommendation, docker-compose.yml, infra/postgres/001-vector.sql, docs/frontend-design.md, docs/history/README-react.md, docs/sales-api.http. Tổng 20 file xác định ở các nhóm trên, cộng thư mục backup React local `.cache/react-frontend-backup` (gồm source và node_modules). Không dọn toàn bộ .cache: log và manifest an toàn vẫn giữ.

## Phần giữ lại và đồng bộ

api/ còn 8 file, gồm 7 controller và ApiExceptionHandler; xem [api-surface.md](api-surface.md) cho lý do từng file. Giữ Auth/JWT/refresh vì công cụ nhập JSON vẫn cần Bearer ADMIN. Giữ service/DTO/entity/repository/document/mongo vì được MVC, chatbot và job sử dụng. Không xóa migration đã áp hoặc đổi checksum, không sửa importer.

ApiAccessPolicy bỏ các rule CRUD cũ, giới hạn GET catalog ở đường dẫn một cấp, unknown mặc định deny. Test quét đủ 18 mapping REST ở profile dev và chứng minh route CRUD cũ không còn policy. Không giữ fake controller cũ trong test để giả vờ endpoint còn tồn tại.

Test integration đã chuyển các thao tác cart/order/IDOR/pay/consultation/admin-user sang form MVC + principal/CSRF, giữ kiểm tra giá snapshot, idempotency, quyền sở hữu và trạng thái service. Startup test giữ kiểm tra SQL/Mongo và tạo/archive qua ProductFacade; POST form sản phẩm/bài viết có test MockMvc riêng. Ma trận API bỏ dòng đã xóa; ma trận MVC tiếp tục được ThymeleafWebTest kiểm tra.

Proof cookie tracking dùng Path=/ để đi theo cả form MVC lẫn API; consent cũng hết hạn cookie SPA Path=/api cũ. Đã bổ sung test cookie và sửa assertion logout cho path hiện tại, tránh mất attribution của form tư vấn sau bỏ REST. Không thay schema sự kiện.

Request mẫu HTTP, README, cấu hình mẫu và tài liệu Security/Tracking đã cập nhật. Các biên bản phase cũ giữ làm bằng chứng lịch sử, có ghi chú API cũ không còn là hợp đồng hiện hành.

## Kiểm chứng

- `tools/test-backend.ps1 -UnitOnly` thực thi Maven clean test, exit 0: 178 discovered, 96 executed/pass, 82 skipped, 0 failures, 0 errors.
- Log: `.cache/test-runs/20261126-214842-backend.log`, summary tương ứng `.summary.json`.
- TEST_* bị xóa trong process UnitOnly, integration opt-in có lý do skip rõ ràng. Các test cloud đã sửa được biên dịch nhưng chưa thực thi; không dùng số skip làm bằng chứng runtime.
- `node --check backend/src/main/resources/static/js/shop.js`: exit 0.
- `git diff --check`: exit 0; cảnh báo CRLF ở CartService thuộc thay đổi đã có trước lượt dọn.

Bằng chứng browser sau dọn sẽ được ghi dưới đây. Server kiểm tra profile verification tắt Flyway/seed dev/vector startup/lịch tracking. Không áp migration, reset dữ liệu hay tạo đơn cloud.

- `E2E_BASE_URL=http://localhost:8081 node tools/web/ui-smoke.cjs`: exit 0, 12 trang công khai HTTP 200, guest màu/tách dòng, mobile không overflow, guest admin redirect, pageErrors=[].
- `node tools/web/roles-and-js.cjs` với tài khoản demo hiện có: exit 0. Reload giữ phiên, CUSTOMER admin 403; SELLER/ADMIN trang được phép 200, SELLER khu ADMIN bị 403. Chat stream/thẻ sản phẩm/429 và tắt consent được kiểm tra bằng intercept, không ghi tracking cloud hay gọi LLM thật. Log `.cache/cleanup-roles-js.log`.
- `/actuator/health`: UP trên Supabase/Atlas. Log server `.cache/cleanup-server.log`. Server kiểm tra đã dừng sau xác minh; chạy ứng dụng bình thường theo README.
- Chưa chạy lại integration ghi cloud (đặt hàng, gộp tracking, đổi gợi ý, AI thật); chốt duyệt DDL/DML của bộ test cloud vẫn giữ nguyên.
