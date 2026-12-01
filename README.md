# MotoShop - Spring MVC + Thymeleaf

Giao diện dùng Spring MVC/Thymeleaf theo bài mẫu giảng viên. Spring Boot 4.0.10, Java 21, Maven. Cấu hình local mặc định kết nối PostgreSQL/pgvector và MongoDB trong Docker; không cần Supabase, Atlas, Node, npm hay Vite để chạy ứng dụng.

## Chạy local

Chat Gemini trên profile `local`: đặt `CHAT_PROVIDER=google-genai`,
`GEMINI_API_KEY` và `GEMINI_CHAT_MODEL` trong `.env`, rồi khởi động lại backend.
Chat hoạt động độc lập với `VECTOR_ENABLED`; không cần bật embedding/vector để chat
gọi công cụ đọc giá, tồn kho và trả thẻ sản phẩm. Khi AI gián đoạn, câu hỏi chung
về xe/phụ kiện giá rẻ vẫn có thể lấy hàng còn bán theo giá tăng dần từ database.

**Cập nhật nghiệp vụ ngày 01/12/2026:** bản tham chiếu hiện tại là `aaf59a3`.
Database Docker ứng dụng đã được duyệt và nâng lên V21; cleanup Mongo đã hoàn tất.
Profile `local` dùng `spring.flyway.target=21`. Chạy IntelliJ với Active profiles
`local` hoặc `local,starter`; tránh `dev` trên database starter vì V3 là dữ liệu demo cũ.
Xem `docs/business-sync-20261201.md` để biết kết quả. Các migration cũ V1–V18 được giữ nguyên.

1. Cài JDK 21 và Docker Desktop. File `.env` ở gốc dự án đã chứa cấu hình local; khi tự tạo file, sao `.env.example` thành `.env`, đặt một mật khẩu local cho `POSTGRES_PASSWORD` và dùng cùng mật khẩu cho `DB_PASSWORD`.
2. Tạo/start database:

```powershell
docker compose up -d postgres mongo
docker compose ps
```

PostgreSQL nghe tại `127.0.0.1:5433`, MongoDB tại `127.0.0.1:27018`; các container có healthcheck. Compose tạo volumes mới riêng tên `motoshop-thymeleaf-starter-*`; không nạp dữ liệu Supabase/Atlas hoặc volume của thư mục tham chiếu.

3. Mở dự án `backend` trong IntelliJ, dùng JDK 21, Main class `vn.motoshop.MotoShopApplication`, working directory là thư mục `backend`; đặt Active profiles là `local,starter` (hoặc để trống để đọc `SPRING_PROFILES_ACTIVE` từ `.env` ở thư mục cha). Hoặc chạy từ terminal:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Mở http://localhost:8080. Flyway tạo schema mới trên PostgreSQL Docker; Mongo init tạo user ứng dụng `motoshop`. Database mới bắt đầu rỗng, không tự nhập dữ liệu cloud. Lệnh `docker compose down` chỉ dừng container và giữ volumes; không dùng `docker compose down -v` nếu muốn giữ dữ liệu local.

Cấu hình Docker starter dùng `local,starter` và `STARTER_SEED=true`: nhập `data/starter/catalog.json`, không chạy `db/dev/V3__seed_dev.sql` hay `DevDataSeeder`. Hai mật khẩu tài khoản `seller` (ADMIN) và `customer` nằm trong `.env`, ở `STARTER_ADMIN_PASSWORD` và `STARTER_CUSTOMER_PASSWORD`. Không kết hợp profile `dev` khi nạp starter; initializer chỉ chấp nhận database trống và dùng marker để tránh nhập lại. Kết quả nhập được ghi vào `.runtime/starter-ready.json`. V9–V18 đã chạy trên PostgreSQL test riêng: từ schema sạch và một fixture nâng cấp dữ liệu giả V8→V18; **đã nạp starter trên Docker local ở V18; chưa áp lên cloud**. Không khởi động bản mới với auto-Flyway trỏ vào database ứng dụng trước khi sao lưu, kiểm tra lịch sử Flyway và chuẩn bị bảng phân bổ tồn màu. Tài khoản demo chỉ được tạo khi `SEED_DEMO_USERS=true` và có `DEMO_USERS_PASSWORD` hợp lệ, không có mật khẩu mặc định. Profile `prod` bật cookie Secure, cần HTTPS. Dữ liệu thật không tự reset.

## Cách viết theo tài liệu giảng viên

- MVC `@Controller`, `@GetMapping`/`@PostMapping`, `Model`, `@ModelAttribute`, `@Valid`, `BindingResult`, `RedirectAttributes`.
- Form HTML POST, `th:action`, `th:field`, `th:each`, fragment `th:replace`; nội dung người dùng dùng `th:text` để escape.
- Web dùng Spring Security `formLogin`, session HttpOnly, CSRF mặc định. REST ở `api/` phục vụ tracking, chat, importer và các nghiệp vụ tích hợp; API dùng session phải có CSRF cho thao tác ghi. CRUD công khai trùng với form MVC không được khôi phục.
- `controller/` và `controller/admin/` trả template; toàn bộ tracking/gợi ý/AI cũng vào service/config/security/dto/entity/mongo theo cấu trúc lớp eshop. Không thay đổi schema hay nghiệp vụ để đổi giao diện.
- Giỏ guest dùng session như bài mẫu; sau đăng nhập CUSTOMER chuyển tới `/cart` (SELLER/ADMIN tới `/admin`) và gộp qua service hiện có. Token không lưu trong JavaScript.

Đối chiếu trang mẫu và giới hạn kiểm chứng tại [chuyển đổi Thymeleaf](docs/thymeleaf-migration.md). Các biên bản `phase-7/8/9` là bằng chứng của phiên React trước chuyển đổi, không phải kết quả nghiệm thu Thymeleaf.

## Chức năng

Trang chủ, danh mục xe/phụ kiện, lọc/sắp xếp/phân trang, tương thích xe, tìm kiếm từ khóa/ngữ nghĩa, chi tiết và màu/ảnh theo `?mau=code`, tin tức/chính sách, liên hệ, đăng ký/đăng nhập, giỏ hàng, thanh toán, đơn hàng/hủy, hồ sơ, đánh giá và yêu cầu tư vấn.

Khu `/admin`: bán hàng, sản phẩm (SQL lõi + Mongo thông số động), đơn, tư vấn, bài viết. Trang `/admin/business` bổ sung SKU/biến thể, xe theo số khung/số máy, kho, nhập hàng, bán tại quầy, phiếu thu/hoàn, khuyến mãi, báo giá, lịch hẹn, xưởng dịch vụ, đổi trả, bảo hành và nhật ký. `/account` có địa chỉ, yêu thích, lịch hẹn, hỗ trợ, bảo dưỡng, báo giá và xác nhận dự thảo từ chat. ADMIN có thêm người dùng, analytics, reindex, ảnh, tài khoản và audit. Server kiểm tra quyền, không chỉ ẩn menu. JavaScript thuần hỗ trợ chat SSE, thẻ sản phẩm/lịch sử/429, consent, tracking batch/dwell/impression và gợi ý.

Ảnh minh họa tự tạo ở `backend/src/main/resources/static/art/colors/`; Cloudinary chỉ hoạt động khi được cấu hình. Giỏ chọn `productId + colorCode + variantId`; SQL giữ kho/giá theo biến thể và tổng khả dụng ở sản phẩm; đơn giữ snapshot tên, màu, kích cỡ và giá. Mongo giữ thông số/ảnh, màu chuỗi cũ vẫn đọc được. V8 đã kiểm chứng riêng tại [SQL V8 cloud](docs/v8-cloud-validation.md); không áp lại migration đã có. Xem [đối chiếu bản nghiệp vụ](docs/business-port.md).

## Kiểm thử

```powershell
# Từ gốc kho, không sử dụng database ứng dụng để chạy test
.\tools\test-backend.ps1 -UnitOnly
# Tương đương mvn clean test, integration opt-in được bỏ qua với lý do rõ ràng.
```

Các test MockMvc render template thật, service giả; kiểm tra session, CSRF, ma trận role, màu, form validation và giỏ guest. [Biên bản đối chiếu nghiệp vụ hiện tại](docs/business-port.md) ghi số test và phạm vi cloud thực tế. Không dùng kết quả npm của React làm bằng chứng cho phiên bản Thymeleaf.

## Test backend trên database test riêng

Test tích hợp không đọc `DB_URL`/`MONGODB_URI` của ứng dụng; chỉ chạy khi đủ bốn biến `TEST_*` trong `.env.test`. Không trỏ `TEST_*` vào database ứng dụng. Bản Docker test hiện dùng PostgreSQL `127.0.0.1:55433` và MongoDB `127.0.0.1:27028`, khác với cổng chạy ứng dụng `5433` và `27018`. Xem [chốt chặn database test](docs/cloud-test-ddl-plan.md); cấu hình cloud test riêng chỉ dùng nếu chủ động thay `TEST_*`.

Sao chép `.env.test.example` thành `.env.test` ở gốc và điền **bốn biến** (file ignored; không gửi secret vào chat):

```properties
TEST_DB_URL=jdbc:postgresql://127.0.0.1:55433/motoshop_test_migration
TEST_DB_USERNAME=YOUR_LOCAL_TEST_USER
TEST_DB_PASSWORD=YOUR_LOCAL_TEST_PASSWORD
TEST_MONGODB_URI=mongodb://root:URL_ENCODED_PASSWORD@127.0.0.1:27028/motoshop_test_seed?authSource=admin
```

`TEST_DB_URL` không nhận `currentSchema`, `options`, `user/password` trong URL hoặc driver hook tùy ý. Helper tự sinh schema/role/database `motoshop_test_<nhóm>_<12 hex>`, kiểm không trùng tên ứng dụng (kể cả tên ứng dụng cũng có tiền tố test). URI Mongo test phải có database test rõ ràng. JDBC cần quyền tạo role NOLOGIN và schema; nếu thiếu quyền thì test lỗi an toàn, không tự chuyển sang role ứng dụng. Mỗi kết nối test/Flyway SET ROLE sang role test; preflight từ chối nếu role có thể ghi public. `public`/`extensions` chỉ được dùng để phân giải kiểu/hàm pgvector đã có, không lưu bảng test. Không di chuyển/drop extension của ứng dụng.

Từ gốc dự án, với JAVA_HOME là JDK21:

```powershell
# Unit + toàn bộ test tích hợp opt-in; tự đọc đúng bốn TEST_* từ .env.test
.	ools	est-backend.ps1
# Không kết nối cloud: xóa TEST_* trong tiến trình, in rõ lý do skip tích hợp
.	ools	est-backend.ps1 -UnitOnly
```

Không dùng runner: đặt bốn TEST_* trực tiếp trong môi trường rồi chạy `backend/mvnw.cmd test`. Thiếu TEST_DB_URL **hoặc** một biến còn lại, các lớp cloud được skip với lý do ở console/Surefire XML; cấu hình có đủ nhưng sai thì FAIL, không lặng lẽ skip. Không tự đọc `.env` làm thông tin đăng nhập test. Model/embedding trong bộ backend là fixture, không gọi model trả phí. `ManifestCleanupTest` chỉ chạy khi có tham số cleanup; skip ca này trong lượt thường là có chủ đích.

**Dọn tài nguyên:** manifest riêng từng run ở `.cache/test-namespaces/<UUID>.json`, không chứa URI/secret; lưu fingerprint target, namespace, cờ tạo và trạng thái. afterAll và shutdown hook dọn chính xác namespace đã tạo, kiểm tiền tố + manifest + marker server trước DROP. Hook không thể chạy khi mất điện/kill cưỡng bức. Danh sách còn sót luôn được in; không tự nhận/xóa tài nguyên cũ chỉ vì cùng tiền tố. Nếu cần khôi phục, kiểm manifest rồi chạy đúng một file (đường dẫn ví dụ phải thay bằng UUID có thật):

```powershell
.	ools	est-backend.ps1 -CleanupManifest .cache/test-namespaces/UUID.json
```

Cleanup từ chối target fingerprint khác, tên public/tên ứng dụng, namespace ngoài manifest hoặc marker không khớp; giữ lại để người vận hành đối chiếu. Không dùng `DROP SCHEMA public`, `TRUNCATE` bảng ứng dụng, lệnh xóa wildcard hoặc `DROP OWNED`. Không xóa manifest trước khi trạng thái cleaned. Log + tổng số ca thực thi/bỏ qua/lỗi ở `.cache/test-runs/`; credential không được in ra.

**Hạn mức miễn phí, kiểm tra 23/11/2026:** Supabase Free có 500 MB database mỗi project theo [pricing chính thức](https://supabase.com/pricing). Atlas Free có 0.5 GB (BSON chưa nén + index), tối đa100 database/500 collection, tên database38byte theo [giới hạn Atlas](https://www.mongodb.com/docs/atlas/reference/free-shared-limitations/). Schema/vector/HNSW và index test cũng chiếm dung lượng; chạy tuần tự, dọn sau mỗi lớp, xem Usage trước/sau. Tách namespace không tách quota/IO khỏi ứng dụng khi dùng chung project/cluster. Không dùng load test trên gói chia sẻ này; kiểm lại quota theo tài khoản vì nhà cung cấp có thể thay đổi.

**E2E PHASE9:** đề xuất backend/DB test riêng; hoặc manifest chỉ các ID/slug/SKU mới của cùng run, xác minh rồi ARCHIVE qua API trong afterAll, sau khi bài reindex đã kết thúc. Chưa tự triển khai cleanup E2E hoặc thay trạng thái sản phẩm hiện có. ID72–77 do người dùng tự lưu trữ qua giao diện.

**Flyway dev, kiểm tra chỉ đọc trong phiên:** V1–V7 đều success, bao gồm `V6__backend_only_data.sql`. Giữ tên/nội dung V6, không đổi migration đã áp thành V8 và không tự áp V8 trùng nội dung. Log: `.cache/phase10-flyway-dev-readonly.log`.


## Giới hạn và giả lập

- COD/chuyển khoản/đặt cọc mô phỏng; không tích hợp ngân hàng/cổng thanh toán.
- Cloudinary upload/migration ảnh đã có nhưng là tùy chọn, chưa kiểm chứng bằng tài khoản Cloudinary thật ở lượt này. Ảnh demo/local vẫn dùng được khi để trống khóa.
- Session và giỏ guest lưu trong bộ nhớ một instance, chưa có Spring Session/Redis; khởi động lại mất giỏ guest/phiên web.
- Giao dịch SQL/Mongo không nguyên tử xuyên hai DB; giữ cơ chế bù/kiểm soát revision đang có.
- AI thật cần provider/key/model/vector đúng và còn quota. Kiểm thử SSE giả không chứng minh chất lượng mô hình thật.
- Mật khẩu/đăng ký/đặt hàng/ghi dữ liệu quản trị vẫn được kiểm tra bởi service hiện có. Không tự xóa sản phẩm PHASE9 hoặc dữ liệu cloud.

Xem thêm [kiến trúc](docs/architecture.md), [phân bổ dữ liệu](docs/data-allocation.md), [tracking](docs/tracking.md), [bảo mật](docs/security-design.md), [đánh giá chatbot](docs/chatbot-eval.md).

## Kiểm tra giao diện tự động (tùy chọn)

Ứng dụng không cần Node. Riêng công cụ kiểm tra headless cần Node và Chrome:

```powershell
cd tools/web
npm ci
$env:E2E_BASE_URL='http://localhost:8080'
npm run check
npm run test:e2e
# Chỉ dùng các tài khoản demo hiện có admin1/seller1/customer1:
$env:E2E_PASSWORD='MAT_KHAU_DEMO_CUA_BAN'
npm run test:roles
Remove-Item Env:E2E_PASSWORD
```

Script không tạo tài khoản, sản phẩm hay đơn hàng: kiểm tra giỏ guest trong session và đọc trang theo role. Chat/tracking được intercept, không gửi sự kiện cloud hay gọi AI thật. Không chạy bộ này bằng tài khoản sản xuất. Đã xóa mã React, backup React local và scaffold Docker không dùng. Danh sách MVC/API còn hoạt động nằm ở [bề mặt ứng dụng](docs/api-surface.md).

Kết quả dọn REST/React/Docker và kiểm thử mới nhất: [cleanup-validation.md](docs/cleanup-validation.md).

Cấu trúc package thống nhất theo lớp: [biên bản gom package](docs/layer-package-refactor.md). Không còn package tracking/service, recommendation hoặc ai/chat riêng.

## Cách viết Java theo mẫu giảng viên

Code production và test dùng kiểu biến tường minh, không dùng `var`. Các form Thymeleaf là JavaBean có getter/setter, constructor không tham số và Bean Validation: RegisterForm, ProfileForm, CheckoutForm, CartItemForm, ReviewForm, ConsultationForm, ArticleForm, ProductForm. Controller đổi form sang DTO nghiệp vụ bằng `toRequest()`; các DTO dùng nội bộ/REST vẫn giữ hợp đồng hiện có.

Các bước lọc/map/gom nhóm/tính tổng trên danh sách dùng vòng lặp for/while và tên biến theo nghiệp vụ. Giữ lambda DSL Spring Security, callback transaction và API stream thật của chat/Mongo khi cần. Không hạ phiên bản hoặc đổi dữ liệu cloud để đổi cách viết. Ví dụ và kết quả kiểm chứng: [java-style.md](docs/java-style.md).

## Cấu hình đơn giản: properties và Gemini

Cấu hình nằm trong `backend/src/main/resources/application.properties` và ba file profile `application-dev.properties`, `application-prod.properties`, `application-gemini.properties`. Không còn file cấu hình YAML hoặc provider AI dự phòng. Giá trị bí mật vẫn lấy từ `.env` hoặc biến môi trường; không ghi vào file properties trong Git.

- `dev`: chạy cửa hàng với AI tắt mặc định.
- `dev,gemini`: chạy dev và bật Gemini chat/embedding; cần GEMINI_API_KEY và số chiều khớp bảng vector hiện có (cấu hình Gemini mặc định 768).
- `prod,gemini`: production dùng Gemini, không seed demo.

Ví dụ bật Gemini từ thư mục backend:

```powershell
$env:SPRING_PROFILES_ACTIVE='dev,gemini'
.\mvnw.cmd spring-boot:run
```

Các selector cũ CHAT_PROVIDER/EMBEDDING_PROVIDER không còn dùng. Nếu trước đây đặt profile provider đã bỏ trong cấu hình môi trường riêng, thay bằng gemini. Không đổi số chiều của database đang có chỉ bằng đổi cấu hình. Flyway/migration vẫn giữ nguyên. Xem [configuration.md](docs/configuration.md).

### Rút gọn Form nhập liệu

Hồ sơ, thanh toán, đánh giá, tư vấn và bài viết dùng trực tiếp JavaBean trong `dto/` (`ProfileForm`, `CheckoutForm`, `ReviewForm`, `ConsultationForm`, `ArticleForm`) từ MVC controller xuống service. Không còn năm Request trùng dữ liệu. Các bộ chuyển đổi đăng ký, giỏ hàng và sản phẩm vẫn giữ vì phục vụ hợp đồng JSON hoặc phân tích thông số nhập liệu. Thống kê dashboard dùng `SalesDashboardService`; phương thức thống kê trạng thái đơn cũ đã bỏ.

### Tồn kho theo màu

Mỗi SKU/biến thể (màu và kích cỡ) có số lượng riêng trong SQL `product_variant`; `product.stock_quantity` là tổng đang bán. Bảng `product_color_stock` của V9 được giữ để chuyển dữ liệu và đối chiếu lịch sử, không còn là nguồn ghi kho mới. Đơn hàng trừ/hoàn đúng biến thể đã chọn. Mongo chỉ giữ tên/mã/ảnh màu. Giỏ hàng không giữ chỗ, checkout luôn kiểm lại tồn kho.

Form quản trị nhập mỗi dòng: `Đỏ|red|#cc2222|/red.svg||5` (số cuối là tồn kho). Sản phẩm không có màu vẫn nhập ô tồn kho chung. Import màu dùng thêm `stockQuantity` trong mỗi object màu; số lượng phải được nhập rõ ràng, không được âm. Dữ liệu màu chuỗi cũ vẫn đọc được, nhưng muốn bán theo màu phải phân bổ số lượng trước.

**Trạng thái migration:** V9–V18 đã được kiểm thử trong database/schema test riêng, gồm fixture dữ liệu giả nâng từ V8; V10 không cộng tồn trùng và giữ biến thể của đơn lịch sử. Chưa chạy trên cloud/database ứng dụng. Trước khi áp bản thật, sao lưu, kiểm tra Flyway và phân bổ tồn cũ theo màu/kích cỡ; migration không suy đoán cách chia số lượng gộp từ Mongo. Xem [đối chiếu](docs/business-port.md) và [phân bổ dữ liệu](docs/data-allocation.md).

Lượt backend gần nhất (01/12/2026): **306 test phát hiện, 305 chạy, 1 bỏ qua, 0 lỗi/thất bại**. Log: `.cache/test-runs/20261201-025051-backend.log`. Kiểm thử upgrade V8→V18 riêng: `.cache/test-runs/20261201-024658-backend.log`. Kết quả này không thay cho kiểm thử trên bản sao dữ liệu ứng dụng hoặc duyệt giao diện bằng trình duyệt.
