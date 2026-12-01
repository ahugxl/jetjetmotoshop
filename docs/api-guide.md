# Hướng dẫn REST API, Swagger/OpenAPI và Postman

## Phạm vi

Bản MotoShop Spring MVC/Thymeleaf hiện tại có hai vai trò CUSTOMER và ADMIN. REST API nằm trong `api/`, MVC trả HTML nằm trong `controller/`. Tài liệu này đối chiếu source tại commit `f7be620` và đặc tả Springdoc xuất ngày 01/12/2026 với profile `local`: **87 đường dẫn REST, 98 thao tác HTTP**.

Collection có **103 request**: 98 thao tác trên, thêm một bản login để tách CUSTOMER/ADMIN, ba request kiểm tra cài đặt và một request import chỉ profile `dev`. Đây là bộ request mẫu, không phải chứng nhận tất cả luồng nghiệp vụ đã chạy đạt.

## Các file để nộp hoặc import

| File | Công dụng |
|---|---|
| [postman/MotoShop.postman_collection.json](postman/MotoShop.postman_collection.json) | Collection Postman v2.1 |
| [postman/MotoShop.local.postman_environment.json](postman/MotoShop.local.postman_environment.json) | Môi trường local, không chứa mật khẩu/token thật |
| [openapi.json](openapi.json) | Snapshot OpenAPI từ ứng dụng; URL server được chuẩn hoá về localhost:8080 |
| [api-endpoints.md](api-endpoints.md) | Danh sách 98 thao tác và quyền tương ứng |

## Swagger/OpenAPI trực tiếp

Chạy database Docker và backend theo [README](../README.md). Với profile `local,starter`:

- Swagger UI: http://localhost:8080/swagger-ui/index.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- Health: http://localhost:8080/actuator/health

Profile local mở tài liệu công khai. Ngoài local, kiểm tra `app.security.docs-public`; khi tắt, cần đăng nhập web bằng ADMIN để mở trang tài liệu. Biểu tượng bearer trong Swagger xuất phát từ cấu hình bảo mật chung; endpoint công khai vẫn theo `ApiAccessPolicy`, không bắt JWT chỉ vì có biểu tượng khoá.

Trong Swagger, gọi `POST /api/auth/login`, lấy `accessToken`, chọn **Authorize** và nhập token. Dùng tài khoản phù hợp quyền của endpoint. Có thể xuất lại bản mới khi thay controller:

```powershell
Invoke-WebRequest http://localhost:8080/v3/api-docs -OutFile docs/openapi.json
```

Snapshot chỉ phản ánh profile đã xuất; `ProductImportController` chỉ có profile dev nên không nằm trong snapshot local.

## Import và chạy Postman

1. **Import** collection và environment JSON ở trên.
2. Chọn environment **MotoShop Local (fill credentials locally)**.
3. Đặt `baseUrl=http://localhost:8080`. Nếu thay host/port, dùng cùng một host cho toàn luồng để cookie hoạt động đúng.
4. Điền `adminPassword` từ STARTER_ADMIN_PASSWORD và `customerPassword` từ STARTER_CUSTOMER_PASSWORD trong `.env` của database mới đã nạp starter. Nếu đã đổi mật khẩu tài khoản thì dùng mật khẩu hiện tại. Username mặc định là `admin` và `customer`.
5. Gửi nhóm **00 Installation checks**.
6. Gửi **Login customer - save JWT** và **Login admin - save JWT** trong nhóm 01. Script tự lưu customerAccessToken/adminAccessToken; request ADMIN dùng token admin, request khách hàng dùng token customer. Mật khẩu và token không được điền sẵn vào file chia sẻ.
7. Gửi `GET /api/products` để lấy một productId thực; script tự lưu ID đầu tiên nếu có. Sau đó thử chi tiết, biến thể, gợi ý, `/api/me` hoặc các API GET phù hợp.

Không cần đăng nhập form `/login` trước khi dùng collection JWT. Tránh mang cookie session JSESSIONID từ phiên web sang Postman vì request PUBLIC không có Bearer nhưng có session đăng nhập sẽ phải xử lý CSRF.

### Request ghi dữ liệu

Environment mặc định `allowMutations=false`. Script collection dùng `pm.execution.skipRequest()` để bỏ qua POST/PUT/PATCH/DELETE, ngoại trừ login/refresh/logout. Sau khi xem kỹ request và chọn dữ liệu thử, đặt `allowMutations=true` để gửi từng thao tác cần kiểm tra. Cần bản Postman hỗ trợ `pm.execution.skipRequest()`; không chạy cả collection khi bật ghi vì có request DELETE, hoàn tiền, đổi kho và Reindex.

Các ID trong environment là ví dụ, không bảo đảm tài nguyên tồn tại hoặc thuộc tài khoản đang đăng nhập. Body sinh theo schema cần chỉnh cho đúng nghiệp vụ; không coi mã 404/409 do ID/trạng thái không phù hợp là lỗi collection. Các query không bắt buộc được để disabled; bật khi cần lọc. Các biến cho nguồn dữ liệu tổng quát như `resource`, `kind` phải khớp tài nguyên controller hỗ trợ.

### JWT, refresh và cookie

- Login trả TokenResponse: accessToken, tokenType, expiresIn, user. Access token gửi qua `Authorization: Bearer <token>`.
- Refresh token nằm trong cookie HttpOnly MOTOSHOP_REFRESH; Postman cookie jar lưu tự động khi login.
- Refresh/logout cần `X-Requested-With: MotoShop`; collection đã thêm header này.
- Refresh cập nhật accessToken và token của activeRole do lần login gần nhất đặt. Cookie refresh thuộc lần login gần nhất; không tự đổi activeRole sang role khác.
- Cookie không chia sẻ được giữa localhost và 127.0.0.1. Không xuất environment sau khi điền secret để đưa lên Git.

## Một số hợp đồng cần chú ý

### Thu tiền là tổng luỹ kế

`POST /api/admin/orders/{orderId}/cash-received`:

```json
{"receivedTotal": 380000, "expectedReceived": 300000}
```

Nếu đơn 380.000đ đã nhận 300.000đ và thu thêm 80.000đ, receivedTotal là 380000; expectedReceived là giá trị đã đọc trước đó để phát hiện cập nhật đồng thời. Không gửi 80000 làm tổng mới. Hoàn tiền và trạng thái đơn vẫn chịu điều kiện nghiệp vụ ở server.

### Chat SSE

`POST /api/chat` nhận message, anonymousId, conversationId tuỳ chọn và trả `text/event-stream`. Collection dùng anonymousId ổn định, tự sinh nếu chưa có. Request mặc định mở hội thoại mới; muốn nối tiếp thì thêm conversationId đã được script lấy từ sự kiện meta.

Các sự kiện có thể gồm meta, delta, products, sources, order-draft, done và error. Thẻ products chứa productIds; gọi GET /api/products/{id} để lấy dữ liệu hiển thị. Với guest, giữ cookie sở hữu chat của Postman; anonymousId một mình không thay thế bằng chứng sở hữu. Xem nội dung stream trực tiếp, không parse toàn bộ như một JSON đơn.

Chat thật cần CHAT_PROVIDER=google-genai và khóa Gemini hợp lệ. Vector/RAG cần cấu hình thêm; bộ sưu tập không chứa API key Gemini và không gọi trực tiếp Gemini bằng khóa của người dùng.

### Tracking và consent

Gửi `POST /api/track/consent` trước `POST /api/track/events`, dùng cùng anonymousId/sessionId và cookie jar. Cookie MOTOSHOP_TRACKING được cấp bởi server; không tự viết giá trị cookie. Mẫu event PRODUCT_VIEW có eventId, ts, productId và dwellMs. Request JSON đã dùng đúng tên eventType của backend.

Để thử tắt consent, sửa consent=false rồi gửi lại; xác nhận sự kiện không được chấp nhận theo chính sách. Đây là thao tác ghi dữ liệu thử, chỉ chạy khi đã bật allowMutations và chủ động muốn ghi hành vi. Không dùng phiên ADMIN để giả làm hành vi CUSTOMER.

### Upload, import và Reindex

- Upload dùng multipart/form-data: chọn file ở trường file; để Postman tự tạo boundary, không tự đặt Content-Type. Cloudinary là dịch vụ tùy chọn.
- Import dev nhận `{"filePath":"../data/import/products.json"}`: đây là đường dẫn trên máy chạy backend. Profile local trả 404 vì endpoint không đăng ký. Dùng môi trường dev riêng; không bật dev vào DB starter chỉ để thử import.
- Reindex REST: POST /api/admin/ai/reindex, khác form MVC POST /admin/reindex. Cần ADMIN, VECTOR_ENABLED=true và embedding model/số chiều khớp database. Khi vector tắt, 503 “Chưa bật VectorStore” là phản hồi dự kiến. Query onlyMissing=true có thể bật để bổ sung mục còn thiếu; thao tác có thể gọi API embedding và tiêu thụ quota.

### Những đường dẫn không có trong REST

CRUD sản phẩm cơ bản, giỏ hàng, checkout và chuyển trạng thái đơn chủ yếu đi qua form Thymeleaf. Không có các API giả như POST /api/cart hoặc POST /api/orders chỉ vì bản React trước từng dùng chúng. Các form POST cần session/CSRF và dùng trực tiếp trên website.

## Phản hồi lỗi

| HTTP | Ý nghĩa thường gặp |
|---|---|
| 400 | Thiếu tham số, JSON/validation không hợp lệ |
| 401 | Thiếu JWT hoặc thông tin xác thực không hợp lệ |
| 403 | Sai quyền, sai chủ sở hữu, thiếu CSRF/header hoặc cookie proof |
| 404 | Không có tài nguyên hoặc endpoint không bật trong profile |
| 409 | Xung đột tồn kho, trạng thái hoặc dữ liệu đã thay đổi |
| 429 | Rate limit; đăng nhập sai nhiều lần có thể bị chặn 5 phút |
| 503 | Vector/AI hoặc dịch vụ phụ thuộc chưa sẵn sàng |

ApiExceptionHandler trả ApiError với timestamp, status, error, message, path và fieldErrors. Với SSE, lỗi có thể đến qua event error sau khi HTTP đã bắt đầu stream; HTTP 200 một mình không chứng minh toàn lượt chat thành công.

## Kết quả kiểm tra của lượt tạo tài liệu

Đã kiểm tra trên backend local tạm, tắt AI/vector và không chạy request ghi nghiệp vụ:

| Kiểm tra | Kết quả |
|---|---|
| Health, GET sản phẩm, OpenAPI | 200 |
| Login CUSTOMER, login ADMIN | 200 |
| GET /api/me với mỗi role | 200 |
| Khách gọi GET /api/admin/promotions | 401 |
| CUSTOMER gọi GET /api/admin/promotions | 403 |
| ADMIN gọi GET /api/admin/promotions | 200 |

Tổng 10 kiểm tra HTTP có kết quả mong đợi. Đã parse JSON, đối chiếu đủ 98 operation trong collection, kiểm cú pháp 104 đoạn script Postman và xác nhận environment không có secret đã lưu. Chưa chạy bằng giao diện Postman/Newman; chưa thực thi toàn bộ 103 request, upload cloud, chat thật, tracking hay Reindex trong lượt này. Bản mô tả không thay thế kiểm thử nghiệp vụ đầy đủ.
