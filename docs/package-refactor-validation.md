# Refactor package theo lớp — 23/11/2026

## Phạm vi

Chuyển 96 file Java bằng `git mv`, root vẫn `vn.motoshop`; không thêm tính năng. Các file trước refactor đều chưa tracked nên đã `git add` đúng 96 source trước `git mv`; không có lịch sử commit cũ để bảo toàn cho những file này. Không tạo commit, không stage secret. Các thay đổi đang staged do thao tác Git và các sửa import sau đó còn trong working tree.

Core service/DTO được gom theo lớp. Giữ triển khai mở rộng AI/tracking/recommendation riêng; REST entry point của các phần này chuyển sang api. Record lồng được giữ nguyên. ApiExceptionHandler nằm trong api như mẫu eshop; ApiException nằm trong exception. Không tạo NotFoundException vì trước đây chưa có, tránh thêm abstraction.

Đã cập nhật PersistenceConfig sang repository/mongo riêng biệt. Application vẫn ở root nên entity scan mặc định bao phủ entity; không có @EntityScan, springdoc package filter hoặc logging package filter cần sửa. Đã cập nhật import/FQN trong test và source, gồm wildcard/static/nested class. Xóa 9 package-info scaffold cũ và thư mục iuh rỗng. Không sửa migration, credential hoặc logic.

## Kiểm chứng

- JDK 21.0.7; sau formatter chạy `./mvnw.cmd -q '-Dmaven.repo.local=../.cache/maven-repository' clean test` trong backend, exit 0. Báo cáo XML: 90 tests, 0 failures, 0 errors, 76 skipped; chỉ 14 tests thực thi đạt. Docker không khả dụng, không khởi động Docker và không đổi integration test sang cloud/H2. Log: `.cache/package-refactor-clean-test.log`.
- Lệnh `mvnw.cmd -q ... test` trước clean cũng exit 0 (`.cache/package-refactor-test-final.log`). Không dùng kết quả này để bỏ qua nhu cầu clean bytecode package cũ.
- So sánh 151 source Java trước/sau: thân lớp giữ nguyên sau khi chuẩn hóa package/import/FQN/whitespace và hai chuỗi cấu hình repository. Không có khác biệt khác. `.cache/package-body-check.json`.
- Toàn bộ 64 annotation Request/Get/Post/Put/Patch/DeleteMapping trong source production không đổi trước/sau. Đây là kiểm tra tĩnh, không phải số operations OpenAPI.
- Source không còn controller/ hay persistence/ hoặc iuh/. Bytecode sau clean chỉ còn các package mới và phần mở rộng.
- Google Java Format đã chạy; `git diff --check` exit 0.

## Runtime chưa đạt

Khởi động với cấu hình Supabase/Atlas từ .env, port 8086, profile cloud-check; tắt Flyway, seed, vector, tracking scheduler và giữ ddl-auto=validate để không tự thay đổi cloud. Repository scan xác nhận 8 JPA, 4 Mongo interfaces. Backend kết nối Supabase rồi dừng vì schema thiếu `orders.checkout_key` — lỗi cloud đã ghi nhận trước refactor.

HTTP GET /actuator/health và /v3/api-docs tại 127.0.0.1:8086 đều connection refused (WinError 10061). Vì vậy CHƯA xác nhận health UP hoặc số operations OpenAPI qua runtime trước/sau. Không dùng số annotation tĩnh thay cho kiểm tra này. Cần xử lý schema/cloud trong công việc triển khai riêng trước khi chạy lại; chưa áp V4/V5 hoặc tạo index cloud trong lượt này. Log startup `.cache/phase7-cloud-check.log`, HTTP `.cache/package-refactor-http.json`.

## Cây thư mục sau refactor

```text
vn/motoshop/
  MotoShopApplication.java
  ai/
    chat/
    config/
    rag/
    tools/
  api/
    admin/
  config/
  document/
  dto/
  entity/
  exception/
  mongo/
  recommendation/
  repository/
  security/
  service/
  tracking/
    dto/
    service/
```

Đích của các enum và ProductChangedEvent trong bảng dưới đã cập nhật theo lượt dọn package tiếp theo; cột nguồn giữ đường dẫn lịch sử.

## Bảng di chuyển

| File hiện tại | File mới |
| --- | --- |
| `backend/src/main/java/vn/motoshop/ai/VectorController.java` | `backend/src/main/java/vn/motoshop/api/VectorController.java` |
| `backend/src/main/java/vn/motoshop/user/controller/AdminUserController.java` | `backend/src/main/java/vn/motoshop/api/admin/AdminUserController.java` |
| `backend/src/main/java/vn/motoshop/user/controller/UserController.java` | `backend/src/main/java/vn/motoshop/api/UserController.java` |
| `backend/src/main/java/vn/motoshop/user/dto/UserDto.java` | `backend/src/main/java/vn/motoshop/dto/UserDto.java` |
| `backend/src/main/java/vn/motoshop/user/dto/UserRole.java` | `backend/src/main/java/vn/motoshop/entity/UserRole.java` |
| `backend/src/main/java/vn/motoshop/user/service/UserAdminService.java` | `backend/src/main/java/vn/motoshop/service/UserAdminService.java` |
| `backend/src/main/java/vn/motoshop/tracking/controller/TrackingAnalyticsController.java` | `backend/src/main/java/vn/motoshop/api/admin/TrackingAnalyticsController.java` |
| `backend/src/main/java/vn/motoshop/tracking/controller/TrackingController.java` | `backend/src/main/java/vn/motoshop/api/TrackingController.java` |
| `backend/src/main/java/vn/motoshop/review/controller/ReviewController.java` | `backend/src/main/java/vn/motoshop/api/ReviewController.java` |
| `backend/src/main/java/vn/motoshop/review/dto/ReviewDto.java` | `backend/src/main/java/vn/motoshop/dto/ReviewDto.java` |
| `backend/src/main/java/vn/motoshop/review/dto/ReviewRequest.java` | `backend/src/main/java/vn/motoshop/dto/ReviewRequest.java` |
| `backend/src/main/java/vn/motoshop/review/service/ReviewService.java` | `backend/src/main/java/vn/motoshop/service/ReviewService.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/Brand.java` | `backend/src/main/java/vn/motoshop/entity/Brand.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/BrandRepository.java` | `backend/src/main/java/vn/motoshop/repository/BrandRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/Category.java` | `backend/src/main/java/vn/motoshop/entity/Category.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/CategoryRepository.java` | `backend/src/main/java/vn/motoshop/repository/CategoryRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/ConsultationRequest.java` | `backend/src/main/java/vn/motoshop/entity/ConsultationRequest.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/ConsultationRequestRepository.java` | `backend/src/main/java/vn/motoshop/repository/ConsultationRequestRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/Order.java` | `backend/src/main/java/vn/motoshop/entity/Order.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/OrderItem.java` | `backend/src/main/java/vn/motoshop/entity/OrderItem.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/OrderItemRepository.java` | `backend/src/main/java/vn/motoshop/repository/OrderItemRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/OrderRepository.java` | `backend/src/main/java/vn/motoshop/repository/OrderRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/Product.java` | `backend/src/main/java/vn/motoshop/entity/Product.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/ProductRepository.java` | `backend/src/main/java/vn/motoshop/repository/ProductRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/ProductStatus.java` | `backend/src/main/java/vn/motoshop/entity/ProductStatus.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/ProductType.java` | `backend/src/main/java/vn/motoshop/entity/ProductType.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/RefreshToken.java` | `backend/src/main/java/vn/motoshop/entity/RefreshToken.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/RefreshTokenRepository.java` | `backend/src/main/java/vn/motoshop/repository/RefreshTokenRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/User.java` | `backend/src/main/java/vn/motoshop/entity/User.java` |
| `backend/src/main/java/vn/motoshop/persistence/jpa/UserRepository.java` | `backend/src/main/java/vn/motoshop/repository/UserRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/AiAuditLog.java` | `backend/src/main/java/vn/motoshop/document/AiAuditLog.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/Article.java` | `backend/src/main/java/vn/motoshop/document/Article.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/ArticleRepository.java` | `backend/src/main/java/vn/motoshop/mongo/ArticleRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/Cart.java` | `backend/src/main/java/vn/motoshop/document/Cart.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/CartRepository.java` | `backend/src/main/java/vn/motoshop/mongo/CartRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/ChatConversation.java` | `backend/src/main/java/vn/motoshop/document/ChatConversation.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/ChatGuest.java` | `backend/src/main/java/vn/motoshop/document/ChatGuest.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/ProductDetails.java` | `backend/src/main/java/vn/motoshop/document/ProductDetails.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/ProductDetailsRepository.java` | `backend/src/main/java/vn/motoshop/mongo/ProductDetailsRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/Review.java` | `backend/src/main/java/vn/motoshop/document/Review.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/ReviewRepository.java` | `backend/src/main/java/vn/motoshop/mongo/ReviewRepository.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/TrackingIdentity.java` | `backend/src/main/java/vn/motoshop/document/TrackingIdentity.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/TrackingState.java` | `backend/src/main/java/vn/motoshop/document/TrackingState.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/UserEvent.java` | `backend/src/main/java/vn/motoshop/document/UserEvent.java` |
| `backend/src/main/java/vn/motoshop/persistence/mongo/UserProfile.java` | `backend/src/main/java/vn/motoshop/document/UserProfile.java` |
| `backend/src/main/java/vn/motoshop/order/controller/AdminOrderController.java` | `backend/src/main/java/vn/motoshop/api/admin/AdminOrderController.java` |
| `backend/src/main/java/vn/motoshop/order/controller/OrderController.java` | `backend/src/main/java/vn/motoshop/api/OrderController.java` |
| `backend/src/main/java/vn/motoshop/order/dto/CheckoutRequest.java` | `backend/src/main/java/vn/motoshop/dto/CheckoutRequest.java` |
| `backend/src/main/java/vn/motoshop/order/dto/OrderDto.java` | `backend/src/main/java/vn/motoshop/dto/OrderDto.java` |
| `backend/src/main/java/vn/motoshop/order/dto/OrderStatus.java` | `backend/src/main/java/vn/motoshop/entity/OrderStatus.java` |
| `backend/src/main/java/vn/motoshop/order/dto/OrderSummaryDto.java` | `backend/src/main/java/vn/motoshop/dto/OrderSummaryDto.java` |
| `backend/src/main/java/vn/motoshop/order/dto/OrderType.java` | `backend/src/main/java/vn/motoshop/entity/OrderType.java` |
| `backend/src/main/java/vn/motoshop/order/dto/PaymentMethod.java` | `backend/src/main/java/vn/motoshop/entity/PaymentMethod.java` |
| `backend/src/main/java/vn/motoshop/order/service/CheckoutService.java` | `backend/src/main/java/vn/motoshop/service/CheckoutService.java` |
| `backend/src/main/java/vn/motoshop/order/service/InventoryService.java` | `backend/src/main/java/vn/motoshop/service/InventoryService.java` |
| `backend/src/main/java/vn/motoshop/order/service/OrderAfterCommit.java` | `backend/src/main/java/vn/motoshop/service/OrderAfterCommit.java` |
| `backend/src/main/java/vn/motoshop/order/service/OrderPlacedEvent.java` | `backend/src/main/java/vn/motoshop/service/OrderPlacedEvent.java` |
| `backend/src/main/java/vn/motoshop/order/service/OrderService.java` | `backend/src/main/java/vn/motoshop/service/OrderService.java` |
| `backend/src/main/java/vn/motoshop/content/controller/ArticleController.java` | `backend/src/main/java/vn/motoshop/api/ArticleController.java` |
| `backend/src/main/java/vn/motoshop/content/dto/ArticleDto.java` | `backend/src/main/java/vn/motoshop/dto/ArticleDto.java` |
| `backend/src/main/java/vn/motoshop/content/service/ArticleService.java` | `backend/src/main/java/vn/motoshop/service/ArticleService.java` |
| `backend/src/main/java/vn/motoshop/consultation/controller/ConsultationController.java` | `backend/src/main/java/vn/motoshop/api/ConsultationController.java` |
| `backend/src/main/java/vn/motoshop/consultation/dto/ConsultationDto.java` | `backend/src/main/java/vn/motoshop/dto/ConsultationDto.java` |
| `backend/src/main/java/vn/motoshop/consultation/dto/ConsultationRequestDto.java` | `backend/src/main/java/vn/motoshop/dto/ConsultationRequestDto.java` |
| `backend/src/main/java/vn/motoshop/consultation/service/ConsultationService.java` | `backend/src/main/java/vn/motoshop/service/ConsultationService.java` |
| `backend/src/main/java/vn/motoshop/common/config/DevDataSeeder.java` | `backend/src/main/java/vn/motoshop/config/DevDataSeeder.java` |
| `backend/src/main/java/vn/motoshop/common/config/MongoIndexes.java` | `backend/src/main/java/vn/motoshop/config/MongoIndexes.java` |
| `backend/src/main/java/vn/motoshop/common/config/OpenApiConfig.java` | `backend/src/main/java/vn/motoshop/config/OpenApiConfig.java` |
| `backend/src/main/java/vn/motoshop/common/config/PersistenceConfig.java` | `backend/src/main/java/vn/motoshop/config/PersistenceConfig.java` |
| `backend/src/main/java/vn/motoshop/common/dto/ApiError.java` | `backend/src/main/java/vn/motoshop/dto/ApiError.java` |
| `backend/src/main/java/vn/motoshop/common/dto/PageResponse.java` | `backend/src/main/java/vn/motoshop/dto/PageResponse.java` |
| `backend/src/main/java/vn/motoshop/common/exception/ApiException.java` | `backend/src/main/java/vn/motoshop/exception/ApiException.java` |
| `backend/src/main/java/vn/motoshop/common/exception/ApiExceptionHandler.java` | `backend/src/main/java/vn/motoshop/api/ApiExceptionHandler.java` |
| `backend/src/main/java/vn/motoshop/catalog/controller/AdminProductController.java` | `backend/src/main/java/vn/motoshop/api/admin/AdminProductController.java` |
| `backend/src/main/java/vn/motoshop/catalog/controller/ProductController.java` | `backend/src/main/java/vn/motoshop/api/ProductController.java` |
| `backend/src/main/java/vn/motoshop/catalog/controller/ReferenceController.java` | `backend/src/main/java/vn/motoshop/api/ReferenceController.java` |
| `backend/src/main/java/vn/motoshop/catalog/dto/ProductChangedEvent.java` | `backend/src/main/java/vn/motoshop/service/ProductChangedEvent.java` |
| `backend/src/main/java/vn/motoshop/catalog/dto/ProductDto.java` | `backend/src/main/java/vn/motoshop/dto/ProductDto.java` |
| `backend/src/main/java/vn/motoshop/catalog/dto/ProductRequest.java` | `backend/src/main/java/vn/motoshop/dto/ProductRequest.java` |
| `backend/src/main/java/vn/motoshop/catalog/service/ProductCoreService.java` | `backend/src/main/java/vn/motoshop/service/ProductCoreService.java` |
| `backend/src/main/java/vn/motoshop/catalog/service/ProductDetailsService.java` | `backend/src/main/java/vn/motoshop/service/ProductDetailsService.java` |
| `backend/src/main/java/vn/motoshop/catalog/service/ProductFacade.java` | `backend/src/main/java/vn/motoshop/service/ProductFacade.java` |
| `backend/src/main/java/vn/motoshop/catalog/service/ReferenceService.java` | `backend/src/main/java/vn/motoshop/service/ReferenceService.java` |
| `backend/src/main/java/vn/motoshop/cart/controller/CartController.java` | `backend/src/main/java/vn/motoshop/api/CartController.java` |
| `backend/src/main/java/vn/motoshop/cart/dto/CartDto.java` | `backend/src/main/java/vn/motoshop/dto/CartDto.java` |
| `backend/src/main/java/vn/motoshop/cart/dto/CartRequests.java` | `backend/src/main/java/vn/motoshop/dto/CartRequests.java` |
| `backend/src/main/java/vn/motoshop/cart/service/CartService.java` | `backend/src/main/java/vn/motoshop/service/CartService.java` |
| `backend/src/main/java/vn/motoshop/cart/service/CartStore.java` | `backend/src/main/java/vn/motoshop/service/CartStore.java` |
| `backend/src/main/java/vn/motoshop/auth/controller/AuthController.java` | `backend/src/main/java/vn/motoshop/api/AuthController.java` |
| `backend/src/main/java/vn/motoshop/auth/dto/LoginRequest.java` | `backend/src/main/java/vn/motoshop/dto/LoginRequest.java` |
| `backend/src/main/java/vn/motoshop/auth/dto/RegisterRequest.java` | `backend/src/main/java/vn/motoshop/dto/RegisterRequest.java` |
| `backend/src/main/java/vn/motoshop/auth/dto/TokenResponse.java` | `backend/src/main/java/vn/motoshop/dto/TokenResponse.java` |
| `backend/src/main/java/vn/motoshop/auth/service/AuthService.java` | `backend/src/main/java/vn/motoshop/service/AuthService.java` |
| `backend/src/main/java/vn/motoshop/auth/service/DemoUserSeeder.java` | `backend/src/main/java/vn/motoshop/service/DemoUserSeeder.java` |
| `backend/src/main/java/vn/motoshop/auth/service/RefreshTokenService.java` | `backend/src/main/java/vn/motoshop/service/RefreshTokenService.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ChatController.java` | `backend/src/main/java/vn/motoshop/api/ChatController.java` |
