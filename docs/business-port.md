# Chuyển nghiệp vụ từ bản tham chiếu sang MotoShop Thymeleaf

**Cập nhật 01/12/2026:** bản tham chiếu đã tiến tới `aaf59a3`, tinh gọn nhiều
nghiệp vụ trong bảng dưới. Báo cáo đồng bộ hiện tại và các migration V19–V21 nằm
trong [business-sync-20261201.md](business-sync-20261201.md). Phần còn lại của tài liệu
này ghi nhận lần ghép trước đó, không phải danh sách chức năng hiện hành.

Ngày 30/11/2026; kiểm chứng test cập nhật 01/12/2026. Bản đối chiếu: `D:\WWW\chuanbidoan\New folder\jetjetmotoshop` (HEAD `e0cd3a8`, có thay đổi cục bộ). Bản nhận: `D:\WWW\chuanbidoan\jetjetmotoshop`. Chỉ sửa bản nhận; giao diện vẫn là Spring MVC/Thymeleaf. Không sao chép React, Docker Compose, `.env`, mật khẩu hoặc thư mục ảnh lớn của bản tham chiếu.

| Nhóm từ bản tham chiếu | Nơi dùng trong Thymeleaf | Trạng thái mã nguồn |
| --- | --- | --- |
| SKU/biến thể, giá/kho theo màu và kích cỡ, xe theo số khung/số máy | `service/StoreBusinessService`, `service/SelectionService`, `/products/{slug}`, `/cart`, `/admin/business/variants`, `/admin/business/vehicles` | Đã nối MVC; integration test chạy trên PostgreSQL/Mongo test riêng; chưa thử trên bản sao dữ liệu ứng dụng |
| Địa chỉ, yêu thích, đánh giá và ảnh đánh giá | `/account/addresses`, `/account/wishlist`, `/account/reviews`, form ảnh trên `/products/{slug}` | Đã nối MVC; quyền chủ sở hữu và giới hạn 5 ảnh được kiểm tra ở service; upload ảnh thật cần Cloudinary |
| Đặt hàng, giao/nhận tại cửa hàng, giữ hàng, huỷ/hoàn kho, khuyến mãi, giấy tờ giao xe | `/checkout`, `/orders`, `/admin/orders`, `/admin/business` | Đã nối MVC; form kiểm tra hàng hoàn gửi kết luận cho mọi dòng; giữ COD, chuyển khoản và đặt cọc **giả lập** của bản nhận |
| Nhà cung cấp, nhập hàng, bán tại quầy, tiền mặt, chi phí/lợi nhuận | `/admin/business/suppliers`, `purchases`, `counter`, `profit` | Đã nối MVC; integration test trên database test riêng đã chạy; chưa nghiệm thu bằng thao tác trình duyệt |
| Lịch hẹn, hỗ trợ, xưởng, đổi trả, bảo hành | `/account/*`, `/admin/business/*` | Đã nối MVC; cần nghiệm thu trình duyệt với dữ liệu thật |
| Dự thảo đơn từ chat, báo giá thương lượng, chuyển nhân viên | Chat SSE thuần JS và `/account/chat-orders`, `/account/quotes`; form chuyển nhân viên trong chat | Đã nối liên kết xác nhận và gửi ticket; chất lượng AI/provider thật chưa xác minh |
| Khôi phục/đổi mật khẩu, audit, Cloudinary, media migration, starter catalog | `/password/*`, `/account/password`, `/admin/business/*` | Cloudinary/starter chỉ hoạt động khi cấu hình và bật chủ động; chưa tải ảnh thật |

Các lớp Java vẫn theo package lớp `vn.motoshop.entity`, `repository`, `document`, `mongo`, `service`, `dto`, `security`, `config`, `controller`, `controller.admin`, `api`, `api.admin`. Form MVC dùng JavaBean; mã mới nhập không dùng `var`. Quyền cũ `CUSTOMER`, `SELLER`, `ADMIN` được giữ; không đổi `seller1` thành ADMIN. Những endpoint REST còn dùng được đều được quét trong `ApiAccessPolicyTest`, còn giao diện MVC dùng session + CSRF. Không thêm lại CRUD REST vốn đã bỏ khi chuyển sang Thymeleaf.

## SQL và dữ liệu

- Giữ nguyên nội dung 8 migration lịch sử của bản nhận. Bản tham chiếu V9–V16 được đánh số V10–V17 tại đây; V18 bật RLS và thu hồi quyền Data API cho 40 bảng mới. V9 của bản nhận vẫn là kho theo màu.
- V10 tạo `product_variant` từ **mỗi** dòng `product_color_stock`, kể cả dòng màu đã ngừng bán; đơn cũ được nối với biến thể theo màu. Không lấy tồn tổng rồi cộng thêm lần nữa. Dòng màu lịch sử không còn trong kho được tạo biến thể ngừng bán với tồn bằng 0. Bảng V9 được giữ để đối chiếu, không xoá.
- Sau V10, giá/kho giao dịch theo `product_variant`; `product.stock_quantity` là tổng bán được. Mongo tiếp tục lưu mô tả/thông số/ảnh. `data/starter` chỉ là dữ liệu mẫu để cài trên database **trống**, mặc định tắt (`STARTER_SEED=false`).
- V9–V18 đã được áp thành công trong namespace PostgreSQL thử nghiệm `motoshop_test_*`, không phải database ứng dụng. `LegacyMigrationUpgradeTest` chạy từ V8 với sản phẩm/đơn giả lập, áp V9, phân bổ tồn màu rõ ràng rồi nâng lên V18; xác nhận tồn không bị cộng trùng và đơn cũ nối đúng biến thể. Đây là kiểm thử dữ liệu đại diện, không phải bản sao dữ liệu ứng dụng.
- **Chưa áp/kiểm thử V9–V18 trên cloud hay database ứng dụng.** Trước khi chạy bản thật cần sao lưu, kiểm tra `flyway_schema_history`, kiểm kê từng tồn màu và đơn chưa hoàn tất. V9 chép tồn cũ vào mã màu rỗng, không tự chia cho màu trong Mongo; xe/phụ kiện cũ có màu phải được phân bổ đúng thực tế trước khi bán theo màu.

## Kiểm thử và giới hạn

`tools/test-backend.ps1` chạy Maven `clean test`; test tích hợp chỉ chạy khi có đủ `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD`, `TEST_MONGODB_URI`. Chỉ namespace được tạo và ghi manifest bởi lượt test mới được dọn. Các bài nghiệp vụ dùng PostgreSQL/Mongo test riêng, không dùng `public` hay database ứng dụng. Bài preflight cũ dùng `upgrade_test_*` đã bỏ; các trường hợp lỗi preflight chưa được port sang test helper mới.

Lượt full suite ngày 01/12/2026: **306 phát hiện, 305 chạy, 1 bỏ qua, 0 lỗi, 0 thất bại**; log `.cache/test-runs/20261201-025051-backend.log`. Test nâng cấp V8→V18 riêng: **1 chạy, 0 lỗi**, cùng dữ liệu màu và đơn lịch sử giả lập; log `.cache/test-runs/20261201-024658-backend.log`. Cleanup cuối lượt in `Remaining test namespaces: []`. Chưa nghiệm thu các luồng bằng trình duyệt/ảnh chụp màn hình, chưa gọi Gemini hoặc Cloudinary thật và chưa thử chuyển đổi trên bản sao database ứng dụng. Đây là các giới hạn còn lại, không phải tính năng đã xác minh end-to-end.
