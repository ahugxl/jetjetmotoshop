# MVC và REST API hiện tại

Ứng dụng dùng Thymeleaf. MVC trả HTML trong `controller/`; REST JSON/SSE trong `api/`. Bản hiện tại chỉ có CUSTOMER và ADMIN.

## MVC qua trình duyệt

- Cửa hàng, danh mục, chi tiết: `/`, `/products`, `/motorcycles`, `/accessories`, `/search`, `/products/{slug}`.
- Tài khoản: `/login`, `/register`, `/profile`; form login dùng session và CSRF.
- Giỏ và đặt hàng: `/cart`, `/checkout`, `/orders`, `/orders/{id}`; thao tác của khách hàng được kiểm tra quyền/ownership tại server.
- Quản trị: `/admin`, `/admin/products/**`, `/admin/orders/**`, `/admin/business/**`, `/admin/users/**`, `/admin/analytics`, `/admin/references/**`; yêu cầu ADMIN.
- Form Reindex: POST `/admin/reindex`; REST tương ứng là POST `/api/admin/ai/reindex`.

CRUD sản phẩm, checkout và chuyển trạng thái đơn cơ bản sử dụng form MVC; không tự suy ra có REST CRUD tương ứng. Không còn form thanh toán mô phỏng `/orders/{id}/pay`. Form POST cần CSRF; không dùng collection JWT để thay việc kiểm thử các form này.

## REST cho tích hợp

Snapshot profile local ngày 01/12/2026: **87 đường dẫn, 98 thao tác HTTP**. Danh sách đầy đủ, quyền và tài liệu import:

- [Danh sách endpoint](api-endpoints.md).
- [Hướng dẫn Swagger/OpenAPI và Postman](api-guide.md).
- [OpenAPI JSON](openapi.json).
- [Postman collection](postman/MotoShop.postman_collection.json).
- [Postman environment không có secret](postman/MotoShop.local.postman_environment.json).

Các nhóm REST gồm auth/me, sản phẩm/biến thể, chat SSE, consent/tracking, gợi ý/tìm kiếm ngữ nghĩa, địa chỉ/yêu thích/đánh giá, đơn và chứng từ, kho/xe vật lý, tiền mặt/hoàn tiền, khuyến mãi/báo giá, đổi trả/bảo hành và quản trị tham chiếu/audit/đồng bộ.

`POST /api/admin/import/products` chỉ có profile dev và cần ADMIN; không có trong snapshot local. Endpoint đã nghỉ như bài viết, lịch hẹn, xưởng và chuyển chat cho nhân viên không được khôi phục bằng tài liệu cũ.

`ApiAccessPolicy` kiểm tra quyền ở URL; service còn kiểm tra vai trò, sở hữu và trạng thái nghiệp vụ. Session ghi qua REST cần CSRF theo cấu hình; JWT Bearer được xử lý riêng. Không đưa password/API key/token thật vào collection hoặc Git.
