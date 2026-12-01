# Đồng bộ nghiệp vụ từ bản tham chiếu ngày 01/12/2026

**Trạng thái triển khai mới nhất:** sau khi người dùng duyệt, V19–V21 đã áp thành
công trên Docker ứng dụng; cleanup Mongo đã chạy xong. Profile local đã nâng target
lên 21. Các đoạn mô tả "chưa áp" phía dưới ghi nhận thời điểm trước khi duyệt.

Kết quả thực tế: Flyway V19/V20/V21 đều success; 442 sản phẩm, 1.390 biến thể,
0 chênh lệch tồn. Các bảng bị bỏ đang rỗng nên archive SQL có 0 bản ghi. Mongo giữ
442 product_details, có 442 bản lưu trường cũ trong retired_feature_data, đã đổi
articles thành retired_articles và ghi marker hoàn tất cleanup.

Backend khởi động với `local,starter`; `/actuator/health` trả UP; `/`, `/products`,
`/login` đều HTTP 200. Đã dừng tiến trình kiểm tra cổng 18082 để người dùng chạy
IntelliJ. Đóng gói lại với `-DskipTests package` exit 0. Log áp migration/khởi động:
`.cache/business-sync/app-upgrade-v21.log`; log đóng gói:
`.cache/business-sync/package-v21.log`. Không gọi Gemini hoặc upload Cloudinary thật.

Nguồn: `D:\WWW\chuanbidoan\New folder\jetjetmotoshop`, từ mốc `e0cd3a8`
đến `aaf59a3` (hai commit `5bbac49`, `aaf59a3`). Chỉ sửa dự án nhận
`D:\WWW\chuanbidoan\jetjetmotoshop`. Giữ giao diện Spring MVC/Thymeleaf,
package theo lớp, JavaBean cho form, JDK 21, PostgreSQL/MongoDB Docker và `.env` hiện có.

## Những thay đổi nghiệp vụ

| Thay đổi trong nguồn | Bản Thymeleaf |
| --- | --- |
| Bỏ bài viết/FAQ/chính sách động và lập chỉ mục bài viết | Gỡ controller, service, repository, model, form, menu và template bài viết; chatbot lập chỉ mục sản phẩm |
| Bỏ yêu cầu tư vấn, lịch hẹn, ticket, chuyển chat cho nhân viên, xưởng dịch vụ và thông báo | Gỡ các route và service tương ứng; chat SSE và đặt hàng qua chat vẫn giữ |
| Bỏ reset mật khẩu qua email/quản trị và nhật ký quản trị | Giữ chức năng đổi mật khẩu khi đã đăng nhập; giữ audit AI |
| Tinh gọn nhà cung cấp, phiếu mua, biên bản bàn giao, kiểm kê và điều chỉnh tiền | Nhập kho trực tiếp qua `StockReceipt`, có mã yêu cầu chống nhập trùng, giá vốn và số khung/số máy |
| Chuyển thu tiền vào đơn hàng | `orders.cash_received`, thời điểm và người xác nhận; kiểm tra số tiền cũ để chống cập nhật đồng thời và không thu vượt tổng đơn |
| Chỉ còn thanh toán tiền mặt | Form thanh toán dùng `CASH`, đơn `RETAIL`; không còn lựa chọn chuyển khoản giả lập hoặc đặt cọc |
| Bỏ bảng theo dõi media | Vẫn giữ upload Cloudinary, kiểm tra ảnh, quyền người mua và giới hạn ảnh đánh giá; gỡ tác vụ chuyển ảnh cũ |
| Bỏ trường Mongo không còn dùng | Thu gọn `ProductDetails`, `Review`; cleanup riêng lưu trữ trường cũ trước khi gỡ, gộp fitments vào compatibleModels |

Các quyền SELLER/ADMIN đã có trong bản Thymeleaf được đối chiếu riêng; không sao chép
nguyên cấu hình role của bản React. Giữ tương thích màu Mongo cũ: màu chưa phân bổ
có tồn 0, SQL quyết định tồn và tên màu của biến thể đã tạo. Giữ Mongo optimistic
locking và seed dev phân bổ tồn màu đã có trong bản nhận.

## Migration và giới hạn triển khai

| Migration nguồn | Migration bản nhận | Tác động |
| --- | --- | --- |
| V17 | V19__trim_optional_features.sql | Chuyển trạng thái hoàn/thu hồi xe; archive các bảng tính năng bỏ vào retired_feature_data rồi drop; archive SQL được bật RLS |
| V18 | V20__compact_domain.sql | Archive nhà cung cấp/phiếu mua/bàn giao/reset mật khẩu rồi drop; thêm thông tin nhập kho vào stock_movement |
| V19 | V21__cash_on_order.sql | Chuyển tổng tiền đã nhận và người thu từ payment sang orders; archive payment rồi drop; bỏ orders.payment_method |

Không sửa migration V1–V18 đã áp. Chưa áp V19–V21 lên database Docker ứng dụng.
`application-local.properties` cố ý dừng tại V18. Mã mới có ánh xạ cột V21, nên
chưa thể khởi động trên database ứng dụng V18 cho tới khi migration được duyệt.

Cleanup Mongo chỉ chạy khi `app.retired.cleanup-enabled=true`. Nó đổi tên collection
articles sang retired_articles, lưu các trường bỏ vào retired_feature_data trước
khi unset, và có marker chống chạy lại. Chưa bật trên database ứng dụng.

## Kiểm chứng

Test chỉ dùng TEST_* ở cổng PostgreSQL 55433/MongoDB 27028, namespace mới
`motoshop_test_*`, với manifest và cleanup của chính lượt chạy. Không dùng public
hay database ứng dụng. Có test nâng dữ liệu lịch sử V8→V18→V21, archive khoản thu,
không đổi tồn, cleanup Mongo chạy lặp không nhân đôi và nạp toàn bộ catalog starter
trên V21.

Lượt cuối: `mvnw.cmd -q -Dmaven.repo.local=../.cache/maven-repository clean test`
qua `tools/test-backend.ps1`: **287 phát hiện, 286 chạy, 1 bỏ qua, 0 thất bại,
0 lỗi**, exit 0. Bài bỏ qua là `ManifestCleanupTest` vì không yêu cầu dọn một
manifest chỉ định; các bài tích hợp database đã chạy.

Log: `.cache/test-runs/20261201-052325-backend.log`; summary đi kèm
`.summary.json`. Manifest lượt này:
`.cache/test-namespaces/20535869-f69d-40eb-a075-c22f9154b113.json`, kết thúc với
`Remaining test namespaces: []`.

`mvnw.cmd -q -Dmaven.repo.local=../.cache/maven-repository -DskipTests package`
exit 0, tạo `backend/target/motoshop-0.0.1-SNAPSHOT.jar`.
Sau khi gỡ liên kết quên mật khẩu và rút gọn form đổi mật khẩu, chạy tiếp
`mvnw.cmd -q -Dmaven.repo.local=../.cache/maven-repository -Dtest=ThymeleafWebTest package`:
**20 test MVC, 0 thất bại, 0 lỗi, exit 0**, JAR được đóng gói lại. Log:
`.cache/business-sync/mvc-package.log`.
`node --check backend/src/main/resources/static/js/shop.js` và `git diff --check`
đều exit 0; quét production/test Java không còn khai báo `var`.

Test starter xác nhận 442 sản phẩm, 1.390 biến thể, 2 tài khoản, 0 SKU demo cũ,
0 chênh lệch tồn và khởi động lại không nhân đôi dữ liệu. Test Mongo xác nhận
archive nội dung/trường cũ trước khi gỡ và chạy lặp không nhân đôi.

Kiểm tra chỉ đọc database Docker ứng dụng sau lượt kiểm thử: Flyway V18,
442 sản phẩm, 1.390 biến thể. V19–V21 và cleanup Mongo vẫn chưa áp lên ứng dụng.

Chưa kiểm thử trên trình duyệt thật, chưa gọi Gemini/Cloudinary thật trong lượt này.
Không mang sang React, `.env` của nguồn, mật khẩu mới, hoặc việc dọn tài liệu/ảnh
không liên quan nghiệp vụ trong commit nguồn.
