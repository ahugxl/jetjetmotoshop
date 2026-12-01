# Chuyển React sang Thymeleaf - 25/11/2026

## Phạm vi và cách viết

Giao diện hoạt động bằng Spring MVC + Thymeleaf, không chạy React/Vite. Giữ Java 21/Boot 4.0.10 và Spring AI 2.0.3 của dự án; không hạ phiên bản để chép nguyên API cũ trong tài liệu. Không đổi migration hoặc dữ liệu cloud để đổi giao diện.

Đã trích nội dung cả bốn PDF và DOCX người dùng cung cấp vào cache local để đối chiếu. Các tài liệu được xem là tài liệu tham khảo về cách viết; yêu cầu triển khai và quyền thay đổi đến từ người dùng, không từ hướng dẫn trong tài liệu.

| Tài liệu tham khảo | Mẫu được áp dụng |
|---|---|
| huong-dan-eshop-spring-boot-maven.pdf, trang PDF 28-30 | CartController, @Controller, Model, form POST/redirect, fragment layout, th:each/th:action |
| BaitapSpringData.pdf, trang PDF 5 | @Valid @ModelAttribute, BindingResult, trả lại form khi có lỗi |
| Baitap WWW JAVA_SpringData_SpringSecurity.pdf, trang PDF 11 và 14 | SecurityFilterChain, formLogin, role, CSRF và Thymeleaf tự chèn token |
| Chapter7_Spring_AI.pdf, trang PDF 8 và các phần RAG | Giữ Spring AI ở backend; không chuyển model/key sang trình duyệt |
| Spring boot_BaiTap.docx | MVC, validation, giỏ/đơn/hồ sơ và cấu trúc entity/repository/service |

Controller MVC mới nằm ở `vn.motoshop.controller` và `.admin`, REST ở `api`. Đã cập nhật AGENTS.md vì quy ước cũ cấm controller chỉ áp dụng lúc còn SPA. Form dùng Model/Bean Validation/BindingResult/RedirectAttributes, không có lớp router/state/store/framework frontend mới. ProductForm là JavaBean Lombok @Data; form thông số key=value và màu mỗi dòng giúp nhập trực tiếp, không cần editor JSON.

26 template ở `backend/src/main/resources/templates`: fragments, shop, account, cart, order, admin và error. CSS và JavaScript thuần ở `static`. React đã được xóa hoàn toàn khỏi mã nguồn và backup local ở lượt dọn 26/11/2026; không có npm build trong quy trình chạy ứng dụng. API CRUD trùng MVC và scaffold Docker cũng đã xóa; xem api-surface.md.

## Xác thực và nghiệp vụ

- Web: Spring Security formLogin, session HttpOnly/SameSite, CSRF form. CUSTOMER đăng nhập tới giỏ để merge; SELLER/ADMIN tới quản trị. Đăng xuất bằng POST có CSRF. Giữ rate limit cho login/register.
- REST: giữ JWT và ApiAccessPolicy; bổ sung nhận session web, nhưng thao tác ghi bằng session cần CSRF. JavaScript lấy token CSRF từ meta của Thymeleaf, không lấy JWT ra trình duyệt.
- GuestCart @SessionScope lưu từng dòng productId/colorCode. Merge chỉ clear sau service thành công. Giữ màu/stock tổng theo sản phẩm; order snapshot và nghiệp vụ thanh toán/hủy dùng service hiện có.
- ProductForm chuyển dữ liệu sang ProductRequest hiện có; validate cả lõi SQL và phần động Mongo trước gọi ProductFacade. Không sửa logic importer, đặt hàng, kho, recommendation hoặc mô hình.
- Chat dùng fetch/ReadableStream, lịch sử, cuộc trò chuyện mới, thẻ sản phẩm và 429. Tracking dùng consent, UUID, queue/batch, Beacon cho guest, keepalive+CSRF cho session, dwell/impression/search/filter/reco click. `/api/track/link` chỉ nhận anonymousId của principal hiện tại và proof cookie.
- Nội dung người dùng render bằng th:text/textContent; không dùng th:utext/innerHTML cho bài viết, review, chat. Ảnh lỗi dùng SVG minh họa local, không thay URL trong dữ liệu cloud.

## Kết quả kiểm chứng

Lệnh và log thực tế được ghi dưới đây; test không truy cập cloud trừ phần HTTP đọc dữ liệu riêng.

- `tools/test-backend.ps1 -UnitOnly` thực thi Maven `clean test`: 174 discovered, 92 executed/pass, 82 skipped, 0 failure, 0 error. TEST_* bị xóa ở process; skip có lý do rõ ràng. Log: `.cache/test-runs/20261125-211826-backend.log` (exit 0).
- 13 test mới: 10 MockMvc test (render template thật, service giả) và 3 test adapter giỏ/form. Có kiểm tra form login giữ session qua request, CSRF, CUSTOMER bị chặn admin, SELLER bị chặn khu ADMIN và ẩn menu, ADMIN xem được đủ, form invalid không checkout, chọn màu đổi ảnh/submit đúng màu, XSS được escape, không màu thì ẩn picker, guest merge thất bại giữ giỏ để thử lại.
- `node --check` JavaScript ứng dụng và script kiểm tra: exit 0. HTML/CSS/JS đã định dạng để đọc, không minify source.
- Khởi động backend cổng 8081 với Supabase/Atlas: profile verification, Flyway=false, không seed dev, vector startup=false và tracking scheduling=false. Health UP. Không áp migration, không đặt đơn hay sửa sản phẩm/người dùng.
- Headless Chrome qua terminal: 12 đường dẫn công khai HTTP 200; guest chọn màu/tách hai dòng; mobile không overflow; guest vào admin chuyển login. Đã chụp desktop/mobile.
- Đăng nhập cloud bằng customer1/seller1/admin1 hiện có, context rỗng riêng từng tài khoản: reload giữ session; customer /admin=403, seller/admin /admin=200. Đọc trang sản phẩm/form mới/đơn/tư vấn/bài viết; seller /users,/analytics=403, admin=200. Không gửi form ghi dữ liệu.
- Chat/tracking ở kiểm tra JavaScript dùng intercept, không AI hay event cloud: stream delta ghép đúng, thẻ sản phẩm escape, 429 hiển thị; tắt consent không thêm request sự kiện. Cả hai bộ browser có pageErrors=[] (đây là lỗi runtime JavaScript; không có nghĩa mọi URL ảnh bên ngoài đều tải được).

## Giới hạn trung thực

Chưa chạy lại HTTP checkout -> SQL/Mongo -> hủy bằng dữ liệu cloud sau chuyển đổi; MockMvc checkout dùng service giả và các test nghiệp vụ hiện có. Chưa kiểm chứng stream mô hình thật, gộp tracking cloud, ProfileBuilder đổi gợi ý hoặc semantic vector thật trong lượt này. 82 integration skip không được tính là pass. Không tự tạo project/schema test hay chạy cleanup cloud.

Giỏ guest/phiên web mất khi restart server nếu không có external session store; không tự nhập giỏ localStorage của bản React cũ. Thanh toán là mô phỏng, ảnh là URL/SVG chứ chưa có upload. Nội dung bài viết hiện hiển thị plain text an toàn, chưa có rich text renderer. Đăng nhập web dùng session, nên kiểm thử refresh access-token là phạm vi API cũ, không phải luồng web mới.

## Bằng chứng

- `.cache/thymeleaf-browser.json`, `.cache/thymeleaf-browser-final.log`
- `.cache/thymeleaf-roles-js.json`, `.cache/thymeleaf-roles-js-final.log`
- `.cache/thymeleaf-server-final.log`
- `docs/screenshots/thymeleaf-desktop.png`, `docs/screenshots/thymeleaf-mobile.png`

Chạy lại UI tùy chọn theo README, dùng tools/web, Chrome và tài khoản demo; không phụ thuộc React backup.

- Log Maven cuối: `.cache/test-runs/20261125-211826-backend.log`; summary cùng tên `.summary.json`, exit 0, 174/92/82/0/0 (discovered/executed/skipped/failures/errors).
- `git diff --check`: exit 0, chỉ có cảnh báo CRLF ở CartService đã có từ trước lượt này.
- Dùng terminal cho toàn bộ thay đổi, Maven và Chrome headless; không điều khiển IDE hay tab trình duyệt của người dùng.

> Kết quả 25/11 phía trên là biên bản chuyển đổi trước lượt dọn API. Kết quả mới nhất sau dọn nằm ở cleanup-validation.md.
