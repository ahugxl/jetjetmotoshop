# Dọn package enum và event — 23/11/2026

Chỉ dùng terminal; không thay logic nghiệp vụ, enum value hay hợp đồng JSON.

| File trước | File hiện tại |
|---|---|
| `dto/OrderStatus.java` | `entity/OrderStatus.java` |
| `dto/OrderType.java` | `entity/OrderType.java` |
| `dto/PaymentMethod.java` | `entity/PaymentMethod.java` |
| `dto/UserRole.java` | `entity/UserRole.java` |
| `dto/ProductChangedEvent.java` | `service/ProductChangedEvent.java` |

Năm file được chuyển bằng `git mv`; package/import/FQN của production và test đã cập nhật. `ProductStatus`/`ProductType` vốn ở `entity`, `OrderPlacedEvent` vốn ở `service`, nên giữ nguyên. Không đổi `UserRole` thành `Role` để tránh mở rộng phạm vi đổi tên.

Giữ event trong `service/` vì service ở đây phát sự kiện, không cần thêm namespace `event/`.

`cart/` chỉ có `package-info.java` khung, không có class nghiệp vụ; đã bỏ khung và thư mục. `Cart` document, repository, service vẫn ở các package theo lớp hiện có. Tài liệu kiến trúc và đích của bảng di chuyển đã cập nhật; đường dẫn nguồn lịch sử trong bảng và ví dụ của eshop được giữ nguyên, không phải cấu trúc hiện tại MotoShop.

## Kiểm chứng

- So sánh **179 file Java** với snapshot trước lượt refactor, bỏ qua package/import/FQN và whitespace: **0 khác biệt nội dung**. Bằng chứng local ignored: `.cache/enum-event-refactor-body-check.json`.
- JDK21, lệnh thực tế từ backend: `mvnw.cmd -q -Dmaven.repo.local=../.cache/maven-repository clean test`, qua `tools/test-backend.ps1 -UnitOnly`.
- Kết quả: **exit0; 151 ca báo cáo, 70 thực thi đạt, 81 bỏ qua, 0 failures, 0 errors**. `TEST_*` được xóa trong môi trường tiến trình; console/Surefire ghi lý do skip cloud. Ca cleanup thủ công cũng chỉ chạy khi có tham số riêng. Không tuyên bố đã chạy tích hợp cloud.
- Log: `.cache/test-runs/20261123-022257-backend.log`; summary cùng tên thêm `.summary.json`.
- Lượt đầu trong sandbox lỗi compiler `Cannot close compiler resources`; chạy lại ngoài sandbox với cùng JDK21 thành công. Không sửa logic để né lỗi môi trường.
- Không còn FQN `vn.motoshop.dto.OrderStatus/OrderType/PaymentMethod/UserRole/ProductChangedEvent` trong source; `git diff --check` đạt.

Không ghi Supabase/Atlas, không chạy E2E, không thay trạng thái sản phẩm hiện có. Lượt cloud có DDL/DML vẫn chờ duyệt kế hoạch riêng.
