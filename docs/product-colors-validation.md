> Biên bản lịch sử của bản React trước chuyển đổi. Giao diện hiện tại và kết quả kiểm chứng mới nằm ở [thymeleaf-migration.md](thymeleaf-migration.md). Kết quả SQL V8 vẫn là bằng chứng riêng về schema cloud.

# Chọn màu sản phẩm, giỏ và snapshot đơn — mức B

Ngày 23/11/2026. Lượt triển khai chỉ dùng terminal/công cụ sửa file, không khởi động backend/importer hoặc áp cloud. Sau khi được duyệt, lượt kiểm tra bổ sung đã xác minh V8 và SQL cloud thật; xem [biên bản V8](v8-cloud-validation.md).

## Phạm vi đã triển khai

- Mongo `product_details.colors` dùng DTO `ProductColor{name,code,hex,image,gallery}`. `ProductRequest`/`ProductDto`, importer, schema và seed đã cập nhật. Mã màu duy nhất, lowercase, tối đa40 ký tự; đổi tên không tự đổi code. Admin editor nhận JSON màu có kiểm tra và báo lỗi tại form.
- `ProductColorMongoConfig.LegacyColorReader` chuyển String→ProductColor khi đọc, không chạy update hàng loạt. Jackson2 importer và Jackson3 HTTP đều đọc được chuỗi màu cũ. Đen/Đỏ/Trắng/Xanh dương có mã phổ biến; tên khác dùng slug+hash xác định, không dựa thứ tự. Màu mới nên khai code rõ ràng và giữ nguyên mã.
- Cart document/DTO/request/service/store dùng khóa `productId+colorCode`. Các màu là các dòng riêng; merge/update/delete/cleanup theo khóa ghép. PUT/DELETE `/api/cart/items/{id}` nhận query `colorCode`; POST items và merge nhận code trong JSON. Client cũ thiếu mã mặc định màu đầu tiên khi sản phẩm có màu; không màu thì null. Mã rõ ràng không thuộc sản phẩm bị từ chối, không tự đổi sang màu khác.
- Cart GET đánh dấu màu đã xóa là không khả dụng; vẫn cho xóa dòng đó. Kiểm tồn kho theo tổng số lượng mọi màu. Guest localStorage và merge giữ mã; trường hợp thêm màu khác trong lúc merge không bị xóa nhầm.
- CheckoutService giữ snapshot dòng giỏ, OrderService resolve màu và đóng băng tên trước reserve. Reserve/hoàn kho gom theo productId, không thêm kho riêng từng màu. OrderDto và màn hình giỏ/checkout/đơn customer/admin hiển thị mã/tên snapshot. Đơn cũ giữ màu NULL; không suy đoán màu lịch sử.
- ADD_TO_CART server và PRODUCT_VIEW client có colorCode tùy chọn; kiểm mã với sản phẩm và giữ hợp đồng cũ khi thiếu field. Không đổi consent/proof/eventId/weights/profile.
- ProductPage chọn màu đầu tiên, tôn trọng `?mau=red`, sửa query không hợp lệ và giữ query khác. Button có swatch hex, aria-pressed, bàn phím native + Arrow/Home/End. Ảnh và gallery theo cùng lựa chọn, reset ảnh khi đổi màu; thiếu ảnh riêng dùng mặc định. Sản phẩm không màu không có picker. Nút thêm xe/đặt cọc và phụ kiện đều gửi code.
- 30 SVG do dự án tự vẽ trong `frontend/public/art/colors/`: cùng hình theo 5 màu × 3 loại × 2 khung nhìn. Đây là minh họa giữ chỗ, không ảnh thật hoặc ảnh tải bản quyền. Seed mới dùng object; demo cũ có mã phổ biến được gắn ảnh minh họa khi tạo ProductDto, không ghi đè Mongo. Fixture import chỉ đổi file local, chưa nhập cloud.

## Migration V8: đã xác minh SQL cloud

[V8__order_item_colors.sql](../backend/src/main/resources/db/migration/V8__order_item_colors.sql) là số tiếp theo sau V7; không sửa migration cũ. Thêm color_code/name nullable; tìm và bỏ unique hai cột cũ; thêm `UNIQUE NULLS NOT DISTINCT(order_id,product_id,color_code)` và check định dạng mã. Cần PostgreSQL>=15. Ràng buộc NULL ngăn hai dòng không màu trùng sản phẩm trong cùng đơn.

**V8 đã có trên cloud và checksum đã được validate sau phê duyệt.** Không chạy lại migration. SQL PostgreSQL thật đã được kiểm trong namespace test riêng và dọn sạch; dữ liệu order_item ứng dụng không đổi. Chưa chạy toàn bộ checkout HTTP với DB cloud; unit/mock và SQL probe riêng được báo tách biệt. Giữ nguyên file migration đã áp, kể cả comment lịch sử ở dòng đầu, để không đổi checksum.

## Kết quả lệnh cuối

| Lệnh | Kết quả thực tế |
|---|---|
| `mvnw.cmd -q -Dmaven.repo.local=../.cache/maven-repository clean test` (JDK21, qua `tools/test-backend.ps1 -UnitOnly`) | exit0; **161 ca báo cáo, 79 chạy đạt, 82 bỏ qua, 0 failures/0 errors** |
| `npm run build` | exit0 |
| `npm run lint` | exit0 |
| `npm run test` | exit0; **34/34, 8 file** |
| `playwright test colors.e2e.ts` | exit0; **2/2, 7.5s**; API được fulfill cục bộ, không backend/cloud writes |
| `git diff --check` | exit0 |

Backend xóa TEST_* trong tiến trình nên các test cloud/cleanup opt-in được bỏ qua rõ lý do. Unit mới: 3 ca Mongo converter/Jackson/validation; 5 ca cart (tách màu, merge, stock, legacy, cleanup); 1 ca snapshot và hoàn kho. Mongo mapping converter là thật nhưng không mở kết nối; repository/JPA/inventory là mock trong unit. SalesIntegrationTest đã bổ sung snapshot/hoàn kho/NULL uniqueness với DB thật, bị skip trong lượt Maven nêu trên vì lúc đó V8 chưa được duyệt. Lượt bổ sung chỉ chạy SQL probe thật, không chạy lại toàn bộ Spring integration suite.

Frontend kiểm DOM thật qua jsdom: chọn màu đổi ảnh/gallery, keyboard/focus, URL chia sẻ, guest hai dòng, customer truyền đúng code, không màu gửi null và ẩn picker, fallback ảnh. Kiểm thêm guest merge theo màu và tracking payload. E2E Chrome desktop/mobile tải SVG thật, đổi màu/URL, thêm hai dòng và xóa đúng một màu; viewport390 không tràn ngang; luồng đầu kiểm không có pageerror. Không phải E2E dữ liệu backend thật.

Node hiện22.12 thấp hơn engines>=22.13, vẫn chạy được các lệnh; nên dùng phiên bản đúng khi tái lập. Build có warning annotation Zod đã có, không phải lỗi. Một lint do xuống dòng optional property access sau formatter đã sửa và chạy lại đủ build/lint/test cùng E2E; không còn lỗi cuối.

## Bằng chứng local

- Backend: `.cache/test-runs/20261123-031219-backend.log` và `.summary.json`.
- Frontend: `.cache/colors-{build,lint,test}-final.log`, `.cache/colors-frontend-final-results.json`.
- E2E: `.cache/colors-playwright-final.log`, `.cache/colors-playwright-results.json`.
- [Desktop](screenshots/colors-desktop.png), [Mobile](screenshots/colors-mobile.png). Ảnh chụp dùng fixture giao diện, có nhãn minh họa.

Thanh toán tiếp tục mô phỏng; chưa có upload ảnh hoặc tồn kho/giá riêng từng màu (mức C). Không thay đổi các phần đó.
