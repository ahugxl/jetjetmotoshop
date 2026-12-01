> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Giai đoạn 7 — rà soát và nghiệm thu

Ngày kiểm tra: 23/11/2026 (Asia/Saigon).

Cập nhật từ Giai đoạn 8 cùng ngày: người dùng đã cho phép áp V4/V5 và index cloud. Backend Supabase/Atlas đã health UP và các luồng React mua hàng/phiên được kiểm chứng. Lỗi thiếu checkout_key dưới đây là kết quả lịch sử trước migration; xem [phase-8-validation.md](phase-8-validation.md) để biết phạm vi kiểm tra mới và giới hạn hiện tại.

**Trạng thái: đã có triển khai frontend, chưa đạt nghiệm thu tích hợp cloud.** Không sử dụng Docker trong lượt kiểm tra này.

## Kết quả xác minh hiện tại

- `.env` cấu hình PostgreSQL trên Supabase và MongoDB Atlas, không phải database local. Không thay đổi `.env`.
- Chạy backend với các kết nối từ `.env`, profile kiểm tra `cloud-check`, port 8086. Tắt Flyway, seed demo, tracking scheduler và vector để kiểm tra nền tảng mà không tự áp migration/seed. Giữ Hibernate `ddl-auto=validate`.
- Kết nối Supabase thành công, PostgreSQL báo phiên bản 17.12. Backend dừng khi kiểm tra schema: `Schema validation: missing column [checkout_key] in table [orders]`. Lặp lại ngoài sandbox vẫn cùng lỗi. Vì vậy lỗi schema không phải do Docker hay Vite.
- Migration V4 hiện có thêm cột UUID `orders.checkout_key` và unique index theo `(user_id, checkout_key)`. Chưa áp migration trong lượt kiểm tra này. Lỗi đầu tiên không chứng minh các migration/schema khác đã đầy đủ.
- Thử chẩn đoán riêng với Hibernate validation tắt không khởi động thành công trong sandbox do DNS Mongo SRV timeout. Kiểm tra DNS SRV ngoài sandbox phân giải được ba node Atlas. Điều này chỉ xác nhận DNS, chưa xác nhận đăng nhập/truy vấn Atlas.
- Mã MongoIndexes tạo index khi ứng dụng khởi động; cần tính cả thay đổi index khi triển khai backend lên cloud.
- `npm run build`: PASS (Vite 7.3.8; có cảnh báo annotation từ dependency Zod, không làm build thất bại). `npm run lint`: PASS; `npm test`: PASS, 2 file / 10 test. Test interceptor/tracking là test tự động giả lập, không thay thế kiểm tra trình duyệt với cloud.

## Phạm vi mã nguồn đã rà soát

Vite proxy `/api`, Tailwind, font nội bộ, các component Button/Input/Card/Modal/Skeleton/Pagination/Toast; layout/header/footer/menu role; access token trong Zustand memory; khôi phục phiên bằng refresh cookie; single-flight interceptor và ProtectedRoute; trang chủ, giới thiệu, danh mục xe/phụ kiện, tìm kiếm từ khóa/ngữ nghĩa, chi tiết, bài viết/chính sách, liên hệ, đăng nhập/đăng ký và trang lỗi. Home/chi tiết gọi API recommendations với user hoặc anonymousId.

Đây là xác nhận hiện diện của mã, chưa khẳng định tất cả hành vi đã đạt khi kết nối cloud.

## Chưa nghiệm thu được

1. Duyệt toàn bộ luồng xem hàng bằng API cloud, filter/sort/page, tương thích, ngữ nghĩa và gợi ý cá nhân hóa.
2. Đăng nhập, reload giữ phiên và tự refresh access token hết hạn bằng cookie thật trên trình duyệt.
3. Không lỗi console với backend hoạt động; ảnh desktop/mobile với dữ liệu cloud.

Các log `.cache/phase7-live-*.json` cũ thuộc kiểm tra local trước đây, không tính là bằng chứng cloud của lượt này.

## Bước tiếp theo

Đối chiếu lịch sử Flyway và schema vector/model trên Supabase, chuẩn bị migration phù hợp trước khi chạy backend bình thường. Không suy đoán số chiều vector từ database local. Sau khi backend khởi động với schema validation bật và health SQL/Mongo đạt, nối Vite proxy và chạy các ca nghiệm thu còn thiếu. Không cần Docker.
