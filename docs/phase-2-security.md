> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Giai đoạn 2: Security, JWT và quản lý tài khoản

## Phạm vi đã triển khai

CustomUserDetailsService đọc SQL users; DaoAuthenticationProvider với BCrypt và ProviderManager; JwtService dùng Nimbus qua spring-security-oauth2-jose do Boot quản lý. Không dùng jjwt-jackson, không ghép Jackson 2 vào payload JWT của Boot 4. JwtAuthenticationFilter không là bean/Component, chỉ được tạo trong từng chain.

JWT HS256 sống 30 phút, subject là user ID bất biến, có issuer/audience/expiry/jti. Decoder cố định HS256, kiểm tra issuer=motoshop và audience=motoshop-api, không có grace period nhận token đã hết hạn. Mỗi request Bearer nạp lại enabled và role từ SQL; không dùng role được model/client/token tự khai. Access token chỉ trả JSON; React tương lai giữ trong memory, không localStorage.

Một chain /api/**, chain Actuator riêng, chain cuối bảo vệ Swagger/static và từ chối các URL còn lại. ApiAccessPolicy là danh sách quy tắc HTTP rõ ràng; đường dẫn/phương thức không khớp bị denyAll. Anonymous có ROLE_GUEST. ADMIN chỉ kế thừa SELLER, không kế thừa CUSTOMER. @PreAuthorize bảo vệ ProductFacade, ProductCoreService, ProductDetailsService, UserAdminService và me; tham số admin=true của đọc sản phẩm không mở cửa vượt quyền.

## API

| Method | Path | Hợp đồng |
| --- | --- | --- |
| POST | /api/auth/register | username/email/password/fullName, phone/address tùy chọn; luôn CUSTOMER enabled=true, không nhận role; 201 UserDto |
| POST | /api/auth/login | username/password; 200 TokenResponse + refresh cookie |
| POST | /api/auth/refresh | Cookie và X-Requested-With: MotoShop; xoay vòng cookie, trả access token mới |
| POST | /api/auth/logout | Header như refresh; thu hồi refresh hiện tại, xóa cookie, 204; không yêu cầu access token |
| GET | /api/me | Bearer hợp lệ; UserDto không password/hash/token |
| GET | /api/admin/users | ADMIN, phân trang page/size 1–100 |
| PATCH | /api/admin/users/{id}/enabled | ADMIN, body {"enabled":true/false}; không tự khóa |
| PATCH | /api/admin/users/{id}/role | ADMIN, body {"role":"ROLE_CUSTOMER/ROLE_SELLER/ROLE_ADMIN"}; không tự hạ quyền |

API catalog đọc công khai; admin catalog SELLER/ADMIN. Quy tắc đã chuẩn bị cho cart/order/review CUSTOMER; nội dung/track/reco/chat/tư vấn công khai đúng ma trận; admin orders/articles/consultations SELLER/ADMIN; users/analytics/reindex ADMIN. Không tạo endpoint nghiệp vụ các giai đoạn sau chỉ để làm test.

Lỗi 401/403 từ filter, method security hoặc controller trả ApiError chung, không redirect. Swagger dev có scheme bearerAuth và nút Authorize; login/refresh không cần Bearer, client nên bỏ Authorization ở các endpoint auth. Filter bỏ qua auth để access token hết hạn không ngăn refresh. Swagger production cần ADMIN; health công khai chỉ trạng thái tổng ở prod. Header security mặc định của Spring Security áp dụng, không tắt toàn bộ headers.

## Refresh và cookie

Refresh ngẫu nhiên 48 byte (64 ký tự URL-safe), lưu SQL chỉ SHA-256 hash; có expires_at/revoked_at, sống 7 ngày. Rotation khóa dòng refresh trong transaction SQL và tiêu thụ token cũ một lần; token cũ bị dùng lại trả 401. Hai refresh cạnh tranh chỉ một thành công. User disabled không login/refresh được và token access hiện có bị từ chối ở request tiếp theo.

Cookie MOTOSHOP_REFRESH: HttpOnly, SameSite=Strict, Path=/api/auth, Max-Age=604800. Dev tùy COOKIE_SECURE; prod mặc định Secure=true. Cookie xóa dùng cùng path/cờ, Max-Age=0. Login/refresh gửi Cache-Control:no-store. Logout thu hồi refresh của phiên hiện tại; access JWT đã phát vẫn có thể dùng đến hết hạn 30 phút nếu user còn enabled. Chưa có denylist/access-token session revocation hoặc thu hồi toàn bộ token family khi phát hiện reuse; không tuyên bố logout vô hiệu tức thì mọi bản sao access token.

API Bearer stateless tắt CSRF. Vì refresh/logout dùng cookie tự gửi, bắt buộc header X-Requested-With: MotoShop, kết hợp SameSite Strict và CORS allowlist. Header không là bí mật, mà ngăn HTML form cross-site tự tạo yêu cầu hợp lệ. CORS chỉ cho origin trong CORS_ORIGINS và các header/method cần thiết, allowCredentials=true, không wildcard. Vite proxy giúp SPA gọi /api cùng origin; gọi cross-origin trực tiếp phải dùng credentials:include. Không tự đọc refresh cookie bằng JavaScript.

## Chống dò mật khẩu

Mặc định /api/auth/** tối đa 60 request/phút/IP. Login sai 5 lần trong 5 phút khóa tạm 5 phút theo cả username và IP. Thành công xóa bộ đếm username, không xóa lịch sử IP. Trả 429 khi bị giới hạn, không tiết lộ username tồn tại. Không tin X-Forwarded-For khi chưa cấu hình proxy tin cậy.

Bộ đếm Caffeine giới hạn 10.000 khóa và tự hết hạn, phù hợp một instance dev. Chưa có store rate limit phân tán; khi chạy nhiều instance cần thiết kế riêng, không coi mỗi-instance quota là quota toàn cụm.

## Cấu hình và seed

| Biến | Ý nghĩa |
| --- | --- |
| JWT_SECRET | Bắt buộc, Base64 ít nhất 32 byte ngẫu nhiên; không có default source |
| CORS_ORIGINS | Danh sách origin React, mặc định http://localhost:5173 |
| COOKIE_SECURE | Dev mặc định false; prod config true |
| AUTH_REQUESTS_PER_MINUTE | Mặc định 60 |
| LOGIN_MAX_FAILURES | Mặc định 5 |
| SEED_DEMO_USERS | Mặc định false; true tường minh mới bật seeder |
| DEMO_USERS_PASSWORD | Bắt buộc khi seed, ít nhất 8 ký tự và tối đa 72 byte UTF-8; BCrypt lúc chạy |

DemoUserSeeder chỉ tồn tại khi profile dev và seed flag=true, không seed bằng Flyway. Tạo admin1/seller1/customer1/customer2/locked, role tương ứng ADMIN/SELLER/CUSTOMER/CUSTOMER/CUSTOMER; locked disabled. Bỏ qua tài khoản đã có, không tự reset password/role/enabled. Không hard-code password/hash trong migration. Production không có seeder kể cả flag bật. Không có migration SQL mới trong Giai đoạn 2 vì bảng users/refresh_token đã có từ V2.

.env đã có JWT_SECRET riêng được sinh ngẫu nhiên nếu trước đó chưa khai báo; không in key ra chat/log. SEED_DEMO_USERS vẫn false và DEMO_USERS_PASSWORD vẫn trống nếu người dùng chưa tự bật/điền. Không bật cờ hoặc tạo mật khẩu demo thay người dùng. File .env được ignore và không tracked.

## Kiểm thử và phần chưa triển khai

Đã chạy 48 test với PostgreSQL pgvector và MongoDB Testcontainers riêng, không gọi LLM hoặc ghi DB cloud. 17 trường hợp ma trận, mỗi trường hợp thử GUEST/CUSTOMER/SELLER/ADMIN. Endpoint các giai đoạn sau được mô phỏng bằng controller chỉ nằm trong test để kiểm matcher (không chứng minh nghiệp vụ, IDOR đơn hàng, quota chatbot hoặc cá nhân hóa đã chạy).

Test quét toàn bộ MVC mapping /api/**, từng HTTP method phải có policy rõ; URL không phân loại phải 401 với guest, 403 kể cả ADMIN. Filter JWT không được tự đăng ký thành bean. Test thật auth xác nhận CUSTOMER 403 /admin/products, guest 401, SELLER và ADMIN 200, ADMIN /users 200; method security chặn gọi service bỏ qua controller. Các ca khóa user, đổi role với token cũ, tự khóa/hạ quyền, token expiry/signature/issuer/audience, hash-only refresh, rotation/reuse/concurrency/logout, CORS/header, brute force/rate limit và seed điều kiện đều PASS.

Order/cart/review/tracking/chat API chưa triển khai. Khi tạo order service phải kiểm order.user.id bằng principal và chỉ trả dữ liệu của người gọi, không dựa mỗi role matcher; hiện chưa có API đơn hàng để tuyên bố đã nghiệm thu IDOR. Frontend auth store, Axios refresh queue và ProtectedRoute vẫn thuộc giai đoạn React, chưa được viết ở bước backend này.

## Tài liệu chính thức đã đối chiếu

- [DaoAuthenticationProvider 7.0](https://docs.spring.io/spring-security/reference/7.0/servlet/authentication/passwords/dao-authentication-provider.html) và constructor UserDetailsService.
- [Authorization/RoleHierarchy 7.0](https://docs.spring.io/spring-security/reference/7.0/servlet/authorization/architecture.html).
- [Authorize requests 7.0](https://docs.spring.io/spring-security/reference/7.0/servlet/authorization/authorize-http-requests.html).
- [Nimbus secret-key builder 7.0](https://docs.spring.io/spring-security/reference/7.0/api/java/org/springframework/security/oauth2/jwt/NimbusJwtEncoder.SecretKeyJwtEncoderBuilder.html).

Mã eshop đã được đọc lại ở đường dẫn thực tế D:/WWW/chuanbidoan/eshop/.../security; không có reference/eshop trong kho. Giữ nguyên tinh thần service authorization, fresh-user lookup và filter không Component; thay cookie access JWT/Thymeleaf bằng Bearer SPA cùng refresh cookie riêng.
