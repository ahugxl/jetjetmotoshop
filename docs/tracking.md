# User Tracking và hồ sơ sở thích — Giai đoạn 4

## Luồng dữ liệu

```mermaid
flowchart TD
  Consent[Client xác nhận consent + anonymousId/sessionId] --> Gate[POST /api/track/consent]
  Gate --> Proof[Cookie HttpOnly chứng minh sở hữu anonymousId]
  Client[Tracker hoặc Postman] --> Guard[Giới hạn IP, body, batch, DTO whitelist]
  Proof --> Guard
  Guard --> Security[SecurityContext lấy userId; kiểm consent]
  Security --> Enrich[SQL bổ sung ID hãng/danh mục/loại/giá]
  Enrich --> Events[(Mongo user_events / TTL 180 ngày)]
  Sales[Cart / checkout / consultation services] --> Publisher[MongoTrackingPublisher]
  Publisher --> Security
  Login[Đăng nhập + anonymousId + proof cookie] --> Merge[Gán userId cho lịch sử guest chưa gán]
  Merge --> Events
  Events --> Dirty[tracking_states.dirty]
  Dirty --> Builder[ProfileBuilder mỗi 5 phút; ngay sau PURCHASE]
  Builder --> Profile[(Mongo user_profiles)]
  Events --> Aggregate[Mongo aggregation ADMIN]
  Delete[DELETE /api/me/tracking] --> Erase[Xóa events/profile/identity; giữ opt-out tối thiểu]
```

Không còn LoggingTrackingPublisher tạm. MongoTrackingPublisher ghi database thật; không chỉ log hoặc lưu memory. Lỗi analytics được ghi loại lỗi và không làm nghiệp vụ SQL đã commit thất bại. PURCHASE ghi sau commit order, không ghi khi rollback; ADD/REMOVE sau thao tác giỏ thành công, CHECKOUT_START trước transaction đặt hàng. CONSULTATION_SUBMIT phát sau commit, có thể theo guest có proof. CHAT_QUESTION đã có trong enum/server whitelist nhưng chatbot chưa triển khai nên chưa phát thực tế.

## Vì sao MongoDB

Sự kiện append-only, nhiều kiểu payload tùy hành vi, không cần FK/JOIN với từng request; TTL và aggregation phù hợp vòng đời/analytics. PostgreSQL vẫn giữ giá/tồn kho/đơn hàng có ACID. Trường price trong event là quan sát lịch sử lấy từ SQL lúc server làm giàu, không là giá bán hiện tại hoặc bằng chứng số tiền đã thanh toán. Báo cáo tiền/đơn chính thức phải đọc SQL, không dựa tracking.

## Collections và index thật

| Collection | Nội dung/index |
| --- | --- |
| user_events | _id chống lặp eventId, eventType/ts, userId nullable, anonymousId/sessionId, productId/categoryId/brandId/productType, keyword/price/quantity/dwellMs/source/page/referrer/device/userAgent |
| user_events | (userId,ts), (anonymousId,ts), (eventType,ts); TTL riêng ts=15552000 giây (180 ngày) |
| user_profiles | userId, categoryScores/brandScores/typeScores, priceRange, topKeywords, recentProductIds, computedAt; unique sparse userId |
| tracking_identities | anonymousId là _id, proofHash SHA-256, consent, userId sau xác minh, sessionId, updatedAt; userId index, proofHash unique sparse, TTL updatedAt 180 ngày |
| tracking_states | _id theo user, consent/dirty, anonymousId/sessionId cuối đã xác minh, updatedAt; index (dirty,consent) |

Client có UUID do mình sinh cho anonymousId và sessionId. Event ts là BSON Date; TTL không xóa tức thì nên truy vấn/profile luôn giới hạn cửa sổ 180 ngày. Không tạo profile guest với userId=null để tránh hiểu sai unique sparse. Không có transaction Mongo hoặc yêu cầu replica set; test dùng Mongo standalone.

## Consent, proof và danh tính

1. Mặc định không theo dõi. Client gửi POST /api/track/consent với anonymousId/sessionId UUID, consent true/false và X-Requested-With: MotoShop.
2. Server cấp MOTOSHOP_TRACKING HttpOnly, SameSite=Strict, Path=/, Secure theo môi trường. Chỉ lưu hash, không trả raw proof trong JSON. Postman/browser giữ cookie; dùng credentials:include khi gọi khác origin.
3. POST /api/track/events cần cookie chứng minh quyền sở hữu và consent được server lưu. Chỉ đặt consent=true/userId tùy ý trong JSON không có tác dụng. Không có hoặc từ chối consent: 200 với accepted=0/ignored=N, không ghi events. Consent của tài khoản đã opt-out không bị login tự bật lại; bật lại phải xác nhận consent khi đã đăng nhập.
4. Đăng nhập nhận thêm anonymousId tùy chọn. Sau AuthenticationManager xác thực thành công, server chỉ merge nếu proof cookie đúng và identity chưa thuộc tài khoản khác. updateMany chỉ gán các event userId đang null. Không nhận userId đích từ client. Merge cũng build profile để lịch sử trước đăng nhập không bị mất.
5. Login vẫn thành công nếu không có proof hoặc analytics tạm lỗi; khi đó không gộp. Không coi UUID là bí mật hoặc bằng chứng sở hữu. Một identity đã thuộc A không được dùng để gán lịch sử sang B.
6. Logout xóa proof cookie; client phải quay vòng anonymousId/sessionId và xác nhận lại theo lựa chọn consent khi bắt đầu danh tính mới. Điều này tránh gộp hành vi sau logout vào người dùng trước trên máy dùng chung.

Batch authenticated dùng userId từ SecurityContext, client userId bị bỏ qua. Guest event luôn có userId null; batch cuối Beacon không có Bearer vẫn là guest. Cookie proof không thay thế JWT. Event guest đến sau lần login merge có thể đợi lần merge tiếp theo; không tự nhận userId chỉ từ cookie.

Server publisher dùng consent tài khoản và anonymousId/sessionId cuối đã được xác minh; nếu dịch vụ được gọi trong HTTP thì bổ sung path/referrer/User-Agent đã làm sạch, còn xử lý không có request ghi metadata server. Đây chưa phải đảm bảo attribution chính xác cho nhiều thiết bị cùng hoạt động; khi tích hợp SDK/đa instance cần mang correlation session của từng thao tác nghiệp vụ rõ hơn. userId của event server do service tin cậy xác định, không từ body tracking.

## API thu thập và giới hạn

POST /api/track/events, JSON wrapper {events:[...]}. Mỗi lô 1–50 event, cùng anonymousId; tổng body tối đa 64 KiB kể cả request không khai Content-Length. Mặc định 60 request/phút/IP cho /api/track/*, cấu hình TRACKING_REQUESTS_PER_MINUTE; 429 có Retry-After, counter Caffeine có giới hạn kích thước. Không tin X-Forwarded-For khi chưa có proxy tin cậy.

Các loại: PAGE_VIEW, PRODUCT_VIEW, PRODUCT_DWELL, SEARCH, FILTER, ADD_TO_CART, REMOVE_FROM_CART, WISHLIST, CHECKOUT_START, PURCHASE, RECO_IMPRESSION, RECO_CLICK, CHAT_QUESTION, CONSULTATION_SUBMIT. Client không được tự POST ADD/REMOVE/CHECKOUT/PURCHASE/CHAT_QUESTION/CONSULTATION_SUBMIT để tránh giả nghiệp vụ. Source: home/search/reco:home/reco:product/chat; device mobile/desktop.

DTO kiểm UUID, enum, độ dài, quantity/dwellMs/giá không âm. Timestamp mặc định server now; timestamp client chỉ trong 180 ngày qua và không quá 5 phút tương lai. SQL làm giàu theo productId, bỏ giá/hãng/danh mục/loại giả do client khai; sản phẩm client theo dõi phải ACTIVE. Nếu không có productId thì category/brand được xác minh. eventId UUID tùy chọn nhưng SDK nên luôn gửi để retry cùng ID không nhân bản. Lô có thể ghi từng phần khi DB lỗi; giữ eventId khi retry. Không nhận JSON/Map làm query Mongo.

Không lưu email/SĐT thành trường event. Keyword và User-Agent giới hạn độ dài, che các mẫu email/SĐT phổ biến; URL bỏ query/fragment trước khi lưu. Đây là giảm thiểu dữ liệu, không phải DLP nhận diện mọi PII tùy ý: client vẫn phải không gửi thông tin liên hệ/tên riêng trong analytics. CHAT_QUESTION chỉ metadata hành vi, không chép prompt; consultation không chép tên/SĐT/note vào event.

Giao diện hiện tại dùng JavaScript thuần tại `backend/src/main/resources/static/js/shop.js`: chỉ enqueue sau consent, flush mỗi 10 giây hoặc 10 event, tối đa 50/lô và hàng đợi 200. Guest dùng Beacon; session đăng nhập dùng fetch keepalive kèm CSRF. Không lưu access token trong localStorage.

## Hồ sơ sở thích

`score = Σ weight(eventType) × exp(-ln(2) × ageDays / 14)`.

application.properties chứa weights, không hard-code trong calculator: PRODUCT_VIEW=1, SEARCH=1.5, RECO_CLICK=2, ADD_TO_CART=4, PURCHASE=6, REMOVE_FROM_CART=-1. Loại khác 0. Mỗi event đóng góp một trọng số, không tự nhân quantity. Điểm có thể âm và được giữ để xếp hạng xử lý ở giai đoạn recommendation.

ProfileCalculator tính riêng category/brand/type; topKeywords từ SEARCH, 20 productId phân biệt gần nhất có đóng góp dương. priceRange ước lượng mean có trọng số theo thời gian từ VIEW/PURCHASE và khoảng mean±20%, không là hạn mức tài chính. computedAt giữ thời điểm xây. ProfileBuilder đọc Mongo cursor theo userId/ts, không nạp toàn bộ user_events toàn hệ thống vào Java.

ProfileScheduler mặc định 5 phút, chỉ chọn tracking_states consent=true/dirty=true, tối đa 100 user mỗi đợt. Build từ các event còn trong 180 ngày, thành công mới bỏ dirty; một user lỗi không chặn user khác. PURCHASE build ngay sau khi event được lưu; login merge cũng build. readDecayed giảm các scores theo thời gian kể cả chưa có event mới để không đóng băng điểm; trả empty khi opt-out hoặc profile quá cửa sổ lưu giữ. Không áp decay lần nữa cho dữ liệu đã đi qua readDecayed. TopKeywords/recent IDs là snapshot; consumer recommendation cần làm mới khi dữ liệu hết cửa sổ, chưa có endpoint gợi ý ở bước này.

TrackingLock phối hợp ghi/build/xóa trong **một instance** để tác vụ đang chạy không dựng lại profile vừa xóa. Chưa có lease/coordination phân tán, không tuyên bố hỗ trợ nhiều writer instances. Scheduler/batch và các update nhiều document không nguyên tử chung; chưa có outbox bền vững.

## Xóa dữ liệu

DELETE /api/me/tracking cho mọi user đã xác thực, không có userId đích. Ghi opt-out trước, xóa user_events của principal và event guest liên quan identity đã xác minh, xóa user_profiles/identities tương ứng; giữ một tracking_states tối thiểu để nhớ từ chối, dirty=false. Không xóa dữ liệu user khác. Builder cùng instance không được khôi phục dữ liệu cũ. Muốn xóa guest chưa đăng nhập chưa có API riêng; guest có thể rút consent, TTL xóa lịch sử, hoặc login với proof rồi xóa dữ liệu của mình.

## Thống kê ADMIN bằng pipeline

Analytics hiện xem qua trang `/admin/analytics`, chỉ ADMIN; controller MVC gọi TrackingAnalyticsService trực tiếp. REST analytics cũ đã bỏ.

| Endpoint | Định nghĩa |
| --- | --- |
| /top-products | PRODUCT_VIEW, group productId, count/sort/limit; trả productId/views |
| /top-keywords | SEARCH keyword không rỗng, group từ khóa đã chuẩn hóa |
| /funnel | Theo owner+session, sort ts/_id, reduce các bước VIEW→ADD→CHECKOUT→PURCHASE theo thứ tự; số phiên đạt từng bước |
| /recommendation-ctr | RECO_CLICK / RECO_IMPRESSION, mẫu số 0 trả 0, kèm số đếm |
| /sessions | Owner+session phân biệt theo ngày Asia/Ho_Chi_Minh |

Mọi group/sort/count/reduce ở Mongo, không kéo events về Java để đếm. Funnel là theo phiên, không phải attribution theo sản phẩm hoặc doanh thu. Session thiếu bị loại khỏi funnel/phiên. Bị thiếu consent/Beacon/mất event thì số liệu chỉ mô tả hành vi quan sát được. SessionId do SDK quay vòng sau 30 phút không hoạt động ở giai đoạn frontend.

## Seed dev và Postman

SEED_DEMO_TRACKING=true chỉ có tác dụng ở dev và khi user_events rỗng. Seeder sinh 322 event hư cấu trong 56 phiên/7 ngày: view=56, add=28, checkout=21, purchase=14; impression=56/click=35 nên CTR=0.625 nếu chỉ xét seed. Không giả vờ đây là đơn hàng/thanh toán thật. Nếu customer1 đã tồn tại thì 4 nhóm phiên/ngày thuộc customer1 và profile được xây ngay; không tự tạo user vượt cờ SEED_DEMO_USERS.

Để demo customer1 từ DB dev mới: bật SEED_DEMO_USERS=true với DEMO_USERS_PASSWORD do bạn điền, và SEED_DEMO_TRACKING=true trước lần seed. Nếu không có customer1, vẫn seed analytics guest nhưng không có profile customer1; không tự xóa collection đã có để ép seed lại. Production không chạy seeder này.

Ứng dụng dùng Supabase/Atlas cấu hình trong .env, cổng mặc định 8080. Xem [tracking-api.http](tracking-api.http). Trong Postman, bật cookie jar, gửi consent trước; sau đó gửi PRODUCT_VIEW/SEARCH, kiểm Mongo rồi login với anonymousId và cookie cũ. Không có cookie proof thì cố ý không merge.

Kiểm tra index, thay ID bằng ID customer1 thực tế:

```javascript
db.user_events.find({userId: CUSTOMER1_ID, ts: {$gte: new Date(Date.now()-180*86400000)}})
  .sort({ts:1}).explain("queryPlanner")
```

Test tích hợp kiểm tra **winningPlan** có IXSCAN và indexName userId_1_ts_1, không dùng hint và không chỉ tìm index trong rejectedPlans. Kiểm tra TTL bằng listIndexes; không đợi đủ 180 ngày để tuyên bố test xóa đã chạy.

Nguồn chính thức: [Mongo TTL](https://www.mongodb.com/docs/manual/core/index-ttl/), [Mongo reduce](https://www.mongodb.com/docs/manual/reference/operator/aggregation/reduce/), [Spring scheduling](https://docs.spring.io/spring-framework/reference/integration/scheduling.html).

## Tích hợp Thymeleaf

UUID anonymousId trong localStorage, sessionId trong sessionStorage. Consent gọi `/api/track/consent` với header X-Requested-With: MotoShop. Sau đăng nhập, `/api/track/link` yêu cầu principal đã xác thực, proof cookie và CSRF để gộp danh tính; không nhận userId tùy ý từ client. PRODUCT_VIEW có dwellMs và colorCode, RECO_IMPRESSION dùng IntersectionObserver >=50%, SEARCH/FILTER và RECO_CLICK có source. Mở chat ghi PAGE_VIEW source=chat; CHAT_QUESTION do server phát. Sự kiện giỏ/checkout/purchase vẫn do service phát. Tắt consent xóa queue và cập nhật preference server. Lượt gửi đang bay trước khi bấm tắt có thể đã được nhận; không thể thu hồi mạng đã gửi.

Kiểm thử browser chat/tracking khi chuyển đổi dùng endpoint giả; chưa chứng minh gộp sự kiện hay thay đổi gợi ý với dữ liệu cloud thật trong lượt chuyển đổi. Xem thymeleaf-migration.md.
