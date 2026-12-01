> Cấu hình provider trong biên bản này là lịch sử. Bản hiện tại chỉ dùng Gemini và application*.properties; xem configuration.md.

> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Nghiệm thu Giai đoạn 0

Ngày kiểm tra: 22/11/2026, Asia/Ho_Chi_Minh. Chỉ đánh giá khung hạ tầng, không đánh giá nghiệp vụ ở các giai đoạn sau.

## Kết quả

| Hạng mục | Kết quả quan sát |
| --- | --- |
| Maven Central | Release mới nhất đúng nhánh: Boot 4.0.10, AI BOM 2.0.3; metadata lấy bằng Python urllib, Maven resolve thành công |
| Compose config | PASS: docker compose config --quiet |
| Compose up | PASS: pgvector/pgvector:pg16 và mongo:7 khởi động, cả hai healthy |
| Backend Java 21 | PASS: spring-boot:run, Tomcat 8080, không cần AI key |
| Flyway | PASS: V1 baseline, application_baseline có một dòng, extension vector có trong PostgreSQL |
| Repository configuration | Hai Enable...Repositories có basePackages riêng; chưa có repository nghiệp vụ |
| Testcontainers | PASS: ContextStartupTest, 1 test, 0 failures, 0 errors, 0 skipped; DB test riêng, Mongo standalone |
| HTTP health trên Compose | PASS: HTTP 200; status=UP, components.db.status=UP, components.mongo.status=UP |
| Frontend | PASS: npm install, npm run build; 22 package audited, 0 vulnerabilities tại lần kiểm tra; Vite 7.3.8, Node 22.12.0 |
| Vite dev server | PASS: GET / và GET /src/main.tsx trả HTTP 200, trang có tiêu đề MotoShop |
| Secret hygiene hiện tại | .env không tracked, được ignore; quét pattern cấu hình JWT/password/API key dài không phát hiện ứng viên trong file source hiện có |
| Diff whitespace | PASS: git diff --check |

## Môi trường và lệnh kiểm chứng

Windows, JDK GraalVM 21.0.7 tại máy; Java mặc định của máy là 8 nên phải đặt JAVA_HOME cho các lệnh Maven. Maven Wrapper 3.10.0; dependency cache kiểm chứng nằm trong .cache/maven-repository (gitignored).

```powershell
# Từ gốc kho, với Docker Desktop đang chạy:
docker compose config --quiet
docker compose up -d
docker compose ps
# Trong backend, JAVA_HOME trỏ JDK 21:
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=../.cache/maven-repository' test
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=../.cache/maven-repository' spring-boot:run
# Trong frontend:
npm install --cache .npm-cache
npm run build
npm run dev
```

Cache override chỉ do sandbox không ghi được cache người dùng; người dùng có thể chạy lệnh README bình thường. Đã dùng quyền chạy ngoài sandbox cho Docker và Maven/JDK: trong sandbox Docker named pipe bị từ chối và javac báo lỗi đóng tài nguyên; bên ngoài compile và test chạy được, không đổi mã nguồn để né lỗi compiler.

Wrapper cũ có lỗi index Target[0] khi thư mục Maven không phải symlink; đã sửa kiểm tra Target null trước. TLS của PowerShell/curl bị SEC_E_NO_CREDENTIALS khi lấy metadata; Python urllib dùng xác minh TLS bình thường đã lấy thành công, không tắt xác minh chứng chỉ.

Test lần đầu so chuỗi JSON health phụ thuộc thứ tự trường nên fail dù health UP; đã sửa đọc JSON bằng Jackson 3 theo path và chạy lại toàn bộ test thành công. Lúc dọn container test, Mongo monitor có thể log socket đóng; kết quả test cuối không lỗi. Flyway có thể cảnh báo vector đã tồn tại từ init script: CREATE EXTENSION IF NOT EXISTS bỏ qua đúng dự kiến.

## Phạm vi và giới hạn

- Chưa thêm Spring Security, springdoc, AI model/vector starter, schema nghiệp vụ, seed, SDK tracking hoặc UI bán hàng: không thuộc Giai đoạn 0.
- V1 chỉ tạo extension và bảng đánh dấu nền tảng; vector_store sẽ tạo theo embedding dimension ở giai đoạn AI.
- Compose dev bind loopback; Mongo không auth và không replica set. Không tạo Mongo transaction manager.
- .env dev đã được tạo riêng bằng giá trị ngẫu nhiên để chạy nghiệm thu, không in/log secret. Không có commit được tạo, không viết lại lịch sử Git. Việc loại credential mẫu khỏi cấu hình hiện tại không xóa nội dung đã tồn tại trong lịch sử cũ; kết quả quét là kiểm tra pattern source hiện tại, không phải chứng nhận secret scan toàn lịch sử.
- Không tích hợp Ollama tùy chọn để Giai đoạn 0 không phụ thuộc tải model hoặc GPU.
- Kiểm tra frontend hiện là build/dev HTTP cho trang khung, không phải kiểm thử luồng nghiệp vụ hoặc responsive của ứng dụng hoàn chỉnh.
