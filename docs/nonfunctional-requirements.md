# Yêu cầu phi chức năng và tiêu chí nghiệm thu

Trạng thái: đặc tả nghiệm thu, chưa phải kết quả kiểm thử. Các cấu hình và lệnh bên dưới là mục tiêu triển khai.

## Bảo mật

- Không commit secret hoặc API key; cung cấp `.env.example` chỉ có tên biến và giá trị giữ chỗ. Git ignore file môi trường thực, không đưa mật khẩu thật vào README/log/test snapshot. Kiểm tra cả cấu hình scaffold cũ trước bàn giao.
- Validate DTO bằng @Valid, ràng buộc độ dài/khoảng giá/số lượng, giới hạn batch/body/file và page size. Không bind entity trực tiếp từ JSON, không nhận role/owner userId từ client cho các thao tác riêng tư.
- SQL dùng truy vấn tham số hóa. Mongo dùng DTO có kiểu và Criteria/aggregation do server dựng; không nhận Map/JSON thô hoặc toán tử tùy ý làm filter. Sort/filter phải thuộc danh sách cho phép; metadata vector filter dùng builder, không nối input thành biểu thức.
- Thiết lập header bảo mật phù hợp API và frontend, kiểm tra trên response thực tế. CSP cho SPA cần tương thích script/font/image thực sự dùng; không vô tình vô hiệu bảo vệ bằng wildcard/unsafe-inline rộng. HSTS áp dụng HTTPS production, không ép HTTPS cho dev local.
- React hiển thị text được escape; nội dung bài viết/Markdown/rich text phải sanitize nếu render HTML, không dùng dangerouslySetInnerHTML với dữ liệu chưa xử lý. Lọc URL nguy hiểm trong link/ảnh; review không thực thi script.
- Upload chỉ ảnh trong danh sách định dạng cho phép; kiểm tra chữ ký nội dung và khả năng giải mã, không chỉ extension/Content-Type. Giới hạn dung lượng/kích thước pixel, tên file do server tạo, kiểm tra quyền và vị trí lưu, không cho path traversal. Mặc định không nhận SVG/HTML chưa sanitize.
- JWT, refresh rotation, CORS/CSRF, IDOR và rate limit theo [thiết kế Security](security-design.md); bảo vệ tools và conversation ownership theo [thiết kế chatbot](chatbot-design.md).

## Hiệu năng và tính đúng

- Phân trang mọi danh sách có khả năng tăng: sản phẩm, đơn, review, bài viết, user, tư vấn, audit và lịch sử hội thoại nếu có API. Endpoint top-N/recommendation có limit tối đa; snapshot giỏ và kết quả tool có giới hạn số dòng. Không trả unbounded findAll cho API.
- Mongo có index và TTL theo [phân bổ dữ liệu](reference-and-data-design.md) và [tracking](tracking-design.md); trường sự kiện dùng eventType. Kiểm tra index thực sự tồn tại trong DB, không chỉ annotation trong source.
- `spring.jpa.open-in-view=false`. Dùng EntityGraph/DTO projection hoặc fetch phù hợp để tránh N+1, ánh xạ DTO trong transaction. Không fetch join collection với phân trang làm sai số dòng; kiểm tra SQL thực tế cho các danh sách quan trọng.
- Cache nhẹ Caffeine cho brand/category, TTL và kích thước tối đa cấu hình được; cập nhật/xóa làm hết hiệu lực cache liên quan. Không cache giá/tồn kho như nguồn quyết định giao dịch, không cache dữ liệu riêng theo khóa thiếu user.
- Đặt hàng/trừ kho trong một transaction SQL, chống mua đồng thời bằng thao tác nguyên tử hoặc optimistic locking đúng thiết kế. Trừ kho thất bại phải rollback cả đơn và các dòng đã xử lý trước.
- Không tự tuyên bố SLA hoặc benchmark khi chưa đo. Khi đo cần ghi dữ liệu, môi trường, tải và phương pháp; ghi rõ bottleneck provider AI khác thời gian API thường.

## Hợp đồng lỗi

Một định dạng chung:

```json
{
  "timestamp": "2026-11-22T10:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Dữ liệu không hợp lệ",
  "path": "/api/example",
  "fieldErrors": [
    { "field": "quantity", "message": "Số lượng phải lớn hơn 0" }
  ]
}
```

Timestamp là thời điểm UTC dạng ISO-8601; status khớp HTTP status; error là nhãn trạng thái; message tiếng Việt an toàn; fieldErrors luôn là mảng (rỗng khi không có lỗi trường), không chứa rejectedValue nhạy cảm. Controller advice và security handlers dùng chung hợp đồng. Xử lý body sai JSON, validation, không tìm thấy, xung đột, 401, 403, 429 và lỗi nội bộ; không lộ SQL/stack trace/secret. Lỗi 500 chỉ log nội bộ đã che dữ liệu.

Sau khi SSE đã bắt đầu, dùng event error chứa payload an toàn theo hợp đồng stream, không đổi HTTP status hay giả vờ trả JSON response thông thường. Frontend hiển thị lỗi trường ở form và thông báo chung có retry khi phù hợp.

## Kế hoạch kiểm thử

| Nhóm | Ca bắt buộc và bằng chứng |
| --- | --- |
| Order service | Giá từ SQL, unit_price/name snapshot, quyền sở hữu, thiếu hàng rollback toàn bộ, không dùng giá client, trạng thái hủy hợp lệ |
| Cạnh tranh tồn kho | Hai transaction/luồng độc lập đồng bộ thời điểm bắt đầu mua cùng sản phẩm stock=1 trên PostgreSQL thật; đúng một thành công, stock=0, chỉ một đơn thành công, không có đơn/dòng mồ côi |
| Profile | Half-life 14 ngày, trọng số từ cấu hình, REMOVE_FROM_CART âm, chỉ xử lý checkpoint phù hợp, consent, dữ liệu mới trong lúc tổng hợp, recentProductIds tối đa 20 |
| Recommendation | Chuẩn hóa điểm, trọng số, lọc SQL, xe đã mua, phụ kiện tương thích, đa dạng hãng, cold start, metadata giá cũ và provider lỗi |
| Security | spring-security-test: mọi dòng ma trận mục 6 có test thành công và test từ chối phù hợp; quyền HTTP và service, IDOR, khóa user, refresh rotation, rate limit và CSRF header |
| Chat | ChatModel giả cho CI, không gọi LLM thật; tools theo role, ToolContext, bộ đếm tool, memory Mongo, mất context khi stream, lỗi/cancel; đánh giá thủ công riêng trong chatbot-eval.md |
| Integration | Supabase/Atlas opt-in qua TEST_* với namespace motoshop_test_, Flyway, index/TTL, repository scanning và hành vi lỗi giữa DB |
| Frontend | MockMvc render Thymeleaf và browser flows; session/CSRF, SSE, quyền, consent theo thymeleaf-migration.md |

Diễn giải test ma trận: không ép 401/403 cho endpoint công khai vốn cho tất cả role; mỗi dòng có ít nhất một test 200 (hoặc mã thành công đúng như 201/204). Dòng được bảo vệ có test guest 401 và role không đủ quyền 403; thêm service test để không chỉ dựa HTTP matcher. Dòng auth kiểm tra thông tin/token hợp lệ và sai thay vì cấm người dùng có tài khoản refresh.

Test cạnh tranh phải dùng connection/transaction riêng, không dùng một test transaction bao quanh hai thread hoặc mock repository để kết luận chống oversell. Kiểm tra DB sau khi cả hai transaction kết thúc; không chỉ đếm HTTP response. Tiếp tục kiểm tra hoàn kho/hủy lặp ở giai đoạn order.

Test tích hợp chỉ chạy khi có TEST_* hợp lệ; thiếu thì SKIPPED kèm lý do. Không dùng schema/database ứng dụng hoặc thay bằng DB giả để tuyên bố tích hợp đạt. TTL kiểm tra metadata index, không giả định xóa tức thời.

Sau patch cuối chạy lại formatter/build/lint/test liên quan, ghi command, kết quả và môi trường. Không dùng kết quả trước patch làm bằng chứng cho trạng thái cuối.

## Chạy hệ thống và README khi bàn giao

Cách chạy hiện tại: cấu hình Supabase/Atlas trong .env, cài JDK 21, vào backend và chạy Maven wrapper. Không dùng Docker, không có server React/Vite. Gemini là provider duy nhất; chọn dev,gemini hoặc prod,gemini nếu bật AI. Giá trị cấu hình nằm trong application*.properties; secret ở .env/môi trường. Công cụ browser test ở tools/web chỉ là tùy chọn cho kiểm thử.

README phải ghi phiên bản, cấu hình database/key, lệnh chạy, profile dev/prod/gemini, tài khoản seed opt-in, giới hạn quota/mô phỏng và các phần chưa kiểm chứng. Không khẳng định AI thật hoạt động từ test giả; không thay model hoặc số chiều embedding trong database đang dùng mà thiếu kế hoạch migration/reindex. Xem README, configuration.md và các biên bản kiểm chứng hiện tại.
