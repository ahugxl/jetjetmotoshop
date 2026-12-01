> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Nghiệm thu Giai đoạn 4

Ngày 22/11/2026, Asia/Ho_Chi_Minh. Backend Boot 4.0.10/Java 21, PostgreSQL pgvector và MongoDB standalone Testcontainers; không áp index/seed mới lên cloud.

## Kết quả cuối

```powershell
cd backend
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=../.cache/maven-repository' test
```

**83 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS.** Log cuối .cache/phase4-complete.log và surefire-reports gitignored.

| Bộ test | Số ca | Nội dung |
| --- | --- | --- |
| ProductFacadeTest | 4 | Regression compose/catalog |
| ContextStartupTest | 11 | Flyway V1–V4, repository, catalog, transaction boundaries |
| SalesIntegrationTest | 16 | Regression giỏ/đơn/review/tư vấn, rollback/concurrency/IDOR |
| DemoUserSeederTest | 3 | Seed user opt-in/dev-only/password môi trường |
| SecurityIntegrationTest | 30 | JWT/refresh, matrix 4 role, quét mapping |
| ProfileCalculatorTest | 4 | Half-life 14 ngày/28 ngày, ADD>VIEW, REMOVE âm, 20 recent và hết cửa sổ |
| TrackingIntegrationTest | 15 | Mongo tracking thật, consent/proof/link/delete/rate/seed/aggregation/explain |

## Tiêu chí nghiệm thu đã chứng minh

- Guest đồng ý qua consent endpoint và cookie jar → POST PRODUCT_VIEW → Mongo có anonymousId và userId null. Giá/hãng giả trong payload được thay bằng SQL, URL bỏ query và mẫu email/SĐT được che.
- Login customer1 cùng anonymousId/cookie proof → lịch sử guest được gán đúng userId. Body userId=99999 không tác động; authenticated batch dùng SecurityContext.
- Cookie của browser khác không gộp được lịch sử hoặc thay consent của anonymousId bị đoán. Không consent hoặc từ chối thì không có event mới, kể cả server publisher.
- Rút consent dừng cả server/client events; login không tự đảo opt-out; logout xóa proof cookie để tránh gộp trên máy dùng chung.
- Batch 51, enum lạ, UUID sai, loại server-only từ client →400; body >64 KiB →413; vượt quota IP →429. Retry cùng eventId không nhân bản.
- Cart/checkout thật phát ADD_TO_CART/CHECKOUT_START/PURCHASE vào Mongo khi có consent; PURCHASE xây profile ngay. Guest consultation có proof phát CONSULTATION_SUBMIT sau commit, không ghi dữ liệu liên hệ.
- Scheduler builder chọn user dirty; build lần hai không có event mới không đổi computedAt. readDecayed sau 14 ngày cho scores xấp xỉ một nửa.
- DELETE đúng principal xóa events/profile/identity và ghi opt-out; token guest 401. Xóa cùng lúc build không tạo lại profile trong một instance, batch dùng cookie cũ bị bỏ qua.
- Seed dev tạo dữ liệu hành vi hư cấu và profile customer1 khi seeder user được bật riêng. Score hãng được đối chiếu tổng trọng số × exp theo từng event, không chỉ kiểm profile tồn tại.
- Truy vấn userId+ts+sort ts: **winningPlan có IXSCAN và indexName userId_1_ts_1, không hint**. TTL index ts có expireAfterSeconds=15552000, ts là BSON Date; không tuyên bố đã đợi 180 ngày để test xóa vật lý.
- Aggregation kiểm top views/keyword, funnel đúng thứ tự (ADD trước VIEW không thành conversion), CTR=0.5 trên fixture và zero denominator=0; phiên qua 17:00 UTC tách đúng hai ngày Việt Nam.
- Năm analytics endpoint: guest 401, SELLER 403, ADMIN 200; mapping mới có policy rõ ràng.

Lần test đầu có lỗi cú pháp var khai báo kép trong test, đã sửa. Lần sau 76/77 đạt, assertion TTL nhầm compound index chứa ts thành TTL index, đã sửa lọc expireAfterSeconds. Các kết quả đó không được dùng để chứng nhận patch cuối; toàn bộ 83 test cuối đã chạy lại thành công.

## Smoke HTTP thật trên DB local

Đã mở backend bản Giai đoạn 4 trên **http://localhost:8082** với PostgreSQL/Mongo Compose localhost, override DB_URL/username/password/MONGODB_URI trong tiến trình. Không có FLYWAY_DB_* cloud override; log xác nhận JDBC localhost. V4 chạy trên DB local, SEED_DEMO_USERS=false và SEED_DEMO_TRACKING=false cho lượt smoke.

- /actuator/health=UP; Swagger /v3/api-docs=200 có consent/events routes mới.
- POST consent cấp cookie, POST events guest accepted=1, retry cùng ID ignored=1.
- Driver Mongo đọc trực tiếp localhost xác nhận đúng 1 document của anonymousId smoke, userId=null dù body khai 99999 và ts là BSON Date.
- Guest /api/admin/analytics/funnel=401.

Lượt smoke không tạo user/password demo hoặc đơn hàng. Fixture chỉ là một visitor hư cấu trong DB local; snapshot rút gọn .cache/phase4-local-smoke.json gitignored. Login/seed profile/analytics đầy đủ kiểm trong Testcontainers, không được diễn giải thành cloud PASS.

## Phạm vi và giới hạn

- docs/tracking.md có sơ đồ, phân bổ, quyền riêng tư, API và cách Postman; tracking-api.http có body/cookie flow.
- Không còn log-only publisher. Lỗi analytics vẫn best effort, không làm giao dịch đã commit thất bại; chưa có outbox hoặc transaction giữa nhiều document/SQL-Mongo.
- TrackingLock/counter phối hợp một backend instance; chưa xác minh nhiều instance. Session metadata server mặc định theo session cuối đã xác minh, chưa hứa attribution đa thiết bị chính xác.
- SDK React/banner consent chưa thuộc lượt backend; endpoint consent là hợp đồng cho frontend và Postman. Không có API xóa guest riêng, user có thể rút consent hoặc login có proof rồi DELETE.
- .env vẫn ignored/not tracked; chỉ thêm cờ mặc định SEED_DEMO_TRACKING=false và config quota/scheduler, không in hay thay password/key cloud. Seed demo event/user đều cần bật có chủ đích, không seed ở prod.
- Không khởi động Giai đoạn 4 trên Supabase/Atlas. Bước cloud Giai đoạn 3 đã bị chặn chờ phê duyệt; lượt này không thử lại hoặc vòng qua bằng lệnh khác. Cloud cổng 8080 vẫn là bản đã chạy trước đó; bản mới xem thử ở 8082/local.
