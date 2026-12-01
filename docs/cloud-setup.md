# Cấu hình Supabase PostgreSQL và MongoDB Atlas

Đã có các biến trống trong .env để người dùng điền. Không gửi mật khẩu trong chat và không commit .env. Chưa kết nối cloud thành công nếu chưa có giá trị thật; test local không chứng minh credential/network cloud hoạt động.

## Supabase

Lấy JDBC host/user/password từ Connect của dự án, không dùng anon key/service role key làm mật khẩu JDBC. Backend là client PostgreSQL trực tiếp, không dùng Supabase Auth. Điền:

```properties
DB_URL=jdbc:postgresql://HOST:5432/postgres?sslmode=require
DB_USERNAME=USERNAME_FROM_CONNECT
DB_PASSWORD=YOUR_DATABASE_PASSWORD
```

Direct connection phù hợp ứng dụng backend dài hạn và migration; nếu môi trường chỉ IPv4 thì dùng session pooler cổng 5432 với username do Supabase cung cấp. Không chọn transaction pooler 6543 cho Flyway. Có thể điền riêng FLYWAY_DB_URL/FLYWAY_DB_USERNAME/FLYWAY_DB_PASSWORD nếu migration và runtime khác endpoint/role; nếu không có thì bỏ comment/không khai báo để kế thừa DB_*. Không để biến FLYWAY_* rỗng nếu đã bật.

Tài khoản Flyway cần quyền tạo extension vector, table và index. Không đổi V1 đã áp dụng; không bật baseline-on-migrate để bỏ qua schema có dữ liệu. Nếu public schema đã có bảng trùng tên hoặc chưa có flyway history, cần rà soát trước; không DROP/reset DB. Không cấu hình client frontend truy cập thẳng bảng; khi dùng public schema Supabase, phải kiểm tra quyền Data API/RLS của dự án để các bảng giao dịch không bị expose qua kênh khác ngoài backend. Giai đoạn 1 chưa cấu hình chính sách Supabase RLS tự động.

## MongoDB Atlas

Tạo database user (khác tài khoản đăng nhập Atlas), cấp quyền readWrite cho database dùng ứng dụng; thêm IP máy backend vào Network Access, không mặc định mở mọi IP. Dán URI từ Atlas Connect Drivers, có tên DB rõ ràng:

```properties
MONGODB_URI=mongodb+srv://USER:URL_ENCODED_PASSWORD@CLUSTER/motoshop?retryWrites=true&w=majority
```

URL-encode ký tự đặc biệt trong username/password URI, không tắt TLS/kiểm tra certificate. Driver tự dùng SRV/TLS. Ứng dụng không dùng Mongo transaction dù Atlas hỗ trợ topology khác local. Database user cần quyền tạo index để cấu hình startup chạy được.

## Khởi động

Chạy từ backend để Spring import ../.env. File .env theo định dạng properties: không quote/export; escape ký tự backslash nếu mật khẩu chứa backslash hoặc ưu tiên đặt credential qua environment của tiến trình. Các dòng chú thích có ví dụ, không có secret thật.

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Dev mặc định chạy seed hư cấu; cloud dành production nên đặt SPRING_PROFILES_ACTIVE=prod trong môi trường tiến trình để không seed. Dùng dự án/database dev riêng khi muốn thử V3 và mẫu Mongo. Kiểm tra /actuator/health (dev có db/mongo riêng), /api/products/1 sau khi seed, /swagger-ui/index.html. Chưa có auth cho admin ở Giai đoạn 1.

## Chạy local khi các ô cloud chưa điền

Giữ POSTGRES_USER/POSTGRES_PASSWORD cho Compose; chạy docker compose up -d từ gốc. Trước khi chạy Maven trong backend, đặt environment DB_URL=jdbc:postgresql://localhost:5432/motoshop, DB_USERNAME=motoshop, DB_PASSWORD bằng password Compose và MONGODB_URI=mongodb://localhost:27017/motoshop. Environment ưu tiên hơn các ô cloud trống trong .env. Không in password vào log. Testcontainers tự override cả datasource/Flyway/Mongo, không dùng credential cloud.

Nguồn chính thức: [Supabase connection modes](https://supabase.com/docs/guides/database/connecting-to-postgres), [Atlas driver connection](https://www.mongodb.com/docs/atlas/driver-connection/). Springdoc 3.0.3 được chọn theo ma trận Boot 4.0.x → springdoc 3.0.x tại [springdoc](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot).
