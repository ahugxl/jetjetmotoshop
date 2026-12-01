# MotoShop — bản nháp hướng dẫn chạy máy mới

CHƯA NGHIỆM THU. Chờ phiên refactor importer commit; không dùng tài liệu này thay README chính.

Ứng dụng học tập gồm Spring Boot REST + React SPA, Supabase PostgreSQL/pgvector và MongoDB Atlas. Không cần Docker. Thanh toán là mô phỏng, catalog demo không phải công bố của hãng.

## Chuẩn bị

- Git, JDK 21 (kiểm `java -version` và JAVA_HOME), Node >=22.13 và npm. Maven Wrapper đã có trong backend; lần đầu cần Internet tải Maven/dependency. `npm ci` dùng package-lock.json.
- Một PostgreSQL có extension vector và một MongoDB database. Khuyến nghị dự án cloud dành cho phát triển, không dùng production khi demo/test. Quyền JDBC phải đủ Flyway migration và truy cập các bảng có RLS (table owner hoặc role backend được cấu hình riêng).
- Atlas: database user riêng, network allowlist đúng IP, mật khẩu URI được URL encode. Không ghi key/password vào frontend hoặc Git.

## Cấu hình cloud

Sao chép `.env.example` thành `.env` ở gốc. Điền DB_URL, DB_USERNAME, DB_PASSWORD, MONGODB_URI. JDBC dùng TLS và direct/session endpoint; không dùng transaction pooler cho bài thử này. Không dùng Supabase anon key thay mật khẩu SQL. Spring đọc ../.env khi chạy từ backend; giá trị môi trường ưu tiên hơn file.

Tạo JWT_SECRET Base64 bằng PowerShell (không dùng mật khẩu demo làm JWT secret):

```powershell
$jwtBytes = New-Object byte[] 32
$generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$generator.GetBytes($jwtBytes)
[Convert]::ToBase64String($jwtBytes)
$generator.Dispose()
```

Chế độ chỉ xem hàng/đặt hàng, chưa bật AI: EMBEDDING_PROVIDER=none, VECTOR_ENABLED=false, SPRING_PROFILES_ACTIVE=dev. Để dùng Gemini: dev,gemini + GEMINI_API_KEY + EMBEDDING_DIMENSIONS=768 + VECTOR_ENABLED=true; không đổi kích thước của bảng vector đang có. Đặt VECTOR_INDEX_ON_STARTUP=false để chủ động bấm Reindex bằng ADMIN. Phải giữ model/không gian embedding nhất quán; không đổi provider chỉ để vượt quota.

SEED_DEMO_USERS mặc định false. Chỉ bật ở dev kèm DEMO_USERS_PASSWORD riêng để tạo admin1/seller1/customer1/customer2/locked nếu chưa tồn tại; không reset tài khoản đã có. Tắt lại sau lần tạo. Không có mật khẩu mặc định công khai.

## Khởi động

Terminal 1, từ backend:

```powershell
.\mvnw.cmd spring-boot:run
```

Terminal 2, từ frontend:

```powershell
npm ci
npm run dev
```

Mở http://localhost:5173, backend http://localhost:8080/actuator/health. CORS_ORIGINS phải đúng origin frontend; tránh trộn localhost và 127.0.0.1 vì cookie khác host. Vite proxy /api và /images tới backend; đặt API_PROXY_TARGET trong frontend/.env.local khi thay port. API key không dùng tiền tố VITE_.

## Kiểm tra (chờ xác minh lại sau commit)

- Backend: `mvnw.cmd test`; mặc định các test cần DB sẽ skip nếu chưa có TEST_DB_URL. Phải chạy đủ chế độ DB thật trước khi tuyên bố nghiệm thu.
- Chế độ tích hợp mới: TEST_DB_URL/TEST_DB_USERNAME/TEST_DB_PASSWORD/TEST_MONGODB_URI. Test tự tạo schema SQL và DB Mongo có tiền tố motoshop_test_ riêng mỗi lớp, embedding/model giả, không Docker. Cần hoàn thiện script chạy và dọn namespace theo manifest; không trỏ test vào bảng ứng dụng.
- Frontend: `npm run build`, `npm run lint`, `npm test`.
- E2E: `npm run test:e2e` với E2E_BASE_URL và demo password của môi trường thử. Chat UI mặc định replay SSE có nhãn; E2E_LIVE_CHAT và E2E_REINDEX là opt-in tốn quota. Cần bỏ ràng buộc port5178 cũ trong shopping test trước chạy ở port khác.

## Khi lỗi

Health không UP: kiểm quyền/IP/TLS của cả hai DB, migration và tên database; không paste connection string lên chat/log. Không đổi checksum migration đã áp dụng. 401 sau reload: kiểm cookie origin/Secure, proxy và /api/auth/refresh. Chat 429/503: kiểm quota/provider, giữ nguyên lỗi; không gọi replay là model thật. Số chiều vector khác cấu hình: dừng, lên kế hoạch migrate/reindex, không tự drop bảng.

Production phải dùng prod + HTTPS + cookie Secure, origin cụ thể, không dev seeder/importer, giới hạn proxy/rate/quota, DB role tối thiểu và backup. Chưa nghiệm thu triển khai production.
