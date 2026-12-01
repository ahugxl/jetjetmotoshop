# Kiến trúc hiện có — bản nháp Giai đoạn 10

Cần đối chiếu lại sau commit importer. Đây là mô tả triển khai, không phải tuyên bố mọi test đã đạt.

```mermaid
flowchart LR
  UI[React SPA: public / customer / admin] -->|REST + Bearer / cookie refresh| API[Spring Security + REST API]
  UI -->|fetch SSE| CHAT[ChatService + advisors + tools]
  API --> SQL[(Supabase PostgreSQL)]
  API --> MONGO[(MongoDB Atlas)]
  API --> REC[RecommendationService]
  REC --> PROFILE[ProfileBuilder]
  PROFILE --> MONGO
  REC --> VECTOR[(pgvector)]
  CHAT --> VECTOR
  CHAT -->|giá / tồn kho / đơn chính chủ| API
  CHAT --> MONGO
  CHAT --> MODEL[Gemini]
```

Root vn.motoshop: entity/repository là JPA; document/mongo là Mongo; service/dto/exception/security/api/api.admin/config theo lớp. tracking/recommendation/ai giữ namespace mở rộng. Importer đang được phiên khác di chuyển; chưa chốt cây cho đến commit.

Access token chỉ trong bộ nhớ React; refresh token HttpOnly/SameSite Strict, server lưu hash và khóa hàng khi rotate. JWT mang ID; mỗi request tải quyền/trạng thái tài khoản mới từ SQL. ADMIN kế thừa SELLER, không CUSTOMER. UI ẩn menu và chặn route; server kiểm tra URL + method security + ownership.

Sản phẩm ghi SQL DRAFT, ghi Mongo, rồi ACTIVE; lỗi giữa chừng giữ DRAFT để đồng bộ lại. Không có transaction xuyên SQL/Mongo. Giá và tồn kho luôn từ SQL, metadata/vector không quyết định giao dịch.

Checkout đọc snapshot giỏ Mongo, giao dịch SQL trừ kho bằng UPDATE có điều kiện và tạo order/item snapshot; requestId chống retry trùng, khóa hàng khi chuyển trạng thái/hoàn kho. Sau commit mới dọn giỏ có điều kiện và phát tracking. Tác vụ sau commit chưa có durable outbox; lỗi có thể cần đối soát.

Tracking cần consent và proof cookie; đăng nhập chỉ gộp lịch sử guest đã chứng minh sở hữu. Profile tổng hợp decay14ngày; recommendation kết hợp vector/profile/popularity rồi đối chiếu SQL ACTIVE. Chat dùng RAG tham chiếu, tool giá/tồn kho SQL và tool đơn chỉ CUSTOMER chính chủ; memory Mongo, lease theo hội thoại, giới hạn tool/thời gian/độ dài.

Dashboard SELLER/ADMIN đọc thống kê SQL; analytics hành vi chỉ ADMIN đọc Mongo aggregate. Doanh thu theo ngày tạo đơn và thanh toán mô phỏng, không phải sổ kế toán.

Một backend instance là phạm vi kiểm tra hiện tại. Rate limiter và một số lock trong bộ nhớ chưa bảo đảm giới hạn chung trên nhiều instance. HTTPS/reverse proxy/backup/giám sát triển khai chưa nghiệm thu.
