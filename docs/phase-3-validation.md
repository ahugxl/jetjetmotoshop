> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Nghiệm thu Giai đoạn 3

Ngày 22/11/2026, Asia/Ho_Chi_Minh. Mã và kiểm thử đã hoàn tất; triển khai cloud đang chờ xác nhận riêng.

## Kết quả cuối

Trong backend, JAVA_HOME JDK 21, Docker khả dụng:

```powershell
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=../.cache/maven-repository' test
```

**64 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS.** PostgreSQL pgvector và MongoDB standalone Testcontainers thật, không dùng DB cloud cho fixture. Kết quả cuối nằm trong .cache/phase3-final.log và backend/target/surefire-reports (gitignored).

| Nhóm | Số ca | Kết quả |
| --- | --- | --- |
| ProductFacadeTest | 4 | PASS |
| ContextStartupTest | 11 | PASS: Flyway V1/V2/V3/V4, catalog/SQL-Mongo, tx boundaries và seed |
| SalesIntegrationTest | 16 | PASS: nghiệp vụ và HTTP bán hàng |
| DemoUserSeederTest | 3 | PASS: opt-in/dev-only/không password thì không seed |
| SecurityIntegrationTest | 30 | PASS: auth, matrix và quét mapping hiện có |

## Tiêu chí chính

- Hai thread có principal khác nhau, transaction/connection riêng, cùng mua stock=1: đúng một thành công, một 409; stock=0, đúng một order_item và chỉ một PURCHASE.
- Đơn có hai sản phẩm, sản phẩm sau hết hàng: tồn sản phẩm trước khôi phục về trước giao dịch, không có đơn theo requestId, giữ giỏ, không phát PURCHASE.
- Sản phẩm không ACTIVE bị từ chối, không trừ kho.
- Customer B GET/cancel/pay đơn của A qua HTTP đều 404; SELLER không dùng endpoint đơn riêng CUSTOMER. List chỉ của owner.
- Request gửi price/totalAmount/unitPrice/quantity giả không ảnh hưởng checkout: nguồn là giỏ Mongo + UPDATE RETURNING SQL. Snapshot giữ giá/tên cũ sau khi catalog thay đổi.
- Retry cùng requestId trả cùng order ID, không trừ kho lại; V4 unique key theo user bảo vệ cạnh tranh.
- Customer và staff hủy cùng một đơn đồng thời: cả hai thấy CANCELLED, stock hoàn đúng một lần. Hủy lặp không cộng kho tiếp.
- BANKING pay mô phỏng, không nhảy NEW→DONE/SHIPPING khi chưa PAID; COD và DEPOSIT đi đúng luồng riêng; DONE không bị hủy.
- Xe tính cọc theo rate cấu hình (test default 20%); giỏ trộn xe/phụ kiện rollback, kho giữ nguyên.
- Mongo cleanup lỗi sau commit không làm đơn thất bại; snapshot giỏ khác revision không bị xóa mất thay đổi mới.
- Cart Mongo không lưu giá/tên/tồn kho, TTL 30 ngày có thật trong index; GET dùng giá/tồn kho SQL hiện tại. CRUD/merge/validation HTTP và giới hạn role đạt.
- Review trước khi DONE bị từ chối; duplicate bị chặn; review của hai khách mua DONE cập nhật count=2/avg=4; hai review đồng thời cũng giữ đúng thống kê. GET công khai và DTO product có reviewCount.
- Guest gửi tư vấn không có userId; user xác thực được gắn ID từ server. Staff xử lý đúng NEW→CONTACTED→DONE, không nhảy/đảo terminal; khách không xem khu staff.

## Security regression

Test matrix giữ 17 trường hợp × 4 role nhưng chạy trên servlet test riêng với policy/filter thật, không đăng ký controller giả trùng API production. Business API thật được kiểm tra trong SalesIntegrationTest. Test quét mapping lấy toàn bộ controller ứng dụng thật, các method /api/** phải có policy. Auth/refresh/khóa user và method security trước đó vẫn PASS.

## Artifact và kiểm tra khác

- Migration mới: backend/src/main/resources/db/migration/V4__sales_workflows.sql, chỉ thêm orders.checkout_key UUID và unique index(user_id,checkout_key), không sửa/xóa V1–V3 hoặc dữ liệu cũ.
- Index mới Mongo: carts userId unique và updatedAt TTL 30 ngày; reviews productId+createdAt desc, userId+productId unique.
- Quy tắc/API ở phase-3-sales.md, request mẫu ở api-surface.md, data-allocation.md và README đã cập nhật.
- google-java-format và git diff --check được kiểm tra sau patch cuối. .env vẫn ignored, không tracked; DEPOSIT_RATE chỉ là cấu hình không secret trong .env.example.
- Chưa thêm stock_movement (tùy chọn). TrackingPublisher có adapter log tạm, chưa ghi user_events Mongo hoặc hoàn thành consent/analytics của Giai đoạn 4.
- Merge giỏ là cộng số lượng, chưa có khóa retry riêng; sau lỗi mạng không rõ kết quả, client cần đọc lại trước khi gửi lại. Cleanup và review projection eventual, không có transaction xuyên DB/outbox tự phục hồi.

## Triển khai cloud đang chờ xác nhận

Lệnh khởi động Giai đoạn 3 có Flyway V4 và tạo Mongo indexes đã bị auto-review từ chối vì chưa có xác nhận riêng cho thay đổi DB Supabase/Atlas ở giai đoạn này. Lệnh không được thực thi. Không dùng đường vòng để ghi cloud; không tạo đơn/review/tư vấn demo trên cloud. Backend cloud đang chạy trước đó vẫn là Giai đoạn 2, chưa phải bản bán hàng mới.

Đề nghị xác nhận phạm vi: áp V4 (thêm cột/index SQL), tạo index carts/reviews và khởi động lại backend với mã Giai đoạn 3; giữ SEED_DEMO_USERS=false, không tạo giao dịch hoặc review thử trên cloud. Sau khi được phép mới thực hiện health/Swagger smoke và cập nhật kết quả.
