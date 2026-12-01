# MVC và API hiện tại

Ứng dụng chính là Thymeleaf. Controller trả HTML và nhận form nằm trong `controller/`; `api/` chỉ giữ JSON/SSE còn có mục đích sử dụng.

## MVC - thao tác qua trình duyệt

| Nhóm | Đường dẫn | Quyền |
|---|---|---|
| Cửa hàng | /, /products, /motorcycles, /accessories, /search, /products/{slug} | Công khai |
| Nội dung | /about, /contact, /news, /policies, /articles/{slug} | Công khai |
| Tài khoản | /login, /register, /profile, POST /logout | Theo phiên / đã đăng nhập |
| Giỏ | /cart, POST /cart/add, /cart/update, /cart/remove/{id} | Guest session hoặc CUSTOMER |
| Đơn | /checkout, /orders, /orders/{id}, POST /orders/{id}/cancel hoặc /pay | CUSTOMER |
| Khách hàng mở rộng | /account/addresses, /wishlist, /reviews, /appointments, /tickets, /services, /returns, /warranties, /quotes, /chat-orders, /notifications | CUSTOMER |
| Bảo mật tài khoản | /password/request, /password/reset, /account/password | Công khai hoặc đã đăng nhập tùy tác vụ |
| Đánh giá | POST /products/{id}/reviews | CUSTOMER đã mua |
| Tư vấn | POST /consultations | Công khai |
| Quản trị | /admin, /admin/products/**, /admin/orders/**, /admin/consultations/**, /admin/articles/** | SELLER/ADMIN |
| Nghiệp vụ cửa hàng | /admin/business/**: biến thể/kho, xe số khung, nhập hàng, quầy, tiền, lịch hẹn, dịch vụ, đổi trả/bảo hành | SELLER/ADMIN |
| Đặc quyền | /admin/users/**, /admin/analytics, /admin/references/**, /admin/business/media, password-resets, audit, ai-audit, POST /admin/reindex | ADMIN |

Form ghi phải có CSRF. Service vẫn kiểm tra quyền, ownership, tồn kho và trạng thái nghiệp vụ.

## REST còn dùng cho tích hợp và nghiệp vụ

| File | Mục đích |
|---|---|
| AuthController | Cấp/refresh/thu hồi JWT cho HTTP client nhập dữ liệu; giữ mẫu Spring Security JWT và kiểm thử token. Web vẫn dùng formLogin. |
| UserController, AccountSecurityController | GET/PATCH /api/me và đổi/khôi phục mật khẩu cho HTTP client. Web dùng form riêng. |
| ProductController | GET /api/products và /{idOrSlug}: thẻ sản phẩm trong chat và công cụ kiểm tra catalog. |
| ChatController | POST /api/chat SSE, GET history, DELETE hội thoại. |
| TrackingController | Consent/events/link và DELETE /api/me/tracking cho quyền riêng tư. |
| VectorController | Gợi ý dùng trên trang; semantic-search/reindex dùng công cụ kiểm tra/importer. |
| admin/ProductImportController | Import JSON bằng token ADMIN, chỉ profile dev. |
| StoreController, LifecycleController | Biến thể, kho, xe vật lý, thanh toán tiền mặt, giao nhận, đổi trả/bảo hành và lịch sử theo chủ sở hữu. |
| CommerceController, CounterSalesController | Nhà cung cấp, nhập hàng, bán tại quầy, lịch hẹn, hỗ trợ, xưởng, chi phí/lợi nhuận và báo giá. |
| WishlistController, ReviewManagementController, ChatOrderController, SaleDocumentsController | Yêu thích, quản lý đánh giá, dự thảo đặt hàng từ chat và giấy tờ đơn. |
| PublicMediaController, admin/MediaController | URL ảnh công khai, upload/migrate ảnh tùy cấu hình Cloudinary. |
| ChatHandoffController, admin/AiAuditController | Chuyển tư vấn cho nhân viên và xem audit AI. |
| admin/AdminReferenceController, admin/DataReconciliationController | Hãng/danh mục và kiểm tra đồng bộ SQL/Mongo cho quản trị. |
| ApiExceptionHandler | Trả lỗi JSON đồng nhất cho các REST còn lại. |

CRUD cửa hàng cơ bản qua Thymeleaf gọi trực tiếp service; REST mới chỉ phục vụ các hợp đồng tích hợp ở bảng trên. `ApiAccessPolicyTest` quét mapping REST hiện có và kiểm luật truy cập; không có luật wildcard bao trùm toàn `/api/admin/**`, `/api/orders/**` hoặc `/api/products/**`. API quản trị mới yêu cầu ADMIN; form nghiệp vụ MVC cho SELLER vẫn bị server kiểm tra.

Không xóa JWT, refresh_token, các service/DTO/repository nghiệp vụ hoặc migration lịch sử. V9–V18 mới chưa được áp lên cloud trong lượt ghép nghiệp vụ; xem [đối chiếu](business-port.md).
