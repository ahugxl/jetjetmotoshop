> Cập nhật 25/11/2026: Web Thymeleaf dùng formLogin + session HttpOnly + CSRF, API giữ Bearer JWT và chấp nhận session web khi kèm CSRF cho thao tác ghi. Các phần JWT dưới đây áp dụng cho REST, không còn là cơ chế đăng nhập của trang web. MVC /admin dùng cùng role và service policy; xem architecture.md.

# Thiết kế xác thực và phân quyền MotoShop

Trạng thái: bản thiết kế gốc. Giai đoạn 2 đã triển khai và kiểm thử các API hiện có; xem phase-2-security.md và phase-2-validation.md cho phạm vi/kết quả thực tế. API nghiệp vụ tương lai vẫn là thiết kế.

## Đăng nhập và JWT

- Mật khẩu BCrypt; UserDetailsService đọc bảng `users`. Đăng nhập bằng AuthenticationManager và DaoAuthenticationProvider: filter/controller tiếp nhận thông tin → manager → provider → UserDetailsService → UserDetails → Authentication hợp lệ. Với đăng nhập, phát token từ Authentication đã xác thực; với request Bearer, filter xác minh token rồi thiết lập SecurityContextHolder cho request đó.
- Access token sống 30 phút, gửi bằng Authorization: Bearer. React giữ trong bộ nhớ, không localStorage. Không lưu SecurityContext vào HTTP session.
- Mỗi request có token phải xác minh chữ ký/thời hạn và nạp lại user từ SQL, kiểm tra enabled và quyền hiện tại; không tin role cũ trong token. User bị khóa không đăng nhập được, request dùng access token cũ bị từ chối ngay khi kiểm tra lại DB.
- JwtAuthenticationFilter không gắn `@Component`; chỉ đăng ký trong security chain để tránh chạy hai lần.
- Chọn thư viện JWT sau khi xác minh tương thích Boot 4/Jackson 3; chưa mặc định sao chép jjwt-jackson từ eshop.

## Refresh token và logout

- Refresh token có thời hạn 7 ngày, là giá trị ngẫu nhiên đủ mạnh; SQL `refresh_token` chỉ lưu bản băm, user, thời hạn, trạng thái thu hồi và thông tin cần thiết cho rotation. Không log giá trị token.
- Cookie HttpOnly, SameSite=Strict; Secure ở prod. Cấu hình Path phải bao phủ các endpoint cần cookie refresh, gồm logout. Xóa cookie với cùng Path khi logout.
- Mỗi lần refresh: kiểm tra cookie, user.enabled và hạn dùng; trong một transaction SQL tiêu thụ token cũ một lần và lưu hash token mới. Cạnh tranh giữa hai request không được phát hai token kế tiếp hợp lệ từ cùng token cũ.
- Logout thu hồi refresh token của phiên hiện tại và xóa cookie; React bỏ access token trong bộ nhớ. JWT access token đã phát vẫn có thể dùng đến hết 30 phút nếu chưa hết hạn và user còn enabled. Nếu cần logout vô hiệu ngay cả access token đã bị sao chép thì phải chốt thêm cơ chế thu hồi access token; chưa mặc nhiên coi việc thu hồi refresh là thu hồi JWT.
- Khi refresh token hết hạn/không hợp lệ/đã thu hồi hoặc user bị khóa, trả 401 theo ApiError chung.

## Role và bảo vệ service

DB chỉ có ROLE_CUSTOMER, ROLE_SELLER, ROLE_ADMIN; ROLE_GUEST chỉ gán cho anonymous qua `.anonymous(a -> a.authorities("ROLE_GUEST"))` khi triển khai.

RoleHierarchy duy nhất được yêu cầu: ROLE_ADMIN > ROLE_SELLER. SELLER và ADMIN không kế thừa CUSTOMER. Bật EnableMethodSecurity; cấu hình hierarchy nhất quán cho kiểm tra HTTP và method security. Service có PreAuthorize; IDOR còn phải kiểm tra chủ sở hữu dữ liệu.

Đăng ký luôn tạo ROLE_CUSTOMER; DTO không có trường role. Không cho client thay đổi role hoặc enabled thông qua DTO cập nhật hồ sơ thông thường.

| Chức năng hiện tại | GUEST | CUSTOMER | SELLER | ADMIN |
| --- | --- | --- | --- | --- |
| Catalog/nội dung HTML, GET /api/products và /api/products/{id} | Có | Có | Có | Có |
| Consent/events, gợi ý, chat | Có | Có | Có | Có |
| Giỏ HTML | Session | Mongo | Không mua hàng | Không mua hàng |
| /checkout, /orders/**, POST review | Chuyển login | Có, đúng chủ đơn/đã mua | 403 | 403 |
| POST /consultations | Có | Có | Có | Có |
| /admin, sản phẩm/đơn/tư vấn/bài viết | Chuyển login | 403 | Có | Có |
| /admin/users, /admin/analytics, POST /admin/reindex | Chuyển login | 403 | 403 | Có |
| POST /api/admin/import/**, /api/admin/ai/reindex | 401 | 403 | 403 | Có |

API CRUD trùng MVC đã xóa. Danh sách đầy đủ: [api-surface.md](api-surface.md).

Đăng nhập/đăng ký/refresh không đòi access token: client bỏ Bearer khi gọi các endpoint này. Refresh phải dùng được khi access token đã hết hạn. Dấu “–” trong ma trận mô tả luồng sử dụng, không phải cấm người dùng đã có tài khoản sử dụng refresh cookie của mình.

CUSTOMER chỉ xem/hủy đơn có `order.user.id` bằng ID user đang xác thực, không lấy ID chủ đơn từ request làm căn cứ. SELLER/ADMIN xem tất cả qua endpoint admin riêng. Tool chatbot gọi cùng service đã kiểm tra quyền và sở hữu, không để prompt hoặc tham số LLM quyết định user hiện tại.

## CORS, CSRF và lỗi

- Chỉ cho phép origin cấu hình bằng property; không wildcard khi gửi credentials. Frontend/backend nên cùng site để SameSite=Strict không cản refresh cookie; khác origin vẫn cần CORS và credentials phù hợp.
- API dùng Bearer không dựa vào session; API dùng session web bắt buộc CSRF cho thao tác ghi. Refresh dùng cookie nên bắt buộc header tùy biến với giá trị cố định, ví dụ X-Requested-With: MotoShop, cùng SameSite=Strict và CORS giới hạn origin. Comment code cần giải thích: browser không tự thêm header này vào yêu cầu cross-site thông thường; preflight chỉ được chấp nhận cho origin cấu hình. Header không phải bí mật và không thay thế kiểm soát CORS.
- Áp dụng kiểm tra tương tự cho logout nếu logout xác thực bằng refresh cookie vì đây cũng là thao tác thay đổi trạng thái dựa trên cookie.
- Controller advice, authentication entry point và access denied handler trả cùng ApiError JSON. Chưa xác thực: 401; đã xác thực nhưng thiếu quyền: 403; không redirect HTML. Không trả password, hash refresh hay stack trace.
- Một chain cho `/api/**`, chain riêng `/actuator/**`. Quyền Actuator, Swagger và URL ngoài hai matcher cần được chốt khi cấu hình hạ tầng; không để matcher bỏ sót dẫn tới vô tình công khai endpoint.

## Chống dò mật khẩu

Giới hạn đăng nhập sai theo username và IP, khóa tạm vài phút; rate limit toàn `/api/auth/**`, trả 429 khi vượt giới hạn. Chọn mặc định ban đầu khi triển khai: 5 lần sai trong 5 phút thì khóa tạm 5 phút theo từng khóa username/IP; hạn mức tổng auth sẽ được cấu hình bằng property và kiểm thử theo tải demo.

Thông báo đăng nhập không tiết lộ username tồn tại hay tài khoản bị khóa. Giới hạn số khóa theo dõi để tránh tăng bộ nhớ vô hạn. Không tin X-Forwarded-For nếu chưa cấu hình proxy tin cậy. Bộ đếm in-memory chỉ phù hợp bản demo một instance; chưa tuyên bố hỗ trợ giới hạn phân tán.

## Giỏ khách và seed

GuestCart lưu trong HttpSession theo productId + colorCode. CUSTOMER đăng nhập tới /cart; WebCartService gọi CartService.merge với danh tính từ CurrentUser. Chỉ clear giỏ guest sau merge thành công. Không nhận giá hay ID chủ giỏ từ client. Không lưu token trong localStorage.

Chỉ seed tài khoản mẫu khi profile dev và biến môi trường `SEED_DEMO_USERS=true` được bật tường minh; mặc định false. Mật khẩu lấy từ `DEMO_USERS_PASSWORD`, bắt buộc có giá trị khi bật seed và được BCrypt lúc chạy. Không ghi cứng mật khẩu hoặc hash trong migration; không seed qua Flyway. Dùng ApplicationRunner có điều kiện, không ghi đè mật khẩu/user đã tồn tại. Các tài khoản: admin1 (ROLE_ADMIN), seller1 (ROLE_SELLER), customer1/customer2 (ROLE_CUSTOMER), locked (ROLE_CUSTOMER, enabled=false). Không tạo tài khoản demo ngoài dev.

## Tiêu chí kiểm thử khi triển khai

- Đăng ký không nâng quyền được; mật khẩu/hash token không xuất hiện trong API.
- Access token hết hạn/sai chữ ký bị từ chối; khóa user/đổi role có hiệu lực ở request tiếp theo.
- Refresh xoay vòng; token cũ không dùng lại; refresh đồng thời chỉ thành công một lần; logout thu hồi refresh.
- Refresh/logout dựa cookie thiếu header bị từ chối; origin lạ không qua CORS; cookie đúng cờ theo môi trường.
- Ma trận HTTP và service khớp nhau; ADMIN có quyền SELLER nhưng không có quyền CUSTOMER.
- customer1 không đọc/hủy đơn customer2 qua API hoặc chatbot; guest nhận 401, thiếu quyền nhận 403 và cùng định dạng JSON.
- Rate limit và khóa tạm hoạt động, không cho giả IP qua header không tin cậy.
