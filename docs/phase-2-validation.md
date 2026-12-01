> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Nghiệm thu Giai đoạn 2

Ngày 22/11/2026, Asia/Ho_Chi_Minh. Backend Boot 4.0.10 / Security do BOM Boot quản lý / Java 21; AI BOM giữ 2.0.3. Đối chiếu chính thức Spring Security 7.0, không dùng jjwt-jackson.

## Kiểm thử cuối

Lệnh: trong backend với JAVA_HOME JDK 21 và Docker khả dụng:

```powershell
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=../.cache/maven-repository' test
```

Kết quả: **48 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.

| Nhóm | Số ca | Phạm vi |
| --- | --- | --- |
| ProductFacadeTest | 4 | Compose, missing details, ẩn trạng thái, khoảng giá |
| ContextStartupTest | 11 | DB/Flyway, CRUD, specs, archive/FK, version fencing, ghi Mongo ngoài SQL tx, legacy document, seeder user tắt |
| DemoUserSeederTest | 3 | Không flag không seed; prod không seed dù flag=true; bật mà thiếu password thì fail closed |
| SecurityIntegrationTest | 30 | 17 dòng/nhóm matrix × 4 vai trò, cộng 13 ca auth/security/mapping/seed |

Test DB là PostgreSQL pgvector + MongoDB standalone Testcontainers riêng, không dùng credential cloud hoặc thay đổi DB cloud. Seed password/key test sinh ngẫu nhiên, không hard-code password/hash trong migration. Context không seed user đặt flag false; context security đặt true tường minh với password test ngẫu nhiên.

## Các tiêu chí bảo mật đã chứng minh

- CUSTOMER đăng nhập /api/admin/products →403; guest →401; SELLER/ADMIN →200; admin1 /api/admin/users →200, seller1 →403.
- ADMIN kế thừa SELLER ở HTTP và method security, không kế thừa CUSTOMER. Gọi thẳng service read admin từ CUSTOMER bị từ chối.
- Register không nâng role/enabled qua JSON; BCrypt hash đúng password đầu vào, UserDto không chứa password/hash.
- locked không login; khóa customer2 qua API làm access token và refresh cũ bị từ chối. Mở khóa lại có hiệu lực. Đổi role phản ánh ngay ở token access cũ. ADMIN không tự khóa hoặc tự hạ quyền.
- JWT hết hạn, sai chữ ký, malformed, sai issuer/audience →401 JSON. JWT filter không là bean tự động.
- Refresh hash-only SQL; xoay vòng cookie; reuse token cũ →401; refresh hết hạn →401; logout xóa cookie/revoke; hai transaction refresh đồng thời chỉ một thành công.
- Cookie HttpOnly/Secure theo cấu hình/SameSite Strict/Path/Max-Age đúng; test chọn secure=true. Refresh và logout thiếu header bị 403 JSON. Origin lạ 403, preflight origin React hợp lệ 200.
- 5 login sai khóa username và IP; IP khác không né khóa username; username khác không né khóa IP. Vượt 60 auth requests/minute/IP →429.
- Quét toàn bộ mapping MVC /api/**, từng method phải có ApiAccessPolicy; path chưa phân loại từ chối cả guest (401) và admin (403).

Các dòng matrix cho cart/order/review/tracking/reco/chat/consultation/admin analytics tương lai dùng test-only controller để trả 200 sau khi đi qua chain thật. Đây là kiểm chứng quyền/matcher, không phải triển khai nghiệp vụ hoặc test IDOR đơn hàng. Auth/register/login/refresh/logout dùng endpoint thật. Các dòng công khai không có role bị cấm thì chỉ kiểm 200 theo 4 role, không cố tạo 401/403 sai ma trận.

## Cấu hình, tài liệu và giới hạn

.env vẫn ignore và không tracked. Có JWT_SECRET riêng trong .env, không đưa giá trị vào báo cáo. SEED_DEMO_USERS=false và DEMO_USERS_PASSWORD trống được giữ nguyên nếu người dùng chưa bật. Muốn tài khoản demo phải tự bật flag và nhập mật khẩu; chỉ dev, không reset user có sẵn. Không có migration mới hoặc seed mật khẩu bằng SQL trong Giai đoạn 2.

Hướng dẫn chi tiết [phase-2-security.md](phase-2-security.md); request mẫu [auth-api.http](auth-api.http). Swagger có bearerAuth để thử token. Chưa làm frontend auth queue/ProtectedRoute hoặc nghiệp vụ giai đoạn sau. Access JWT vẫn dùng tới expiry sau logout nếu user chưa bị disabled; chưa có denylist/session revocation. Rate limit in-memory một instance, không tuyên bố phân tán.

Source Giai đoạn 2 được format bằng google-java-format; log cuối .cache/phase2-final.log và surefire-reports gitignored. Lúc teardown Mongo test có thể log socket đóng sau khi container dừng, không phải test failure.

## Smoke backend cloud sau cập nhật

Đã thay backend cũ trên localhost:8080 bằng bản Security mới. Lượt khởi động kiểm tra đặt SEED_DEMO_USERS=false và SPRING_FLYWAY_ENABLED=false, không tạo tài khoản demo hay migration mới trên Supabase. Mongo seed hiện có không bị thay đổi.

HTTP thực tế trên DB Supabase/Atlas: /api/products/1=200; /api/admin/products, /api/admin/users và /api/me không Bearer đều 401 ApiError; /api/auth/refresh thiếu X-Requested-With=403 ApiError; token malformed=401; Origin lạ=403 JSON. Health db/mongo đều UP; /v3/api-docs=200 có bearerAuth. Snapshot .cache/phase2-cloud-smoke.json gitignored.

Lần khởi động đầu xung đột port do backend cũ còn chạy; đã xác định và dừng đúng PID rồi khởi động lại. Kết quả smoke chỉ ghi nhận sau khi bản Security mới phục vụ thật, không dựa HTTP 200 của bản cũ. Login đầy đủ theo các role và cập nhật user được kiểm chứng trong Testcontainers, không tự tạo user cloud khi cờ seed vẫn false.
