# MotoShop — Spring Boot + Thymeleaf

Ứng dụng bán xe máy và phụ kiện dùng Java 21, Spring Boot 4.0.10, Spring MVC/Thymeleaf, Spring Security, PostgreSQL và MongoDB. Chạy local bằng Docker; không cần React, Node.js, npm, Supabase hay MongoDB Atlas.

## Chạy nhanh trên Windows: chỉ điền key AI

1. Clone hoặc pull nhánh `main`, mở Docker Desktop.
2. Chạy `setup.bat`. Script tạo `.env` nếu chưa có, cập nhật cấu hình AI/vector cho file cũ và đợi hai database sẵn sàng. Key, mật khẩu và địa chỉ database đã có được giữ nguyên.
3. Điền key vào `GEMINI_API_KEY` trong `.env`.
4. Mở `backend/pom.xml` trong IntelliJ, chọn JDK 21, đặt working directory là `backend`, chạy `vn.motoshop.MotoShopApplication`. Cấu hình `.env` đã bật chat, embedding và vector; không cần gõ các biến AI riêng trong IntelliJ.
5. Trên database mới, backend tạo bảng và nạp catalog, đơn mua, đánh giá cùng 442 vector lưu sẵn. Không cần bấm reindex. Khởi động lại backend sau khi đổi key; tài khoản `customer` dùng để đặt hàng qua chat.

Vector dùng `gemini-embedding-001`, 768 chiều. Chat mặc định dùng `gemini-3.5-flash-lite`, suy luận MINIMAL, trả lời gọn. Dữ liệu vector đã lưu không thay thế việc đọc giá/tồn SQL khi đặt hàng. Nếu IntelliJ đã đặt riêng các biến AI trái với `.env`, bỏ các giá trị ghi đè đó.

## 1. Yêu cầu

- Git và **JDK 21**.
- Docker Desktop đang chạy với Linux containers và Docker Compose v2.
- IntelliJ IDEA nếu chạy bằng IDE. Repository đã có Maven Wrapper, không cần cài Maven riêng.
- Internet cho lần tải dependencies Maven và Docker images đầu tiên.
- Cổng mặc định: web `8080`, PostgreSQL `5433`, MongoDB `27018`.

Gemini và Cloudinary là tùy chọn. Có thể chạy cửa hàng với ảnh local và tắt AI.

## 2. Clone và cấu hình môi trường

Các lệnh dưới đây dùng PowerShell trên Windows:

```powershell
git clone https://github.com/ahugxl/jetjetmotoshop.git
cd jetjetmotoshop
Copy-Item .env.example .env
notepad .env
```

File `.env` nằm ở gốc repository, cùng cấp `compose.yaml`, bên ngoài `backend`. Giữ các cấu hình khác trong mẫu và điền những dòng sau. Các mật khẩu này là **ví dụ cho máy demo local**, có thể thay bằng giá trị riêng:

```properties
SPRING_PROFILES_ACTIVE=local,starter,gemini
POSTGRES_DB=motoshop
POSTGRES_USER=motoshop
POSTGRES_PASSWORD=MotoShopLocal2026
POSTGRES_PORT=5433
MONGO_PORT=27018
DB_URL=jdbc:postgresql://127.0.0.1:5433/motoshop
DB_USERNAME=motoshop
DB_PASSWORD=MotoShopLocal2026
MONGODB_URI=mongodb://motoshop:MotoShopLocal2026@127.0.0.1:27018/motoshop?authSource=motoshop
SERVER_PORT=8080
STARTER_SEED=true
STARTER_ADMIN_PASSWORD=AdminDemo2026
STARTER_CUSTOMER_PASSWORD=CustomerDemo2026
SEED_DEMO_USERS=false
SEED_DEMO_TRACKING=false
CHAT_PROVIDER=google-genai
VECTOR_ENABLED=false
COOKIE_SECURE=false
CORS_ORIGINS=http://localhost:8080
APP_PUBLIC_URL=http://localhost:8080
PUBLIC_MEDIA_MAP=
CLOUDINARY_CLOUD_NAME=
CLOUDINARY_API_KEY=
CLOUDINARY_API_SECRET=
```

POSTGRES_PASSWORD, DB_PASSWORD và mật khẩu trong MONGODB_URI phải khớp. Nếu mật khẩu có ký tự đặc biệt, cần URL-encode khi đưa vào URI MongoDB. Hai mật khẩu starter cần ít nhất 12 ký tự.

Tạo JWT secret Base64 bằng PowerShell:

```powershell
$jwtBytes = New-Object byte[] 48
$randomGenerator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$randomGenerator.GetBytes($jwtBytes)
[Convert]::ToBase64String($jwtBytes)
$randomGenerator.Dispose()
```

Chép kết quả vào dòng `JWT_SECRET=` trong `.env`. Để trống khóa Gemini/Cloudinary khi không sử dụng. Không commit `.env`; không cần `.env.test` để chạy ứng dụng.

**Script tiện ích:** `setup.bat` có thể tạo `.env` demo khi chưa có file và khởi động database, nhưng dùng mật khẩu demo cố định. `run-docker.bat` chỉ chạy database. Không cần chạy hai script này nếu làm theo hướng dẫn thủ công dưới đây. `.bat` chỉ khởi động database; cần chạy backend ở bước 4 để tạo tài khoản `admin` trên database trống.

## 3. Tạo database bằng Docker

Mở Docker Desktop và đợi Engine running. Từ gốc repository:

```powershell
docker compose up -d postgres mongo
docker compose ps
```

Đợi cả hai container báo **healthy**. Nếu cần xem lỗi:

```powershell
docker compose logs --tail 80 postgres mongo
```

Compose chạy PostgreSQL `pgvector/pgvector:pg16` và MongoDB `mongo:8.0`. Trên volume mới:

1. `docker/postgres-init.sql` tạo extension vector.
2. `docker/mongo-init.js` tạo user MongoDB ứng dụng.
3. Khi backend khởi động, Flyway tạo/cập nhật các bảng SQL bằng `backend/src/main/resources/db/migration` đến **V22**.
4. Profile `starter` nạp danh mục, tồn kho và `purchasedReviews` từ chính `data/starter/catalog.json`. Bộ dữ liệu gồm 442 sản phẩm, 1.390 biến thể, 80 mẫu xe điện, 3 mẫu xe đạp điện; tạo hai tài khoản đăng nhập `admin` và `customer`. Bộ khởi tạo tạo 13 đơn nhận tại cửa hàng, gán xe, ghi nhận đủ tiền mặt, hoàn tất bàn giao rồi tạo 390 đánh giá của `customer` (mỗi sản phẩm tối đa một đánh giá). Đây là dữ liệu khởi tạo trong database, không phải giao dịch hay đánh giá của khách hàng ngoài đời. Marker và khóa đơn ổn định tránh nhập trùng; kết quả ghi ở `.runtime/starter-ready.json`.

Không cần nhập `.dump` PostgreSQL hoặc `.archive.gz` MongoDB để chạy demo.

**Vector đã sao lưu:** sau khi nạp catalog, profile `starter` nhập `data/starter/vector_store.sql` (442 vector sản phẩm, 768 chiều) khi bảng `vector_store` rỗng. Bảng đã có dữ liệu được giữ nguyên, không ghi đè hoặc tự bổ sung từ file. Bước nhập không cần API key/Gemini. File manifest `vector-store.properties` kiểm checksum catalog/SQL, model và số chiều; kiểm tra ID/tên/hãng/danh mục sau nhập, lỗi sẽ rollback lần nhập. Không bấm reindex toàn bộ nếu chỉ dùng dữ liệu starter không đổi. Xem [cách dùng và giới hạn bản sao lưu vector](docs/vector-search.md#starter-vector-snapshot).

Trong lúc khởi tạo, việc lập chỉ mục theo sự kiện được tạm dừng và các sự kiện outbox giữ trạng thái chờ. Sau khi nhập vector lưu sẵn, các sự kiện không làm đổi nội dung/metadata được bỏ qua mà không tạo embedding lại. Thay đổi sản phẩm thật vẫn cập nhật chỉ mục; nút reindex toàn bộ vẫn có thể chủ động tạo lại embedding. Khi bật vector, backend gọi embedding một lần để kiểm tra số chiều và khi người dùng tìm kiếm/chat.

**Lưu ý database cũ:** tên volume cố định là `motoshop-thymeleaf-starter-postgres-data` và `motoshop-thymeleaf-starter-mongo-data`. Clone sang thư mục khác trên cùng máy vẫn có thể dùng lại dữ liệu. Đổi `.env` không thay mật khẩu đã khởi tạo trong volume. Starter nạp danh mục lần đầu vào database trống. Với database đã hoàn tất bộ catalog cũ, bản cập nhật bổ sung đơn mua và đánh giá một lần, không đặt lại tồn kho hay xóa đơn của người dùng. Tài khoản `seller` mang quyền ADMIN cũ được đổi tên thành `admin` nếu chưa có `admin`, giữ ID, mật khẩu và liên kết dữ liệu. Nút Di chuyển xanh lọc danh mục `xe-dien`, không tìm tên sản phẩm bằng chữ “xe điện”.

## 4. Chạy ứng dụng

### Cách A: IntelliJ IDEA

1. Open `backend/pom.xml` dưới dạng Maven project; đợi tải dependencies. Nếu thiếu thư viện, chọn **Reload All Maven Projects**.
2. Chọn **JDK 21** cho Project SDK, Module SDK và Maven Runner JRE.
3. Tạo cấu hình chạy main class `vn.motoshop.MotoShopApplication`.
4. Working directory: **đường dẫn tuyệt đối đến thư mục `backend`**.
5. Active profiles: **`local,starter,gemini`**. Nếu dùng cấu hình Application, đặt Program arguments `--spring.profiles.active=local,starter,gemini`.
6. Run và đợi log `Started MotoShopApplication`.

Ứng dụng đọc `../.env` theo working directory `backend`. Không chọn profile `dev` cho dữ liệu starter vì profile này có dữ liệu demo cũ. Biến môi trường trong IntelliJ có thể ghi đè giá trị file.

### Cách B: terminal

Từ gốc repository:

```powershell
java -version
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,starter,gemini"
```

Hoặc đóng gói và chạy JAR, vẫn đứng tại `backend`:

```powershell
.\mvnw.cmd clean package -DskipTests
java -jar target/motoshop-0.0.1-SNAPSHOT.jar --spring.profiles.active=local,starter,gemini
```

`-DskipTests` chỉ để đóng gói nhanh, không chứng minh test đạt. Linux/macOS dùng `cp .env.example .env` và `sh ./mvnw` thay Wrapper Windows.

| Địa chỉ | Chức năng |
|---|---|
| http://localhost:8080 | Cửa hàng Thymeleaf |
| http://localhost:8080/login | Đăng nhập |
| http://localhost:8080/admin | Quản trị, yêu cầu ADMIN |
| http://localhost:8080/actuator/health | Kiểm tra ứng dụng, mong đợi `{"status":"UP"}` |
| http://localhost:8080/swagger-ui/index.html | Swagger UI tương tác |
| http://localhost:8080/v3/api-docs | OpenAPI JSON |

### Dữ liệu nghiệp vụ dùng chung

Giữ profile `local,starter` (thêm `gemini` nếu dùng AI) và `STARTER_SEED=true`. Flyway cập nhật schema đến V23; `StarterDataInitializer` gọi `StarterBusinessInitializer` để bổ sung cùng một bộ dữ liệu trên máy mới và database starter đã có. Không cần xóa volume, nhập SQL hay chạy lại setup chỉ để nhận dữ liệu này.

Bộ bổ sung có 10 khuyến mãi cho xe/phụ kiện (giảm phần trăm, giảm tiền, quà tặng), 2 đơn đã bàn giao để xử lý đổi trả/bảo hành, yêu cầu báo giá và một báo giá có xe sẵn trong kho. Mã khởi tạo được lưu để chạy lại không nhân đôi dữ liệu.

Giá vốn mở đầu trong bộ này là số liệu minh họa, không phải giá nhập được cào từ nhà cung cấp: 88% giá niêm yết với xe và 65% với phụ kiện; mặt hàng liên hệ dùng giả định riêng. Giá vốn đã nhập được giữ nguyên. Chỉ các đơn mua thuộc bộ starter được bổ sung bản chụp giá vốn còn thiếu; đơn người dùng tự tạo không bị viết lại. Lần bán tiếp theo lấy giá vốn từ phiên bản hoặc xe đã nhập bằng nghiệp vụ kho.

Trang quản trị kho dùng chung `/admin/business/inventory`. Khách gửi yêu cầu tại nút **Liên hệ báo giá** trên sản phẩm có giá liên hệ; admin phản hồi tại **Báo giá**; khách nhận và xác nhận mua tại `/account/quotes`. Yêu cầu/báo giá chưa giữ hàng và chỉ nhận tiền mặt.

### Tài khoản demo

Sau lần nạp starter thành công trên database trống:

| Đăng nhập | Quyền | Mật khẩu |
|---|---|---|
| `admin` | ADMIN | STARTER_ADMIN_PASSWORD, ví dụ `AdminDemo2026` |
| `customer` | CUSTOMER | STARTER_CUSTOMER_PASSWORD, ví dụ `CustomerDemo2026` |

Bản hiện tại có hai vai trò CUSTOMER/ADMIN. Đổi biến mật khẩu starter sau khi đã nạp không tự đổi mật khẩu tài khoản hiện có.

## 5. Tài liệu API: Swagger/OpenAPI

Bộ tài liệu để import/nộp: [hướng dẫn API và Postman](docs/api-guide.md), [Postman collection](docs/postman/MotoShop.postman_collection.json), [Postman environment](docs/postman/MotoShop.local.postman_environment.json), [OpenAPI JSON](docs/openapi.json). Environment không chứa mật khẩu/token; điền cục bộ trước khi dùng.

Dự án tích hợp `springdoc-openapi-starter-webmvc-ui`; cấu hình ở `config/OpenApiConfig.java`. Khi backend chạy, mở **http://localhost:8080/swagger-ui/index.html** để xem endpoint, schema request/response và thử API.

Profile `local` cho phép xem tài liệu công khai; cấu hình khác yêu cầu ADMIN.

Thử endpoint cần JWT:

1. Chọn `POST /api/auth/login`, bấm **Try it out**, gửi username/password tài khoản starter.
2. Sao chép trường `accessToken` trong JSON trả về.
3. Bấm **Authorize**, nhập token vào scheme `bearerAuth` và gọi endpoint theo quyền tài khoản.

Ví dụ request nếu dùng mật khẩu mẫu:

```json
{"username":"customer","password":"CustomerDemo2026"}
```

CUSTOMER không được gọi API quản trị. Web Thymeleaf dùng session và CSRF; nếu dùng session để ghi qua REST cần tuân thủ CSRF của endpoint. Swagger mô tả REST API, không thay thế các thao tác form HTML trên website.

Xuất đặc tả khi backend đang chạy:

```powershell
Invoke-WebRequest http://localhost:8080/v3/api-docs -OutFile openapi.json
```

Xem thêm [bề mặt MVC/REST](docs/api-surface.md), [thiết kế bảo mật](docs/security-design.md).

## 6. Kiểm tra và chạy test

Checklist sau cài đặt:

- Trang chủ có sản phẩm và ảnh minh họa; tìm kiếm từ khóa, lọc và xem chi tiết được.
- Đăng nhập customer, thêm giỏ và đặt hàng theo tồn kho.
- Đăng nhập admin, mở trang quản trị sản phẩm, đơn và kho.
- Health UP; Swagger/OpenAPI truy cập được.

Đây là checklist dành cho người cài, không phải tuyên bố đã nghiệm thu trên mọi máy mới.

Chạy test không kết nối database tích hợp từ gốc repository:

```powershell
.\tools\test-backend.ps1 -UnitOnly
```

Hoặc từ `backend`, khi môi trường không đặt TEST_*:

```powershell
.\mvnw.cmd clean test
```

Test tích hợp chỉ bật khi đủ TEST_DB_URL, TEST_DB_USERNAME, TEST_DB_PASSWORD và TEST_MONGODB_URI; thiếu cấu hình sẽ bỏ qua và ghi lý do. Muốn chạy tích hợp, sao `.env.test.example` thành `.env.test`, cấu hình **database test riêng** rồi chạy `.\tools\test-backend.ps1` từ gốc. Không dùng database ứng dụng. Namespace test có tiền tố `motoshop_test_`; runner lưu manifest và chỉ dọn namespace của chính lần chạy. Log và số test ở `.cache/test-runs/`. Xem [chốt chặn database test](docs/cloud-test-ddl-plan.md).

## 7. Tính năng tùy chọn

**Chat Gemini:** đặt CHAT_PROVIDER=google-genai, GEMINI_API_KEY hợp lệ và GEMINI_CHAT_MODEL phù hợp tài khoản; mặc định `gemini-3.5-flash-lite` đã được kiểm tra cho chat và tạo bản nháp qua tool. Khởi động lại backend với `local,starter,gemini` sau khi sửa `.env`; kiểm tra biến môi trường trong IntelliJ nếu cấu hình vẫn bị ghi đè. Khả năng dùng từng model phụ thuộc tài khoản, quota và tình trạng dịch vụ. Chat dùng công cụ tra sản phẩm và chuẩn bị đơn được khi VECTOR_ENABLED=false. Tìm kiếm ngữ nghĩa cần cấu hình embedding/vector và reindex riêng theo [vector-search.md](docs/vector-search.md); bật chat không tự bật tìm kiếm vector. Chỉ CUSTOMER được chuẩn bị đơn qua chat; AI trả bản nháp để khách xác nhận trên biểu mẫu, không tự tạo đơn thật hoặc thu tiền. AI cần Internet và quota.

**Cloudinary:** điền CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, CLOUDINARY_API_SECRET, CLOUDINARY_FOLDER rồi khởi động lại. Để trống vẫn xem được ảnh minh họa local. Không đưa khóa thật lên Git.

## 8. Dừng, chạy lại và xử lý lỗi

Dừng backend bằng Stop trong IntelliJ hoặc Ctrl+C. `docker compose stop` dừng database và giữ dữ liệu. Chạy lại bằng `docker compose up -d postgres mongo`, sau đó Run backend. `docker compose down` giữ volume; **`docker compose down -v` xóa volume database**, không dùng khi cần giữ dữ liệu.

| Hiện tượng | Cách kiểm tra |
|---|---|
| Docker không kết nối | Mở Docker Desktop, kiểm tra `docker info` |
| Cổng bị chiếm | Xem `docker ps`; đổi POSTGRES_PORT cùng DB_URL hoặc MONGO_PORT cùng MONGODB_URI |
| Sai mật khẩu DB | Kiểm tra `.env` khớp mật khẩu đã tạo trong volume; không tự xóa volume |
| Thiếu JWT/biến DB | Kiểm tra `.env` ở gốc, working directory backend và biến ghi đè trong IntelliJ |
| Thiếu Cloudinary dependency | Reload Maven project, kiểm tra Internet và JDK 21; không thêm JAR thủ công |
| Không nạp starter | Kiểm tra profile, STARTER_SEED, mật khẩu và dữ liệu/marker cũ |
| Flyway lỗi checksum/migration | Kiểm tra đúng database và lịch sử; không sửa SQL đã áp, tự repair hoặc xóa lịch sử |
| Chat gián đoạn | Kiểm tra provider, key, model, quota; restart sau khi đổi `.env` |

## 9. Cấu trúc và giới hạn

```text
backend/
  pom.xml, mvnw, mvnw.cmd
  src/main/java/vn/motoshop/
    entity/         Entity JPA và enum
    repository/     Repository SQL
    document/       Document MongoDB
    mongo/          Repository MongoDB
    service/        Nghiệp vụ, tracking, gợi ý, chatbot
    dto/            DTO và JavaBean form
    controller/     MVC Thymeleaf, có controller/admin/
    api/            REST, có api/admin/
    security/       Xác thực, phân quyền, rate limit
    config/         Cấu hình, khởi tạo dữ liệu
    exception/      Ngoại lệ nghiệp vụ
  src/main/resources/
    templates/      Thymeleaf
    static/         CSS, JavaScript, ảnh
    db/migration/   Flyway V1–V22
    application*.properties
  src/test/
compose.yaml        Database Docker
docker/             Script khởi tạo database
data/starter/       Dữ liệu chạy thử
tools/              Công cụ kiểm thử
docs/               Tài liệu kỹ thuật
```

SQL quản lý tài khoản, đơn, biến thể/màu, tồn kho và giao dịch. Mongo lưu thông số/ảnh sản phẩm, đánh giá, hội thoại và hành vi. Đơn giữ snapshot màu, giá và số lượng. Web dùng form MVC, session và CSRF.

Giới hạn: thu tiền mặt do quản trị xác nhận, chưa tích hợp cổng thanh toán/ngân hàng; tồn kho và số khung starter là dữ liệu minh họa. Session/giỏ guest ở bộ nhớ một instance. SQL/Mongo không có giao dịch nguyên tử xuyên hai DB. AI và tải ảnh cloud phụ thuộc dịch vụ ngoài.

Tài liệu: [kiến trúc](docs/architecture.md), [phân bổ dữ liệu](docs/data-allocation.md), [tracking](docs/tracking.md), [đánh giá chatbot](docs/chatbot-eval.md). Biên bản cũ trong docs ghi kết quả phiên bản trước, không đại diện kết quả test checkout mới clone.

Vector được bật sẵn trong cấu hình setup: VECTOR_ENABLED=true, VECTOR_INDEX_ON_STARTUP=false. Backend nạp 442 vector từ file có sẵn; không tạo lại cả bộ mỗi lần chạy. Embedding dùng gemini-embedding-001, 768 chiều. Flash-Lite dùng thinking MINIMAL và tối đa 768 token phản hồi; có thể đổi bằng GEMINI_THINKING_LEVEL và GEMINI_MAX_OUTPUT_TOKENS. RAG lấy tối đa 3 đoạn tham khảo, mỗi đoạn 1.800 ký tự. Cấu hình EMBEDDING_PROVIDER=google-genai trong .env cũng tạo model embedding khi IntelliJ vẫn dùng local,starter; profile mặc định từ setup là local,starter,gemini. Active profiles/VM options hoặc biến môi trường đặt riêng trong IntelliJ có thể ghi đè file .env.
