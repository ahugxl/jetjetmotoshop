# Phân bổ dữ liệu SQL / MongoDB

Dự án hiện dùng PostgreSQL/pgvector và MongoDB trong Docker local, cấu hình bằng
`.env` và `compose.yaml`; không còn kết nối Supabase hoặc MongoDB Atlas trong cấu
hình chạy ứng dụng. PostgreSQL kết nối qua JDBC/JPA/Flyway, MongoDB qua Spring Data
MongoDB. Mốc tinh gọn nghiệp vụ V19–V21 và các thay đổi phân bổ dữ liệu được ghi ở
cuối tài liệu và trong [báo cáo đồng bộ](business-sync-20261201.md).

## Đã triển khai

| Nơi lưu | Bảng/collection | Nội dung và lý do |
| --- | --- | --- |
| PostgreSQL | brand, category | ID, tên/slug UNIQUE; danh mục ổn định, FK của product |
| PostgreSQL | product | sku/slug UNIQUE, tên/loại/hãng/danh mục, price NUMERIC(15,2), stock_quantity, status, thumbnail_url, version, created_at/updated_at. Giá và tồn kho duy nhất phục vụ giao dịch; @Version kiểm soát sửa lạc quan |
| PostgreSQL | users | Username/email UNIQUE, thêm unique lower để không trùng khác hoa/thường; password_hash, role, enabled và liên hệ. Cần định danh/nhất quán; đã có API auth Giai đoạn 2 |
| PostgreSQL | refresh_token | Chỉ token_hash UNIQUE, user FK, expiry/revocation; đã phát và xoay vòng refresh token ở Giai đoạn 2; SQL chỉ lưu hash |
| PostgreSQL | orders | User FK, loại RETAIL/DEPOSIT, trạng thái, phương thức COD/BANKING, thông tin giao nhận, total/deposit. CHECK tiền không âm và deposit bắt buộc dương/không vượt tổng cho DEPOSIT |
| PostgreSQL | order_item | FK đơn/sản phẩm, quantity dương, unit_price và product_name_snapshot; UNIQUE(order_id,product_id). Không xóa cascade lịch sử giao dịch |
| PostgreSQL | consultation_request | FK sản phẩm và user tùy chọn; TEST_RIDE/QUOTATION, thông tin liên hệ, trạng thái. Schema sẵn, chưa có API gửi/điều phối |
| PostgreSQL | application_baseline, flyway_schema_history | Dấu mốc Giai đoạn 0 và lịch sử migration |
| PostgreSQL | product_color_stock | Tồn kho từng mã màu, UNIQUE(product_id,color_code), CHECK số lượng >= 0, active để giữ màu đã ngừng bán. Mã rỗng dành cho sản phẩm không màu/tồn kho cũ chưa phân bổ. |
| MongoDB | product_details | productId Long UNIQUE nối product.id; description, specs Map<String,String>, features/gallery/colors/compatibleModels/tags/SEO/avgRating. Thuộc tính khác nhau theo loại, không chứa giá/tồn kho |
| MongoDB | articles | slug UNIQUE, title/type/content/status/createdAt; nội dung linh hoạt. Hiện có API đọc bài ACTIVE, chưa có CRUD bài viết |

Map specs là dữ liệu thuộc tính đã giới hạn khóa/giá trị/số phần tử, không phải query/filter Mongo. Hiện giá trị spec dạng chuỗi để hiển thị nhất quán, ví dụ engineCc="150", size="L"; chưa có lọc theo spec/dung tích. Article content là văn bản; client tương lai phải sanitize khi render rich HTML.

## Index đã triển khai

SQL V2 có PK/UNIQUE/FK/CHECK và index product(status,product_type,price,id), brand_id, category_id; refresh theo user/expiry; orders theo user+created_at và status+created_at; order_item theo product_id; consultation theo status+created_at/product/user. UNIQUE đã có index riêng; tìm keyword dùng LIKE tham số hóa có escape, chưa có full-text/trigram index.

MongoIndexes tạo bằng code lúc khởi động: product_details(productId unique), articles(slug unique), articles(status,createdAt desc). Chưa tạo index tracking/review/cart vì chưa có collection tương ứng. Không có MongoTransactionManager.

## Luồng ProductFacade

- Record DTO ghép entity SQL và document Mongo; không trả trực tiếp entity/document. List dùng EntityGraph brand/category và một truy vấn Mongo theo danh sách productId, tránh N+1.
- Public chỉ thấy ACTIVE; admin có thể xem DRAFT/ARCHIVED. Thiếu document thực sự thì detailsAvailable=false, specs rỗng, không bịa thông số. Mongo mất kết nối trả lỗi kho dữ liệu, không giả lập specs.
- Tạo/sửa: transaction SQL stage ghi DRAFT → commit → ghi Mongo ngoài transaction SQL → transaction SQL activate ngắn khóa dòng/kiểm tra version rồi chuyển ACTIVE và commit. Mongo không tham gia transaction SQL; nếu complete lỗi thì stage DRAFT vẫn tồn tại. Không gọi một transaction xuyên DB.
- Request update bắt buộc gửi version hiện tại. Mongo dùng syncVersion để chặn writer SQL cũ và @Version revision để chống ghi đè đồng thời; SQL @Version vẫn bảo vệ cập nhật ngoài luồng. Mỗi lần lưu thành công có thể tăng version nhiều hơn một vì có hai lần commit, client phải dùng version trả về.
- Khi lỗi đồng bộ trả 503 kèm ID DRAFT nếu lỗi DataAccess; admin GET lại rồi PUT /api/admin/products/{id}/sync với toàn bộ payload và version mới. Đây là retry có chủ đích, không rollback giả hai DB. Sai xe tương thích hoặc xung đột complete cũng có thể để DRAFT; admin đọc lại trước retry.
- DELETE chỉ đổi ARCHIVED, không xóa FK order_item hoặc document. ProductChangedEvent phát ở bước hoàn tất/archive trong transaction SQL, chuẩn bị cho listener AFTER_COMMIT giai đoạn AI. Hiện chưa có vector_store nên chưa có listener reindex/xóa vector; public SQL đã lọc sản phẩm archived.
- Nếu SQL commit sau khi Mongo đã ghi bị lỗi thì Mongo có thể chứa dữ liệu mới của DRAFT; không công khai qua public API. Endpoint sync xử lý lại; không có outbox hoặc đảm bảo retry bền vững tự động.

## Seed dev

V3__seed_dev.sql nằm ở db/dev, chỉ được thêm vào Flyway locations khi profile dev. V1/V2 nằm ở db/migration dùng chung. Không bật baseline-on-migrate hoặc tự xóa dữ liệu Supabase. Dùng database dev riêng; không chuyển DB đã chạy V3 dev sang prod rồi coi đó là dữ liệu production.

Seed SQL: 8 hãng, 14 danh mục, 20 xe và 50 phụ kiện. Seed Mongo ApplicationRunner chỉ chạy dev và chỉ seed collection rỗng: 70 chi tiết theo productId SQL và 12 bài viết. Collection có dữ liệu nhưng thiếu một phần không bị ghi đè; cần xử lý có chủ đích, không xóa để ép seed. Xe điện dùng motorPowerW/battery, xe xăng engineCc; mũ size/material/certification; nhớt viscosity/volume. CompatibleModels là danh sách ID xe.

Tất cả dữ liệu, giá, thông số và nội dung là minh họa hư cấu; ảnh placeholder tự tạo tại /images/product-placeholder.svg. Chưa seed tài khoản, đơn demo/review/tracking vì thuộc giai đoạn sau; các dòng đơn trong test là fixture tạm ở DB test.

## Chưa triển khai, vẫn giữ phân bổ mục 5

| Nơi lưu tương lai | Dữ liệu | Lý do |
| --- | --- | --- |
| PostgreSQL/pgvector | vector_store | Embedding và tìm ngữ nghĩa; extension vector đã có, bảng chờ chốt dimensions |
| PostgreSQL (tùy chọn) | payment, stock_movement | Tiền/sổ kho cần truy vết và nhất quán |
| MongoDB | reviews | Nội dung/ảnh tăng dần, đọc theo productId; avgRating hiện chỉ là trường nền |
| MongoDB | user_events, user_profiles | Hành vi append-only TTL 180 ngày và sở thích lồng nhau |
| MongoDB | carts | Chỉ productId/quantity; TTL 30 ngày, không chứa giá |
| MongoDB | chat_conversations/messages, ai_audit_log | Memory và quan sát AI, chính sách lưu giữ riêng |

Giai đoạn 2 đã bảo vệ admin catalog bằng SELLER/ADMIN và admin users bằng ADMIN. Bảng orders/consultation vẫn chưa có API nghiệp vụ.

Cập nhật trước Giai đoạn 2: ProductDetailsService ghi Mongo với NOT_SUPPORTED, không giữ transaction/khóa dòng SQL. Stage luôn tăng version kể cả chỉ sửa specs trên DRAFT; activate chỉ kiểm tra trạng thái/version và cập nhật SQL. Document cũ thiếu revision được nâng cấp lười bằng CAS. Seed user sau này chỉ khi dev + SEED_DEMO_USERS=true, password từ DEMO_USERS_PASSWORD, không có password/hash hard-code trong migration.

## Cập nhật Giai đoạn 3

SQL orders/order_item đã có nghiệp vụ đặt hàng, snapshot giá/tên, hủy/hoàn kho và chuyển trạng thái. V4__sales_workflows.sql thêm checkout_key và unique(user_id,checkout_key) cho retry; không sửa V1–V3 đã áp dụng. consultation_request đã có API gửi và staff xử lý. Mongo carts có unique userId/TTL updatedAt 30 ngày, items chỉ productId/quantity; reviews có unique(userId,productId) và index(productId,createdAt desc). ProductDetails bổ sung reviewCount, avgRating tính bằng aggregation. Không thêm stock_movement tùy chọn. TrackingPublisher ở Giai đoạn 3 chỉ là log adapter, chưa có user_events; xem phase-3-sales.md để biết transaction và nhất quán hậu commit.

## Cập nhật Giai đoạn 4

user_events, user_profiles đã được triển khai thực tế trên Mongo cùng TTL/index; TrackingPublisher không còn là log adapter. Bổ sung tracking_identities (proofHash/consent/owner/session, TTL 180 ngày) và tracking_states (opt-in/dirty/session, minimal opt-out sau delete). Giá event chỉ là quan sát lịch sử SQL, không là nguồn giao dịch. Các API nhận lô/consent, merge login, xóa dữ liệu cá nhân và aggregation ADMIN đã có; xem tracking.md và phase-4-validation.md. Các mô tả “tracking tương lai/log tạm” ở phần trước là lịch sử Giai đoạn 1–3, được cập nhật bởi phần này.

## Cập nhật Giai đoạn 5

Flyway V5 thêm vector_store (UUID/content/JSONB/embedding vector theo placeholder), HNSW cosine và RLS không mở Data API. Product/article embedding không chứa user/đơn. Profile và popularity Mongo chọn ứng viên, mọi giá/tồn kho/trạng thái được lấy SQL. Chưa áp migration V4/V5 hoặc index/seed Giai đoạn 3–5 lên cloud; Gemini thật kiểm chứng trên DB local riêng 768 chiều. Xem vector-search.md.

## Bổ sung Giai đoạn 6

MongoDB lưu `chat_conversations` (owner, cửa sổ memory20tin, tool linkage, TTL30ngày), `chat_guests` (hash cookie proof, TTL30ngày), `ai_audit_log` (tool/latency/outcome, TTL30ngày). Các dữ liệu này có cấu trúc lồng nhau, không tham gia transaction tiền/tồn kho. SQL vẫn là nguồn duy nhất cho giá, tồn kho và đơn trong tool. Không lưu system prompt hoặc nội dung câu hỏi vào audit/tracking. Xem [chatbot.md](chatbot.md).

## Màu sản phẩm — mức B (V8 đã xác minh cloud)

- Mongo `product_details.colors`: `[{name,code,hex,image,gallery:[]}]`; ProductColor ở dto, converter chuỗi cũ ở config. Code duy nhất trong sản phẩm, tối đa40ký tự, ổn định khi sửa tên. Mongo không có đợt migrate/quét cloud: chuỗi cũ chuyển khi đọc; lần sửa sản phẩm qua API mới ghi object. Seed chỉ tạo khi collection rỗng như trước, không ghi đè sản phẩm hiện có.
- Mongo `carts.items`: `{productId,colorCode,quantity}`, khóa dòng gồm ID+màu. Màu khác tách dòng; merge chỉ cộng cùng khóa. Dòng/client cũ không có mã chọn màu đầu tiên khi sản phẩm có màu; sản phẩm không màu giữ null. Mã rõ ràng nhưng không thuộc sản phẩm bị từ chối. Giỏ có màu đã xóa được đánh dấu không khả dụng và vẫn xóa được. Tồn kho kiểm riêng từng khóa productId + colorCode, lấy số lượng từ SQL; không cộng chéo các màu.
- SQL `order_item`: V8 thêm `color_code VARCHAR(40)` và `color_name VARCHAR(80)` nullable; snapshot tên màu tại checkout, không join tên hiện tại để hiển thị lịch sử. Bỏ unique(order_id,product_id), thêm `UNIQUE NULLS NOT DISTINCT(order_id,product_id,color_code)` (PostgreSQL>=15). NULL được coi là cùng một lựa chọn không màu, không cho trùng dòng NULL. Dữ liệu đơn cũ giữ NULL, không suy đoán màu lịch sử.
- Checkout resolve/validate lựa chọn trước trừ kho; gom số lượng theo productId + colorCode và khóa theo thứ tự ID/mã màu. Trừ từng màu bằng UPDATE có điều kiện stock_quantity >= số lượng trong cùng transaction SQL với đơn hàng. Mỗi màu là một order item snapshot. Hủy đơn hoàn đúng mã màu; không đổi quy tắc trạng thái/thanh toán/idempotency. CartStore cleanup sau commit dùng khóa ghép và revision để giữ dòng mới.
- `user_events.colorCode` bổ sung tùy chọn. PRODUCT_VIEW từ client được kiểm pattern/quyền sản phẩm và mã; ADD_TO_CART từ server mang mã đã xác minh. Không đổi eventId, consent/proof, weight, profile hay aggregate cũ. Sự kiện cũ không có field vẫn đọc bình thường.
- Thymeleaf đọc `?mau=code`, mặc định màu đầu tiên nếu thiếu/sai; form GET màu dùng button native có aria-pressed, Enter/Space/Tab và hỗ trợ di chuyển focus bằng mũi tên/Home/End. Ảnh, thumbnails và form thêm giỏ dùng cùng lựa chọn. Guest lưu trong HttpSession theo bài mẫu; customer giữ Mongo. Giỏ/checkout/đơn hiển thị snapshot tên màu.

**Sau khi được duyệt, kiểm tra cloud ngày 23/11/2026 xác nhận V8 đã áp thành công trước lượt kiểm tra.** Flyway validate V1–V8 đạt, không migrate lại. SQL thực tế trên schema test riêng xác nhận hai màu tách dòng, trùng màu/trùng NULL bị chặn, mã sai bị chặn và tên màu Unicode lưu/đọc đúng. Bảng ứng dụng giữ nguyên 15 dòng và SHA-256; schema thử đã dọn. Xem [biên bản V8](v8-cloud-validation.md). Các test Maven ở lượt triển khai vẫn là unit/mapping với integration bị skip; kiểm SQL riêng này không thay cho nghiệm thu toàn bộ API checkout với hai DB.

## Giao diện Thymeleaf (25/11/2026)

Không thay đổi schema SQL/Mongo. GuestCart nằm trong HttpSession, không phải database; chỉ khi đăng nhập mới gộp vào carts của đúng CurrentUser. Mất session khi restart nếu chưa cấu hình external session store. Không tự nhập lại giỏ localStorage của phiên React cũ. MVC ProductForm chuyển field thông số dạng mỗi dòng key=value và màu dạng tên|code|hex|ảnh|gallery sang ProductRequest hiện có; validator service kiểm tra trước ghi dữ liệu.

## Tồn kho từng màu (V9, chưa áp cloud)

- `product_color_stock` là nguồn tồn kho; `product.stock_quantity` là tổng các dòng đang hoạt động, cập nhật cùng transaction khi sửa sản phẩm, đặt/hủy đơn. Với sản phẩm không màu, dòng mã rỗng giữ tồn kho chung.
- `ProductColor.stockQuantity` trong DTO là số lượng nhập/xuất từ SQL. `ProductDetailsService` bỏ số lượng trước khi ghi metadata vào Mongo; không dùng số lượng trong Mongo để bán hàng. Các danh sách catalog/tìm kiếm/gợi ý nạp kho SQL theo lô.
- Form quản trị: `Tên|code|#hex|ảnh|gallery cách dấu phẩy|số lượng`. Khi có màu, server tự tính tổng; ô tồn kho chung chỉ dùng cho sản phẩm không màu. Không cho thiếu số lượng, số âm hoặc tổng vượt giới hạn int.
- Giỏ guest/đăng nhập/merge đều kiểm số lượng từng màu. Trang chi tiết hiển thị tồn kho màu chọn, chặn nút mua khi màu hết dù màu khác còn hàng. Checkout kiểm lại kho; thêm vào giỏ chưa giữ hàng.
- Đặt hàng khóa product rồi màu theo thứ tự ổn định, kiểm và trừ có điều kiện. Lỗi một màu rollback toàn đơn. Hủy lặp lại không hoàn hai lần. Màu bị ngừng bán vẫn có dòng `active=false`; hoàn đơn cũ vào dòng đó, không cộng sang màu đang bán hay tổng bán được.
- V9 chỉ tạo bảng và chép tồn kho cũ vào mã rỗng. Không đọc/ghi Mongo, không tự chia kho cũ ra màu. Sản phẩm cũ có màu có số lượng bán được bằng 0 cho đến khi quản trị viên lưu phân bổ đúng thực tế. Cần kiểm kê cả đơn chưa hoàn tất khi chuyển đổi.

## Bổ sung nghiệp vụ biến thể (30/11/2026; V10–V18 chưa áp cloud)

Các mục trên ghi lại thiết kế ở các giai đoạn trước. Trong mã mới, `product_variant` là nguồn giá và tồn kho theo **SKU + màu + kích cỡ**. `product.stock_quantity` là tổng đang bán. `product_color_stock` của V9 chỉ còn để chuyển dữ liệu và đối chiếu, không còn là bảng ghi kho mới. V10 tạo biến thể từ từng dòng cũ với đúng số lượng của dòng đó; không cộng tồn cũ hai lần. Đơn mới chốt `variant_id`, SKU, tên/màu/kích cỡ, giá và chi phí tại thời điểm đặt; huỷ/đổi trả hoàn vào đúng biến thể. Màu đã ngừng bán vẫn giữ biến thể lịch sử nhưng không cộng vào tổng bán được.

PostgreSQL bổ sung `vehicle_unit` (số khung, số máy), `stock_movement`, `price_history`, `address`, `promotion`, `orders`/`order_item` mở rộng, `payment`/`refund` và điều chỉnh tiền mặt, `purchase_receipt`, `supplier`, `admin_quote`, `appointment`, `service_job`, `customer_ticket`, `return_request`, `warranty_claim`, `outbox_event`, `store_notification`, `admin_audit`, `media_asset`. Các bảng này cần FK, khoá và transaction SQL; V18 bật RLS và thu hồi quyền `anon`/`authenticated` trên bảng mới. `BANKING`/đặt cọc vẫn là thanh toán giả lập, không ghi nhận là phiếu thu tiền mặt thực.

MongoDB tiếp tục giữ `product_details` (mô tả, ảnh, màu để trình bày), `carts`, review, tracking, hồ sơ gợi ý, lịch sử chat và wishlist. Cart giữ `productId + colorCode + variantId + quantity`; guest cart Thymeleaf nằm trong session. Mongo không quyết định giá hoặc tồn kho. Chat draft/báo giá xác nhận và lịch sử tiền nằm ở SQL, còn nội dung hội thoại ở Mongo; không có transaction xuyên cả hai DB.

Cloudinary là nơi chứa **tệp ảnh tùy chọn**; PostgreSQL giữ metadata `media_asset`, Mongo/product giữ URL trình bày. Ảnh SVG tự tạo vẫn là phương án mặc định. `data/starter` là dữ liệu mẫu chỉ cài khi bật `STARTER_SEED=true` trên database trống. Xem [đối chiếu chuyển nghiệp vụ](business-port.md). Ngày 01/12/2026, V9–V18 đã chạy trên database test Docker riêng: schema sạch đi đến V18 và fixture nâng cấp giả V8→V18 giữ đúng tồn màu/đơn cũ. Không áp hoặc kiểm chứng trên cloud/database ứng dụng; dữ liệu thật vẫn cần bản sao test và bảng phân bổ tồn.
- Seed mới cho sản phẩm DEMO tạo số lượng minh họa đen/đỏ, giữ nguyên tổng; chỉ khi tạo metadata demo mới và chưa có dòng màu. Không ghi đè các màu đã tồn tại. File import mẫu có số lượng minh họa riêng, không tự import hay cập nhật dữ liệu cloud.
- Giữ các dòng kho đã nghỉ để phục vụ đơn lịch sử; không xóa vật lý. Tổng bán được không bao gồm các dòng nghỉ. Mã màu là định danh ổn định, không đổi để tái sử dụng cho màu khác.
# Cập nhật phân bổ dữ liệu sau đồng bộ 01/12/2026

Mô hình mới dùng `orders.cash_received`, `cash_received_at`, `cash_received_by_id`
cho khoản thu; `stock_movement.receipt_key`, `receipt_payload`, `unit_cost` cho nhập
kho trực tiếp. PostgreSQL tiếp tục giữ biến thể, tồn kho, đơn hàng, hoàn tiền,
bảo hành, báo giá, khuyến mãi và outbox. MongoDB giữ thông số/ảnh sản phẩm, giỏ,
đánh giá, hội thoại và tracking/gợi ý.

V19–V21 lưu bản ghi của các bảng nghiệp vụ bị bỏ vào `retired_feature_data`
(SQL, có RLS) trước khi drop. Cleanup Mongo chủ động lưu các trường bị bỏ vào
`retired_feature_data`, đổi tên collection bài viết thành `retired_articles`, và
gộp fitments vào compatibleModels. Các thao tác này chưa áp lên database ứng dụng;
xem [báo cáo đồng bộ](business-sync-20261201.md). Các danh sách tính năng cũ trong
phần dưới cần được đọc cùng mốc cập nhật này.

