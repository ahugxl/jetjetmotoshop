> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Giai đoạn 3 — Nghiệp vụ bán hàng

## Quyết định mặc định

- Trừ kho bằng PostgreSQL `UPDATE ... WHERE status='ACTIVE' AND stock_quantity>=quantity RETURNING id,name,product_type,price`. Điều kiện được kiểm tra lại khi chờ writer khác; không đọc rồi gán tồn kho trong Java. UPDATE đồng thời tăng product.version để các chỉnh sửa catalog cũ không ghi đè tồn kho.
- Sắp xếp productId trước khi trừ/hoàn kho để các giao dịch khóa theo cùng thứ tự. UPDATE kho, tạo orders và order_item cùng transaction SQL. Giá/tên lấy từ RETURNING và lưu unit_price/product_name_snapshot, không có trường giá/tổng tiền trong CheckoutRequest.
- RETAIL chỉ phụ kiện. DEPOSIT chỉ xe, chuyển khoản mô phỏng, nhận tại cửa hàng. Giỏ trộn xe/phụ kiện bị từ chối và rollback; người dùng phải tách đơn. DEPOSIT_RATE mặc định 0.20, trong (0,1], deposit_amount tính từ tổng giá SQL, làm tròn 2 chữ số. PAID của DEPOSIT chỉ xác nhận tiền cọc, không xác nhận trả đủ giá xe.
- Mỗi lần checkout có requestId UUID do client tạo và giữ khi retry. V4 thêm checkout_key nullable cho đơn cũ và unique (user_id,checkout_key). Retry cùng khóa trả đơn cũ, không trừ kho lại. Không dùng lại khóa cho một giao dịch mới. Hai request cùng khóa chạy đồng thời có thể một request nhận 409 từ unique constraint; retry sau commit sẽ tìm lại đơn cũ.
- Không thêm stock_movement vì đây là phần tùy chọn; lịch sử đơn và snapshot đã được giữ nguyên.

## Giỏ MongoDB

Collection carts gồm owner userId, id xác định theo user, revision, updatedAt và items chỉ có productId/quantity; không có tên/giá/tồn kho cache. Một unique index userId, TTL updatedAt 30 ngày. Trước khi TTL xóa vật lý, ứng dụng đã coi giỏ quá hạn là rỗng. Mỗi giỏ tối đa 100 ID, mỗi dòng 1–99; optimistic revision + retry hữu hạn chống mất cập nhật. Không dùng Mongo transaction.

GET ghép giá/tồn kho/trạng thái hiện tại từ SQL theo batch. Sản phẩm hết hàng/ẩn được đánh available=false, checkout sẽ từ chối. Guest giữ giỏ ở trình duyệt và POST merge sau login CUSTOMER; merge cộng số lượng và kiểm tra SQL. Merge là thao tác cộng, client chỉ xóa giỏ local sau response thành công và cần đọc lại giỏ trước khi retry kết quả mạng không rõ ràng; chưa có idempotency key riêng cho merge.

AFTER_COMMIT mới dọn giỏ bằng snapshot revision. Bình thường xóa các ID đã mua; nếu giỏ đã bị sửa hoặc CAS thất bại thì giữ lại, log để tránh xóa thay đổi mới. Mongo lỗi không làm đơn SQL đã commit báo thất bại. Không tự xóa toàn bộ giỏ mới và không hứa giao sự kiện bền vững nếu tiến trình dừng; chưa có outbox/retry tự động.

## Vòng đời đơn hàng

| Loại | Chuyển trạng thái cho phép |
| --- | --- |
| RETAIL / COD | NEW → SHIPPING → DONE |
| RETAIL / BANKING | NEW → PAID → SHIPPING → DONE |
| DEPOSIT / BANKING | NEW → PAID → DONE (nhận xe tại cửa hàng) |
| Hủy bởi CUSTOMER | Chỉ đơn của mình, NEW → CANCELLED |
| Hủy bởi staff | NEW/PAID → CANCELLED |

DONE/CANCELLED kết thúc. Gửi lại cùng trạng thái trả kết quả hiện tại; hủy lặp không hoàn kho lần nữa. Dòng đơn được khóa FOR UPDATE trước khi pay/cancel/chuyển trạng thái để hai người xử lý không chạy hai lần. Đơn đã SHIPPING/DONE không được hủy theo luồng này. Hủy đơn PAID là mô phỏng cả việc xử lý thanh toán, không có cổng tiền thật hoặc tự động hoàn tiền thật.

Customer xem/list/hủy/pay chỉ có order.user_id bằng principal ID, người khác nhận 404. Seller/Admin đọc mọi đơn qua API admin; không có quyền mua bằng vai trò staff. Danh sách dùng OrderSummaryDto không có mảng items giả rỗng; detail dùng OrderDto có dòng snapshot. Không xóa đơn hoặc xóa FK sản phẩm.

## Đánh giá

reviews Mongo có productId/userId/rating/content/images/createdAt, unique (userId,productId), index (productId,createdAt desc). Chỉ CUSTOMER có order_item trong đơn DONE của chính mình được POST; một review/user/sản phẩm, duplicate 409. Content là văn bản, chưa render HTML. Chưa có sửa/xóa review ở giai đoạn này.

Mongo aggregation tính avg/count, cập nhật product_details.avgRating/reviewCount. Projection chỉ tiến lên theo count (vì reviews append-only), không để lượt tổng hợp cũ ghi đè số mới; tăng revision khi thực sự đổi thống kê để không làm catalog writer mất stats. Đọc review cũng thử sửa projection nếu lần update trước lỗi. Review insert đã thành công không bị biến thành lỗi chỉ vì projection tạm hỏng. Không có transaction xuyên reviews/product_details; projection có thể tạm trễ khi lỗi, reviews là nguồn chính.

## Tư vấn

Guest hoặc user gửi TEST_RIDE/QUOTATION. Product phải ACTIVE; TEST_RIDE chỉ MOTORBIKE. UserId lấy từ principal nếu có, không nhận từ JSON. Dữ liệu liên hệ SQL không được đưa vào tracking log. Staff list phân trang, xử lý NEW → CONTACTED → DONE hoặc NEW/CONTACTED → CANCELLED; không nhảy bước hoặc sửa trạng thái terminal.

## API

Tất cả route đã nằm trong ApiAccessPolicy và @PreAuthorize service; Swagger là danh sách DTO/validation chi tiết.

| Method | Endpoint | Quyền |
| --- | --- | --- |
| GET | /api/cart | CUSTOMER |
| POST | /api/cart/items | CUSTOMER, {productId,quantity} |
| PUT | /api/cart/items/{id} | CUSTOMER, {quantity} |
| DELETE | /api/cart/items/{id} | CUSTOMER |
| POST | /api/cart/merge | CUSTOMER, {items:[{productId,quantity}]} |
| POST | /api/orders | CUSTOMER, CheckoutRequest từ giỏ server |
| GET | /api/orders, /api/orders/{id} | CUSTOMER, chỉ của mình |
| POST | /api/orders/{id}/cancel, /api/orders/{id}/pay | CUSTOMER, chỉ của mình |
| GET | /api/admin/orders, /api/admin/orders/{id}, /api/admin/orders/stats | SELLER/ADMIN; stats là số đơn theo trạng thái, không phải doanh thu thu tiền |
| PATCH | /api/admin/orders/{id}/status | SELLER/ADMIN, {status} |
| GET | /api/products/{productId}/reviews | Công khai, phân trang |
| POST | /api/products/{productId}/reviews | CUSTOMER đã mua DONE |
| POST | /api/consultations | Công khai |
| GET | /api/admin/consultations | SELLER/ADMIN, phân trang |
| PATCH | /api/admin/consultations/{id}/status | SELLER/ADMIN, {status} |

List page bắt đầu 0, size 1–100. Giá trong body/cart guest không tham gia tính tiền. Thanh toán chuyển khoản chỉ mô phỏng. Xem [MVC hiện tại](api-surface.md) để thử.

## Tracking tạm

TrackingPublisher là interface; LoggingTrackingPublisher chỉ log loại sự kiện/productId/quantity, không lưu user_events Mongo. ADD_TO_CART/REMOVE_FROM_CART phát sau ghi giỏ thành công (PUT tăng/giảm số lượng cũng ghi sự kiện tương ứng). CHECKOUT_START phát trước đặt hàng; PURCHASE chỉ sau commit, không phát khi rollback. Giai đoạn 4 thay adapter bằng lưu Mongo và chính sách consent/danh tính; hiện không coi log là hoàn thành tracking database/analytics.

## Nguồn đối chiếu

Đã đọc lại OrderService eshop tại D:/WWW/chuanbidoan/eshop. Giữ transaction và snapshot giá, thay dirty checking tồn kho bằng conditional UPDATE. Cơ chế khóa/WHERE đối chiếu [PostgreSQL 16 isolation](https://www.postgresql.org/docs/16/transaction-iso.html), callback [Spring AFTER_COMMIT](https://docs.spring.io/spring/reference/7.0/data-access/transaction/event.html), aggregation theo [Spring Data MongoDB](https://docs.spring.io/spring-data/mongodb/reference/mongodb/aggregation-framework.html).
