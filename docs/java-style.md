# Cách viết Java theo mẫu giảng viên - 26/11/2026

## Đã sửa

- Bỏ toàn bộ 687 khai báo var: 301 trong production, 386 trong test. Kiểu thay thế được lấy từ phân tích javac có xử lý Lombok, sau đó biên dịch và kiểm thử lại. Không thêm thư viện runtime để làm việc này; công cụ phân tích chỉ nằm trong cache local.
- Đổi 122 biến theo symbol Java, ví dụ p thành product, d thành productDetails, uid thành userId, cb thành criteriaBuilder. Cập nhật 21 tên field service ở controller như productFacade, orderService, authService; làm rõ keyword/brandId/categoryId/minPrice/maxPrice/colorCode nhưng giữ nguyên tên tham số URL bằng @RequestParam(value=...).
- Form MVC đều là JavaBean, với private fields, @Getter/@Setter, constructor không tham số và Bean Validation. Không còn bind record trực tiếp bằng @ModelAttribute.
- Thay các chuỗi Stream trên collection bằng for/while trong catalog, màu, giỏ, đặt/hủy đơn, gợi ý, profile, tracking analytics, chat memory, seed và kiểm tra quyền.

| Form HTML | JavaBean nhận dữ liệu | DTO gửi service |
|---|---|---|
| Đăng ký | RegisterForm | RegisterRequest |
| Hồ sơ | ProfileForm | ProfileForm |
| Thanh toán | CheckoutForm | CheckoutForm |
| Thêm giỏ | CartItemForm | CartRequests.Item |
| Đánh giá | ReviewForm | ReviewForm |
| Lái thử/báo giá | ConsultationForm | ConsultationForm |
| Bài viết | ArticleForm | ArticleForm |
| Sản phẩm | ProductForm | ProductRequest |

Hồ sơ, thanh toán, đánh giá, tư vấn và bài viết dùng cùng JavaBean Form từ controller xuống service, không tạo Request trùng dữ liệu. Đăng ký, giỏ và sản phẩm vẫn có toRequest() vì dùng chung hợp đồng JSON hoặc cần chuyển đổi dữ liệu. Các record phản hồi/API khác được giữ nguyên. Tài liệu mẫu cũng có record cho một số dữ liệu/API. Việc đổi form không làm client được phép chọn role, chủ đơn, giá hoặc tổng tiền.

## Ví dụ theo cách viết hiện tại

```java
@Getter
@Setter
public class CheckoutForm {
    @NotBlank
    private String customerName;

    @NotBlank
    private String phone;

    @NotBlank
    private String address;
    // File thật còn requestId, orderType, paymentMethod và note.
}
```

```java
@PostMapping("/checkout")
public String place(@Valid @ModelAttribute("form") CheckoutForm form,
                    BindingResult result, Model model) {
    if (result.hasErrors()) {
        model.addAttribute("cart", webCartService.get());
        return "order/checkout";
    }
    webCartService.get();
    OrderDto order = checkoutService.place(form);
    return "redirect:/orders/" + order.id();
}
```

## Những phần giữ vì chức năng

Các cấu hình Spring Security dùng lambda DSL, callback transaction và stream chat SSE vẫn giữ vì là API của framework. Production còn 4 chỗ gọi stream: hai chỗ thuộc API chat/Spring AI, một Mongo cursor stream và một lần tạo Stream để đưa vào bộ tính profile (bộ tính đã xử lý bằng Iterator/while). Không còn chuỗi map/filter/collect trên danh sách trong code nghiệp vụ. Trong test vẫn có Stream làm đầu vào/fixture cho API nhận Stream.

Giữ nguyên Java 21/Boot 4.0.10/AI 2.0.3, package theo lớp, hai database, URL, JSON, mã màu, snapshot đơn, idempotency, reserve/restore kho, quyền và consent. Không thêm tính năng, không áp migration hay thay dữ liệu cloud để đổi phong cách code.

## Kiểm chứng thật

- Quét source: 0 khai báo var trong cả main và test; 8 kiểu @ModelAttribute đều có hậu tố Form. Bằng chứng `.cache/readable-java-audit.json`.
- `tools/test-backend.ps1 -UnitOnly` thực thi Maven clean test, exit 0: 184 discovered, 102 executed/pass, 82 skipped, 0 failures, 0 errors.
- Log `.cache/test-runs/20261126-223325-backend.log`; summary tương ứng `.summary.json`.
- Thêm 6 ca hồi quy: form checkout giữ requestId và không nhận giá/chủ đơn client; đăng ký chỉ bind trường công khai; profile giữ validation/owner; review/tư vấn giữ nội dung và productId; chat memory không lưu system prompt nhưng giữ tool call/response; hội thoại hết hạn và assistant legacy không có calls vẫn xử lý đúng.
- Các test có sẵn về màu, tồn kho, ranking, profile, role, CSRF, import và template tiếp tục chạy. 82 test cloud được biên dịch nhưng bỏ qua theo UnitOnly, không coi là pass. Chưa chạy lại ghi đơn/tracking/AI thật trên cloud trong lượt này.
- `node --check backend/src/main/resources/static/js/shop.js` và `git diff --check`: exit 0. Cảnh báo LF/CRLF không phải lỗi kiểm tra.

Quy ước đã đưa vào backend/AGENTS.md để file mới tiếp tục dùng cách viết này.

## Kiểm tra giao diện sau sửa

- Khởi động backend profile verification thành công; Flyway, seed dev, vector startup và lịch tracking tắt. Health Supabase/Atlas: UP. Log `.cache/readable-java-server.log`.
- `E2E_BASE_URL=http://localhost:8081 node tools/web/ui-smoke.cjs`: exit 0. 12 đường dẫn công khai HTTP 200, màu được gửi đúng, hai màu thành hai dòng giỏ guest, mobile không overflow, guest admin chuyển login. Log `.cache/readable-java-ui.log`.
- `node tools/web/roles-and-js.cjs`: exit 0. Tài khoản demo hiện có giữ phiên qua reload; customer bị chặn admin, seller/admin vào đúng khu vực. Chat SSE/thẻ sản phẩm/429 và tắt consent được kiểm bằng intercept, không gọi LLM hoặc ghi event cloud. Log `.cache/readable-java-roles.log`.
- Cả hai bộ browser: pageErrors=[]. Không sửa template/JavaScript trong lượt làm rõ Java. Server kiểm tra đã dừng sau xác minh.

Các bằng chứng trên không thay cho kiểm thử integration ghi cloud đang opt-in; chưa nghiệm thu lại checkout/cancel thật, gộp tracking, ProfileBuilder đổi gợi ý hoặc mô hình AI thật trong lượt này.

## Kiểm chứng sau khi gom Form/Request

Ngày 26/11/2026: `tools/test-backend.ps1 -UnitOnly` chạy Maven `clean test`, exit 0: 188 test phát hiện, 106 chạy và đạt, 82 bỏ qua, 0 lỗi/failure. Các test cloud bỏ qua vì TEST_* được tắt có chủ đích; không xác nhận tích hợp cloud trong lượt này. Log: `.cache/test-runs/20261126-230427-backend.log`.

Đã bỏ HELP.md mặc định, target ở root và scripts rỗng; bỏ luật frontend-react cũ trong .gitignore. Đã bỏ OrderService.stats(), StatusCount và OrderRepository.countsByStatus(); dashboard giữ SalesDashboardService. Giữ tài liệu lịch sử, cache manifest test, migration và dữ liệu ứng dụng.
