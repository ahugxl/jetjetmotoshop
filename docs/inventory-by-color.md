# Tồn kho từng màu — 26/11/2026

## Đã viết

- JPA `entity/ProductColorStock`, `repository/ProductColorStockRepository`; giữ package theo lớp.
- SQL `product_color_stock` giữ số lượng từng productId + colorCode, số lượng không âm. Tổng product cập nhật cùng giao dịch. Mã rỗng là sản phẩm không màu/tồn kho cũ chưa phân bổ.
- Form sản phẩm và importer nhận số lượng từng màu; server tính tổng. Metadata/ảnh màu vẫn ở Mongo, không dùng kho Mongo để bán hàng.
- Catalog, tìm kiếm và gợi ý lấy số lượng SQL theo lô. Trang chi tiết hiện kho của màu chọn, giới hạn số lượng và khóa mua màu hết hàng.
- Giỏ khách/đăng nhập/merge kiểm kho từng màu; checkout giữ khóa product rồi cập nhật màu có điều kiện. Hủy hoàn đúng mã snapshot; hủy lặp không hoàn thêm, màu đã nghỉ không cộng sang màu khác.
- Dữ liệu mẫu mới có số lượng minh họa; không tự import hoặc sửa dữ liệu hiện có.

## Migration chờ duyệt

File: `backend/src/main/resources/db/migration/V9__inventory_by_color.sql`.

DDL/DML sẽ thực hiện sau khi được duyệt:
1. CREATE TABLE product_color_stock với khóa ngoại product, UNIQUE(product_id,color_code), CHECK mã/số lượng; tạo sequence identity và index của khóa/unique.
2. INSERT ... SELECT chép tồn kho hiện tại sang dòng mã rỗng cho từng sản phẩm. Không UPDATE/DELETE product, orders hay order_item.
3. ENABLE ROW LEVEL SECURITY trên bảng mới; REVOKE quyền Data API của anon/authenticated nếu các role tồn tại; không tạo policy công khai.

Không có lệnh DROP/TRUNCATE, không sửa Mongo. Chưa áp migration lên Supabase và chưa khởi động ứng dụng mới trên cloud. V9 không tự suy luận/chia số lượng theo màu. Sau khi áp, phải kiểm kê và lưu phân bổ từng màu qua quản trị; sản phẩm có màu chưa được phân bổ không đặt được màu. Đơn cũ vẫn được hoàn vào đúng mã hoặc dòng nghỉ, không tự chuyển kho sang mã đang bán.

## Kiểm chứng đã chạy

- `tools/test-backend.ps1 -UnitOnly` chạy Maven `clean test`, exit 0: **197 phát hiện, 113 chạy và đạt, 84 bỏ qua, 0 failure, 0 error**.
- Log: `.cache/test-runs/20261126-233105-backend.log`.
- `npm run check` tại `tools/web`: exit 0 (kiểm tra cú pháp shop.js).
- Các test đã chạy kiểm số lượng màu riêng cho giỏ guest/customer, giới hạn âm/thiếu/overflow, đọc màu chuỗi cũ, SQL ghi đè kho giả từ Mongo, đồng bộ kho từ form, snapshot/trừ/hoàn đúng màu, và HTML đổi màu hết hàng khóa nút mua.
- Hai test tích hợp mới trong SalesIntegrationTest kiểm tranh mua màu cuối và rollback/hoàn kho màu; đã biên dịch nhưng **bỏ qua** cùng bộ cloud do TEST_* tắt có chủ đích. Chưa chứng minh các truy vấn V9 trên PostgreSQL thật, chưa kiểm thử trình duyệt với cloud.
