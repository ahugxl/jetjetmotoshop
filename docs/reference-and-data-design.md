# Học từ eshop và phân bổ dữ liệu MotoShop

Trạng thái: thiết kế và kết quả đọc mã, chưa triển khai nghiệp vụ hoặc seed.

## Nguồn đã đọc

Không có `reference/eshop` tại kho MotoShop lúc kiểm tra. Nguồn mẫu thực tế là `D:/WWW/chuanbidoan/eshop`:

- `pom.xml`, `src/main/resources/application.properties`.
- `entity/`: Category, Order, OrderDetail, OrderStatus, PaymentMethod, Product, Role, User.
- `service/OrderService.java`, `service/ProductService.java`.
- `security/`: CustomUserDetailsService, JwtAuthenticationFilter, JwtService, SecurityConfig.
- `api/`: ApiExceptionHandler, AuthApiController, ProductApiController.
- `cart/Cart.java`, `database/eShop.sql`.

Các đường dẫn Java trên tính từ `src/main/java/com/example/eshop/`. Chỉ đọc SQL mẫu, không thực thi script có `DROP DATABASE`.

## Kế thừa và điều chỉnh

| Quan sát từ mã mẫu | Quyết định cho MotoShop |
| --- | --- |
| Controller gọi service, service dùng repository; API sản phẩm và đăng nhập dùng record | Giữ luồng và DTO record, không trả entity ra JSON; ánh xạ DTO trong ranh giới transaction khi cần dữ liệu LAZY |
| `placeOrder` có transaction, kiểm tra giỏ, đọc sản phẩm DB, lưu giá vào dòng đơn | Giữ tính nguyên tử SQL; thêm `product_name_snapshot`; không nhận giá từ client |
| Tồn kho được đọc rồi gán lại bằng dirty checking; Product chưa có version | Nâng cấp bằng UPDATE có điều kiện `stock_quantity >= quantity`, kiểm tra số dòng cập nhật; toàn bộ đơn rollback nếu bất kỳ sản phẩm nào thiếu hàng. Mọi đường sửa kho phải tuân thủ cùng cơ chế |
| `ProductService` tìm kiếm có phân trang, kiểm tra danh mục, xóa vật lý | Giữ tìm kiếm và validation; giới hạn page size; thay xóa vật lý bằng ARCHIVED |
| Filter JWT không có `@Component`, được tạo khi dựng security chain; nạp lại user và kiểm tra enabled | Giữ cách đăng ký một lần và hiệu lực khóa tài khoản/đổi quyền ở request kế tiếp; API dùng Bearer |
| Anonymous được gán ROLE_GUEST; service có `@PreAuthorize` ở một số thao tác | Giữ GUEST và kiểm tra quyền tầng service; bổ sung kiểm tra sở hữu tài nguyên, không chỉ vai trò |
| Mẫu có API chain và Thymeleaf chain | Thay bằng API chain cho `/api/**` và chain riêng cho `/actuator/**`; xác định rõ chính sách Swagger và các URL ngoài hai matcher khi triển khai |
| ApiExceptionHandler trả JSON cho lỗi nghiệp vụ/validation; security entry point chỉ trả HTTP status | Chuẩn hóa ApiError chung cả controller advice, authentication entry point và access denied handler; 401 cho chưa xác thực, 403 cho thiếu quyền |
| Giỏ `@SessionScope` lưu cả tên, ảnh, giá | Chuyển MongoDB; mỗi dòng chỉ lưu productId, quantity; đọc giá SQL khi hiển thị và đặt hàng |
| `markPaid` chỉ đổi NEW thành PAID; hủy đơn hoàn kho; mẫu có xóa đơn | Thanh toán mô phỏng phải kiểm tra quyền sở hữu, trạng thái và tránh xử lý lặp; chốt chuyển trạng thái/hoàn kho ở giai đoạn order; không sao chép xóa đơn giao dịch |
| Boot 3.2.12, Java 17, MariaDB, Thymeleaf và jjwt-jackson | Không sao chép dependency/API sang stack mới; xác minh Boot 4.0.x, AI 2.0.x và lựa chọn JWT trước khi sửa POM |
| Open-in-view bật, secret ghi trong properties, security DEBUG | Dùng open-in-view=false, secret/API key từ môi trường, log mặc định INFO; không chép secret mẫu |

## Phân bổ dữ liệu

SQL dành cho dữ liệu cần ACID, khóa ngoại, UNIQUE, JOIN và báo cáo tài chính. MongoDB dành cho document linh hoạt, ghi nhiều, ít JOIN và TTL. Embedding nằm trong pgvector ở PostgreSQL.

| PostgreSQL | Nội dung và lý do |
| --- | --- |
| `users`, `refresh_token` | Định danh, mật khẩu băm, role, enabled; username/email UNIQUE và tính nhất quán token |
| `brand`, `category` | Danh mục ổn định, khóa ngoại sản phẩm |
| `product` | id, sku, name, slug, product_type (MOTORBIKE/ACCESSORY), brand_id, category_id, price, stock_quantity, status, thumbnail_url, version, created_at, updated_at; nguồn sự thật duy nhất của giá/tồn kho |
| `orders`, `order_item` | Giao dịch SQL, khóa ngoại; dòng đơn có unit_price và product_name_snapshot tại thời điểm mua |
| `consultation_request` | Đăng ký lái thử/xin báo giá, gắn user và sản phẩm, có quy trình trạng thái |
| `payment`, `stock_movement` (tùy chọn) | Sổ giao dịch/nhập xuất truy vết được; không tự mở rộng phạm vi triển khai |
| `vector_store` | Spring AI quản lý dữ liệu vector; mục tiêu dùng HNSW, COSINE_DISTANCE và metadata filter sau khi xác minh API 2.0 |

| MongoDB | Nội dung và lý do |
| --- | --- |
| `product_details` | productId, thông số theo loại, mô tả dài, tính năng, gallery, màu sắc, compatibleModels, tags, SEO, avgRating tính sẵn |
| `reviews` | productId, nội dung, điểm, ảnh, thời gian; đọc theo sản phẩm, tăng liên tục |
| `user_events` | Sự kiện append-only theo userId/anonymousId, productId khi phù hợp, type, ts và payload theo loại; TTL 180 ngày |
| `user_profiles` | Điểm sở thích theo danh mục/hãng/khoảng giá; dữ liệu tổng hợp để gợi ý |
| `carts` | Định danh chủ giỏ, updatedAt và các dòng productId + quantity; không lưu giá; TTL 30 ngày |
| `chat_conversations` hoặc `chat_messages` | Hội thoại/chat memory có TTL; thời hạn cụ thể chốt ở giai đoạn AI |
| `ai_audit_log` | Prompt, tool, latency, token phục vụ quan sát; xử lý dữ liệu nhạy cảm và thời hạn lưu khi triển khai |
| `articles` | Giới thiệu, tin tức, chính sách, bảo hành, trả góp, FAQ, banner; nguồn ingestion RAG |

Thông số ví dụ: xe có engineCc, fuelTank, weightKg, transmission, abs; mũ có size, material, certification; nhớt có viscosity, volume. Không ép các loại này vào hàng chục cột SQL NULL.

## Nhất quán giữa hai DB

1. Khóa nối là `productId` kiểu Long lấy từ `product.id`. MongoDB không lưu giá/tồn kho; profile có thể lưu khoảng giá sở thích, không phải giá bán sản phẩm.
2. `ProductFacade` ghép lõi SQL và chi tiết Mongo thành DTO; không tạo thêm abstraction chưa cần.
3. Tạo sản phẩm: commit SQL ở DRAFT → upsert Mongo → transaction SQL chuyển ACTIVE. Lỗi giữa chừng giữ DRAFT; admin có thao tác đồng bộ lại. Không dùng Mongo transaction hoặc transaction xuyên hai DB.
4. Xóa mềm bằng ARCHIVED, giữ tham chiếu đơn hàng và gỡ vector liên quan. Lọc SQL khi trả kết quả để vector cũ không làm xuất hiện hàng đã ẩn.
5. Thay đổi tên, mô tả, thông số hoặc giá phát `ProductChangedEvent`; cập nhật vector bằng `@TransactionalEventListener(phase = AFTER_COMMIT)`. Với thay đổi chỉ nằm ở Mongo, cần đi qua luồng điều phối có transaction SQL để sự kiện có commit tương ứng; không giả định annotation tự bắt được commit Mongo.
6. AFTER_COMMIT không bảo đảm giao sự kiện bền vững nếu tiến trình dừng hoặc dịch vụ embedding lỗi. Có log lỗi và endpoint admin đồng bộ/reindex toàn bộ để phục hồi; chưa hứa tự phục hồi bằng outbox hoặc queue.
7. Đặt hàng chỉ dựa SQL; dọn các dòng tương ứng trong giỏ Mongo sau commit. Lỗi dọn giỏ chỉ ghi log, không biến đơn đã commit thành thất bại; tránh xóa cả giỏ hoặc ghi đè thay đổi giỏ mới.

### Index Mongo bắt buộc

| Collection | Index |
| --- | --- |
| `product_details` | `{ productId: 1 }`, unique |
| `reviews` | `{ productId: 1, createdAt: -1 }` |
| `user_events` | `{ userId: 1, ts: 1 }`; `{ anonymousId: 1, ts: 1 }`; `{ eventType: 1, ts: 1 }` (tên trường theo mục tracking mới) |
| `user_events` | `{ ts: 1 }`, TTL 180 ngày (15552000 giây) |
| `carts` | `{ updatedAt: 1 }`, TTL 30 ngày (2592000 giây) |
| `user_profiles` | `{ userId: 1 }`, unique và sparse; hồ sơ anonymous bỏ trường userId thay vì ghi null |

TTL dùng trường ngày BSON và index một trường riêng, không gộp vào compound index. Không dựa vào việc xóa TTL tức thời để kiểm tra hiệu lực dữ liệu.

## Nghiệp vụ xe máy

- `orders.order_type`: RETAIL cho phụ kiện (COD/chuyển khoản), DEPOSIT cho đặt cọc xe; có deposit_amount và nhận xe tại cửa hàng. Quy tắc giỏ trộn xe/phụ kiện và mức cọc chưa được chốt.
- Có form đăng ký lái thử/xin báo giá qua consultation_request.
- Trang xe hiển thị phụ kiện tương thích từ compatibleModels; chọn mặc định tham chiếu ID sản phẩm xe SQL, tránh nối bằng tên có thể đổi. Seed phải có liên kết thực tế giữa các ID demo.
- Chuyển khoản chỉ là mô phỏng: thao tác “đã chuyển khoản” đổi trạng thái PAID theo quyền và quy tắc trạng thái. Không tích hợp cổng thanh toán thật; DEPOSIT phải hiển thị rõ số tiền cọc, không diễn giải PAID thành thanh toán đủ giá xe.

## Kế hoạch seed dev

| Dữ liệu | Tiêu chí |
| --- | --- |
| Hãng | Ít nhất 8: Honda, Yamaha, Suzuki, SYM, Piaggio, VinFast, Kawasaki, Kymco |
| Xe | Ít nhất 20 mẫu, đủ xe số, tay ga, côn tay, xe điện |
| Phụ kiện | Ít nhất 50, phủ mũ, găng tay, áo mưa, gương, khóa, nhớt, lốp, ắc quy, camera, giá đỡ; có compatibleModels phù hợp |
| Nội dung | 10–15 bài viết/FAQ/chính sách |
| Đánh giá | 30–50, avgRating khớp dữ liệu review |
| Giao dịch/hành vi | Một ít đơn RETAIL/DEPOSIT và sự kiện tracking giả lập, đủ tạo dashboard và gợi ý |

SQL seed bằng Flyway, location riêng chỉ được thêm ở profile dev; migration schema dùng chung không chứa dữ liệu demo. Mongo seed bằng ApplicationRunner ở dev, chỉ seed collection rỗng; không xóa hoặc ghi đè dữ liệu người dùng. ID Mongo tham chiếu ID SQL đã seed; nếu collection có sẵn nhưng thiếu dữ liệu thì báo trạng thái, không tự xóa để seed lại. Mốc thời gian demo cần đủ gần để không bị TTL xóa ngay khi khởi động.

Tất cả giá, thông số, nội dung, đánh giá, giao dịch và hành vi là minh họa hư cấu, không phải công bố chính thức của hãng. Ảnh giữ chỗ hoặc tự sinh, không tải ảnh bản quyền. Khi triển khai sẽ kiểm tra số lượng, liên kết productId, không có giá/tồn kho trong Mongo, số lượng seed không tăng khi chạy lại và demo không chạy ngoài dev.
