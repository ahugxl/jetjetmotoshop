# Gom package theo lớp eshop - 26/11/2026

## Kết quả

Đã di chuyển 34 file production và 5 test từ tracking/recommendation/ai về cùng cấu trúc theo lớp. Không đổi tên class, tên bean, property prefix, URL, schema, migration hay logic nghiệp vụ.

```text
vn.motoshop/
  entity/           JPA và enum, gồm EventType
  repository/       JPA repository
  document/         Mongo document
  mongo/            Mongo repository và ChatMemoryMongoRepository
  service/          Sản phẩm/giỏ/đơn, tracking, gợi ý, AI, tools/advisor/helper/scheduler/publisher
  dto/              DTO/form, gồm TrackingRequest
  config/           SQL/Mongo/OpenAPI, TrackingProperties/VectorProperties và seed
  security/         SecurityConfig/JWT, TrackingRequestFilter/TrackingRateLimiter, ChatGuard/ChatLimits
  exception/
  controller/       Thymeleaf
    admin/
  api/              REST tối thiểu
    admin/
  cart/             GuestCart theo session
```

Không còn package production hoặc test tracking, recommendation, ai riêng. Các test ProfileCalculatorTest, RecommendationRankerTest, TrackingIntegrationTest, VectorIntegrationTest, ChatIntegrationTest ở `src/test/java/vn/motoshop/service`.

Bảng đủ từng file trước/sau: [layer-package-move-plan.md](layer-package-move-plan.md). Tại lúc di chuyển, cả 34 file production đều chưa được Git theo dõi (`git ls-files`); vì vậy dùng filesystem move bằng terminal, không tạo commit hay stage lại công việc khác. Không có lịch sử Git của các file này để giữ bằng git mv.

## Cập nhật đồng bộ

Package declaration, import thường/wildcard/static và tên lớp đầy đủ trong cả production/test đã cập nhật. Các tham chiếu chính xác trong cấu hình/tài liệu cũng cập nhật. AGENTS.md bỏ ngoại lệ module tracking/AI: mọi file mới dùng các lớp như trên.

JPA vẫn `@EnableJpaRepositories(basePackages="vn.motoshop.repository")`; Mongo vẫn `@EnableMongoRepositories(basePackages="vn.motoshop.mongo")`, hai package không lồng nhau. Mongo document/JPA entity không chuyển trong lượt này, không thay `_class` của dữ liệu hiện có. Adapter ChatMemoryMongoRepository là class @Repository, không phải interface JPA; vẫn dùng MongoTemplate.

## Kết quả lệnh thật

- So sánh 185 file Java trước/sau: không có khác biệt phần thân sau khi loại package/import, khoảng trắng và chuẩn hóa tên lớp đầy đủ được di chuyển. JSON bằng chứng `.cache/layer-move-integrity.json`.
- `tools/test-backend.ps1 -UnitOnly` chạy Maven clean test, exit 0: 178 discovered, 96 executed/pass, 82 skipped, 0 failures, 0 errors. Log `.cache/test-runs/20261126-220017-backend.log`.
- TEST_* bị xóa trong UnitOnly; các test cloud được biên dịch nhưng không thực thi, skip có lý do rõ. Không coi skip là pass.
- Kiểm tra mọi file production: package khớp thư mục, 0 lỗi. rg không còn tham chiếu Java/config tới namespace vn.motoshop.tracking/recommendation/ai cũ.

Không áp migration, không đổi dữ liệu cloud hay thêm tính năng. Các biên bản phase cũ có thể mô tả tổ chức module trước refactor; bảng này và architecture.md là cấu trúc hiện hành.

- Khởi động Spring Boot với Supabase/Atlas sau đổi package: thành công; `/actuator/health` UP, GET `/api/products?page=0&size=1` 200. Log `.cache/layer-package-startup.log`. Profile kiểm tra đã tắt Flyway, seed dev, vector startup và lịch tracking; không thử thao tác ghi nghiệp vụ. Server kiểm tra dừng sau xác minh.
- `git diff --check`: exit 0.
