> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Nghiệm thu Giai đoạn 1

Ngày 22/11/2026 (Asia/Ho_Chi_Minh). Stack giữ Boot 4.0.10 / AI BOM 2.0.3 / Java 21; thêm springdoc 3.0.3 theo compatibility matrix Boot 4.0.x. Không triển khai Giai đoạn 2.

## Kết quả thực tế

| Kiểm tra | Kết quả |
| --- | --- |
| Unit ProductFacade | 4/4 PASS: compose SQL/Mongo, thiếu document không bịa specs, ẩn DRAFT/ARCHIVED, khoảng giá sai bị chặn |
| Testcontainers tích hợp | 8/8 PASS, PostgreSQL pgvector và MongoDB standalone thật; không dùng cloud credential |
| Tổng Maven | Tests run: 12, Failures: 0, Errors: 0, Skipped: 0; BUILD SUCCESS |
| Migrations | V1/V2/V3 chạy thành công ở dev; JPA ddl-auto=validate khởi động được với toàn bộ entity |
| API read/Swagger | Product/brand/category/article/OpenAPI/Swagger UI trả 200; ID sai 404; size sai và body thiếu trường 400, đúng ApiError |
| API admin HTTP | Tạo mũ trả 201 với specs, public GET 200, DELETE trả 204 và public GET sau xóa trả 404 |
| Specs khác loại | Tạo xe engineCc và mũ size/material qua ProductFacade thành công; cập nhật version tăng, bản cũ bị từ chối |
| Lỗi Mongo | Spy repository ném lỗi DataAccess tại write; SQL giữ DRAFT, sync lại với version mới trở về ACTIVE |
| Xóa mềm có đơn | Fixture order_item tham chiếu sản phẩm; archive không lỗi FK, dòng đơn giữ nguyên |
| Index/seed | Kiểm tra unique productId Mongo; chạy runner lại giữ số document; 70+ details/12 articles trong test (các sản phẩm test làm count tăng) |
| Format | google-java-format 1.28.0 dry-run/set-exit-if-changed PASS |
| Whitespace | git diff --check PASS |

Lệnh cuối (Windows, JAVA_HOME JDK 21, quyền Docker/JDK ngoài sandbox):

```powershell
cd backend
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=../.cache/maven-repository' test
```

Bằng chứng local gitignored: .cache/phase1-final.log, backend/target/surefire-reports. Cache tùy chỉnh chỉ để xử lý quyền workspace; lệnh thông thường .\mvnw.cmd test vẫn là hướng dẫn người dùng.

## Smoke backend chạy trên Compose local

Đã khởi động lại backend của task bằng spring-boot:run, với biến environment trỏ DB local; không điền credential giả vào các ô cloud. Thực hiện HTTP GET sau khi server sẵn sàng:

- /api/products/1: 200, id=1, price=29000000, stockQuantity=5, specs.engineCc="110", detailsAvailable=true. Giá/tồn kho SQL và specs Mongo cùng một DTO.
- /api/products?type=MOTORBIKE&brandId=1&minPrice=29000000&maxPrice=45000000&sort=priceAsc: 200, 3 kết quả, đúng hãng/khoảng giá.
- /api/brands: 8; /api/categories: 14; /api/articles: 12.
- /swagger-ui/index.html và /v3/api-docs: 200, OpenAPI có /api/products.
- /actuator/health: 200, db và mongo đều UP.

Snapshot kết quả rút gọn: .cache/phase1-smoke.json (gitignored). Giá/thông số là demo hư cấu, không phải công bố hãng.

## Cloud và giới hạn

- Đã hỗ trợ DB_URL/DB_USERNAME/DB_PASSWORD/MONGODB_URI và Flyway endpoint riêng, có .env.example cùng docs/cloud-setup.md. Đã thêm bốn ô cloud trống vào .env theo yêu cầu người dùng, giữ nguyên credential local riêng có sẵn.
- Supabase/Atlas: CHƯA XÁC MINH kết nối, TLS, IP allowlist, quyền migration/index và health cloud vì chưa có giá trị thật. Không tạo project cloud hoặc thay đổi dữ liệu cloud ở bước này. Local/Testcontainers không được diễn giải thành cloud PASS.
- Admin CRUD chưa có auth theo yêu cầu Giai đoạn 1. Không public server trước khi có Giai đoạn 2.
- Giao dịch order/refresh/consultation mới có schema/entity/repository, chưa có API nghiệp vụ hoặc auth; không tuyên bố chống oversell vì giai đoạn này chưa đặt hàng.
- ProductChangedEvent đã phát; vector_store/listener AFTER_COMMIT/reindex chưa triển khai vì thuộc AI. Xóa mềm đã được public query SQL loại bỏ.
- Hai DB không nguyên tử chung. Lỗi write có thể để DRAFT và cần sync, không có outbox/retry tự động; SQL khóa dòng trong bước complete có bao gồm thời gian Mongo write.
- Seed chỉ nạp collection rỗng; trường hợp Mongo có sẵn một phần được giữ nguyên, không tự xóa/reseed. V3 chỉ có trong Flyway location dev; không chuyển database demo thành prod bằng đổi profile.
- Không có thay đổi frontend ngoài phạm vi backend Giai đoạn 1; không lặp lại kiểm thử frontend chưa bị thay đổi.

Các nguồn đối chiếu: [springdoc compatibility](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot), [Supabase JDBC connection modes](https://supabase.com/docs/guides/database/connecting-to-postgres), [Atlas Java driver connection](https://www.mongodb.com/docs/atlas/driver-connection/).

## Cập nhật kiểm tra cloud sau khi điền .env

Ngày 22/11/2026: JDBC Supabase SELECT 1 thành công; kiểm tra metadata chỉ đọc thấy 0 trong 9 bảng ứng dụng/lịch sử Flyway được dò trong public. Chưa chạy migration cloud.

URI Atlas ban đầu chưa có tên database, đã bổ sung /motoshop vào .env (giữ nguyên credential/query). Ping sau đó thất bại MongoSecurityException, errorCode=8000, errorName=AtlasError. Cần kiểm tra Database Access user/password và URI; không xuất credential trong kết quả.

Auto-review chặn khởi động dev vì sẽ ghi migration/seed cloud; đã thực hiện thay thế chỉ đọc (JDBC read-only transaction rollback + Mongo ping), không tạo bảng/index/collection hoặc seed. Chờ xác nhận trước khi chạy V1/V2/V3 và seed Mongo trên cloud; health Spring cloud chưa được kiểm chứng.

## Cloud đã nghiệm thu sau khi cấp phép

Ngày 22/11/2026: người dùng cập nhật Atlas Database User/password và cho phép rõ ràng chạy Flyway V1–V3 cùng seed cloud. Đã khởi động Spring dev bằng cấu hình .env thật (không lưu credential vào tài liệu).

- Supabase: JDBC kết nối thành công; đọc trực tiếp flyway_schema_history xác nhận V1/V2/V3 đều success=true.
- Atlas: kết nối/xác thực thành công; đếm trực tiếp product_details=70, articles=12.
- HTTP cloud-backed API: health db=UP/mongo=UP; 70 sản phẩm đều detailsAvailable; 8 hãng, 14 danh mục, 12 bài viết.
- GET /api/products/1: price=29000000, stockQuantity=5 từ SQL và specs.engineCc="110" từ Mongo cùng DTO.
- Lọc MOTORBIKE, brandId=1, minPrice=29000000, maxPrice=45000000: 3 kết quả đúng điều kiện. Swagger trả HTTP 200.
- Ban đầu kiểm chứng trên 8081; sau đó dừng backend local của task và chuyển backend cloud về 8080, đúng proxy React. Restart giữ 70 sản phẩm và 12 bài viết, không nhân bản seed.

Trạng thái chưa xác minh cloud ở mục trước là lịch sử kiểm tra, đã được thay thế bởi kết quả này. Không thay đổi code nghiệp vụ hoặc lặp unit test vì lượt này chỉ cấu hình/chạy migration/seed và nghiệm thu deployment. Admin API vẫn chưa có auth theo phạm vi Giai đoạn 1; chỉ phục vụ localhost/dev. Log/snapshot chi tiết nằm trong .cache gitignored.

## Điều chỉnh trước Giai đoạn 2

Đã thay luồng giữ khóa SQL lúc ghi Mongo bằng stage SQL DRAFT → ProductDetailsService.write ngoài transaction SQL (NOT_SUPPORTED) → activate SQL ngắn, kiểm tra version và trạng thái trước khi đổi ACTIVE. Không chạy migration hoặc ghi cloud trong lượt sửa này.

Bổ sung syncVersion và @Version revision cho document; writer cũ không ghi đè dữ liệu mới. Document trước đây thiếu revision được nâng cấp lười bằng compare-and-set. Không đổi migration SQL đã áp dụng.

Test cuối: 15/15 PASS, 0 failures/errors/skipped trên Testcontainers riêng. Ba test bổ sung chứng minh Mongo save không có SQL transaction và connection khác lấy được row lock ngay lúc save, stale writer không overwrite/activate, document cũ cập nhật được. Test Mongo lỗi giữ DRAFT/sync phục hồi vẫn PASS. Formatter và git diff --check PASS.

Đã xác nhận docs/data-allocation.md tồn tại và cập nhật theo luồng mới. git check-ignore .env thành công, git ls-files không có .env. Quy tắc Giai đoạn 2 cập nhật trong security-design.md/README/.env.example: dev + SEED_DEMO_USERS=true mới seed, DEMO_USERS_PASSWORD bắt buộc từ môi trường và BCrypt lúc chạy, không ghi password/hash trong migration. Seeder tài khoản chưa triển khai trước Giai đoạn 2. .env hiện để SEED_DEMO_USERS=false, DEMO_USERS_PASSWORD trống.
