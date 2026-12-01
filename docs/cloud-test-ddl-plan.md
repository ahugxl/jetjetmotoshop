# Kế hoạch thay đổi cloud của bộ test — chờ duyệt lần chạy đầu

Không dùng Docker. Phạm vi chỉ bộ test backend Maven, không chạy E2E hay model trả phí. Người dùng đã cho phép dùng chung project Supabase và cluster Atlas, nhưng yêu cầu duyệt danh sách thao tác trước lần ghi đầu tiên của cơ chế mới này.

## PostgreSQL

Mỗi lớp tích hợp trong ContextStartupTest, ChatIntegrationTest, VectorIntegrationTest, SalesIntegrationTest, SecurityIntegrationTest, TrackingIntegrationTest và StoreBusinessIntegrationTest tạo **một schema và một role riêng** dạng `motoshop_test_<lớp tối đa 8 ký tự>_<12 hex ngẫu nhiên>` (tối đa 35 byte). Không dùng `IF NOT EXISTS` để nhận nhầm tài nguyên cũ.

1. Ghi manifest dự định vào `.cache/test-namespaces/<run UUID>.json`, không lưu password/URI. Kiểm tiền tố và khác schema/database ứng dụng.
2. Trong một transaction quản trị: `CREATE ROLE <tên> NOLOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS`; `GRANT <role> TO <current_user>` để kết nối test có thể `SET ROLE`; `COMMENT ON ROLE` đánh dấu run UUID; `CREATE SCHEMA <tên> AUTHORIZATION <role>`; `COMMENT ON SCHEMA` cùng dấu sở hữu; `REVOKE ALL ON SCHEMA <tên> FROM PUBLIC`.
3. `SET LOCAL ROLE` và kiểm role không có quyền CREATE trên public hoặc INSERT/UPDATE/DELETE/TRUNCATE/REFERENCES/TRIGGER trên bảng public. Nếu có quyền: rollback cả role/schema, từ chối test. Không thay quyền schema public để né kiểm tra.
4. Mọi kết nối ứng dụng test/Flyway `SET ROLE <role test>`; JPA/Flyway/VectorStore trỏ rõ schema test. Flyway tạo bảng/chỉ mục/FK/constraint, áp các file lịch sử V1, V2, V4–V9 và nghiệp vụ mới V10–V18 **chỉ trong schema test**. V10 tạo và nạp `product_variant` từ `product_color_stock`; V11–V17 tạo bảng nghiệp vụ/ảnh; V18 bật RLS và thu hồi quyền Data API cho bảng mới. V1 có `CREATE EXTENSION IF NOT EXISTS vector`; extension hiện có được tái sử dụng, không di chuyển/drop/reindex extension hoặc bảng vector ứng dụng.
5. Test chạy SELECT/EXPLAIN và INSERT/UPDATE/DELETE dữ liệu fixture (catalog, user, token, cart reference, order, item, consultation, vector, biến thể, nhập hàng, tiền mặt, bảo hành, dịch vụ). Các lệnh không có schema được giải quyết trong schema test đã migrate. `public`/`extensions` chỉ còn trong search path để tìm kiểu/hàm/operator pgvector đã cài, không phải nơi lưu bảng test. Role test không có quyền ghi bảng public; assertion tích hợp kiểm lại điều này. Không `TRUNCATE` hoặc `DROP` tài nguyên ứng dụng.

## MongoDB Atlas

1. URI cấu hình phải có database dạng `motoshop_test_*`, khác database ứng dụng; URI này chỉ là điểm cấu hình. Mỗi lớp thực sự dùng database mới cùng tên schema test.
2. Kiểm database mới chưa tồn tại; tạo collection `_motoshop_test_owner` và insert marker run UUID. Ghi trạng thái tạo vào manifest.
3. Tạo collection/index/TTL bằng cấu hình ứng dụng; insert seed demo và dữ liệu fixture; find/aggregate/explain, update/delete fixture trong database test. Không đọc/ghi collection ứng dụng, không thay Atlas user/network settings.

## Dọn sau thành công hoặc lỗi

`afterAll` dọn lớp tương ứng; JVM shutdown hook thử lại phần còn sót. Ngay trước mỗi lệnh xóa phải kiểm tiền tố, không trùng namespace ứng dụng, có trong manifest của run và marker trên server khớp run UUID.

- `dropDatabase()` chỉ database Mongo đã đánh dấu của run.
- `DROP SCHEMA "motoshop_test_..." CASCADE` chỉ schema đã đánh dấu của run.
- `DROP ROLE "motoshop_test_..."` chỉ role đã đánh dấu, sau khi schema đã dọn.
- Cập nhật manifest trạng thái cleaned/cleanup-incomplete, in danh sách còn sót. Mất điện/kill cưỡng bức có thể không chạy hook; khi đó phục hồi đúng **một manifest**, không quét/xóa theo wildcard tiền tố.

Không tự dọn namespace test cũ chưa có manifest của cơ chế này. Không ARCHIVE/DELETE sản phẩm PHASE9 hiện có, bao gồm ID72–77. V6 đã có trong lịch sử Flyway dev (success=true), nên giữ nguyên V6; không đổi tên migration đã áp, không tự tạo/áp V8 trùng nội dung.

## E2E PHASE9 — đề xuất, chưa thực hiện

Ưu tiên chạy một backend riêng dùng namespace test và endpoint E2E riêng. Nếu vẫn dùng dev: mỗi run ghi manifest ID/slug/SKU vừa tạo, `afterAll` đọc lại qua API và kiểm ID+SKU/slug+runId rồi gọi DELETE API để ARCHIVED; retry cleanup khi lỗi và in ID còn sót. Không dò và lưu trữ hàng loạt theo `PHASE9-*`, không đụng ID từ lượt cũ. Bài reindex phụ thuộc sản phẩm của cùng run phải hoàn tất trước cleanup. Đây là đề xuất, hiện chưa chạy hoặc chỉnh dữ liệu sản phẩm.
