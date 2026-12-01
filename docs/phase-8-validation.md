> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Giai đoạn 8 — React mua hàng, tracking SDK, chat

Ngày kiểm chứng: 23/11/2026 (Asia/Saigon). Dùng Supabase PostgreSQL và MongoDB Atlas thật, không khởi động Docker. Người dùng đã cho phép migration/index và dữ liệu thử cloud trong phiên này.

## Đã triển khai

- Giỏ guest localStorage chỉ productId/quantity; giỏ CUSTOMER qua API. Login gửi anonymousId, flush tracking và gọi /cart/merge. Chỉ xóa số lượng đã gộp sau thành công; giữ giỏ nếu lỗi, lưu dấu lần merge chưa rõ kết quả để không tự gộp lặp sau reload. Staff không được mở chức năng mua CUSTOMER.
- Checkout phân biệt RETAIL/COD/BANKING và DEPOSIT xe/BANKING mô phỏng. Giỏ trộn phải tách đơn; backend tính giá/cọc. Giữ requestId và payload trong sessionStorage theo user khi lỗi mạng, retry cùng yêu cầu; hiển thị đơn/cọc/còn lại rõ ràng. Không chuyển tiền thật.
- /don-hang, /don-hang/:id: phân trang, chi tiết snapshot, xác nhận chuyển khoản mô phỏng, hủy NEW có dialog; review từ đơn DONE, lỗi/duplicate do backend quyết định.
- /ho-so và /tai-khoan dùng hồ sơ thật. Thêm PATCH /api/me + ProfileRequest đúng cấu trúc package; chỉ sửa fullName/phone/address của principal, không sửa role/enabled/email/password.
- Form /lien-he hiện có gọi /consultations cho TEST_RIDE/QUOTATION và nhận productId từ chi tiết.
- SDK: anonymousId, sessionId quay vòng sau 30 phút không hoạt động; queue tối đa 100, gửi mỗi 5 giây/20 event, batch tối đa 50, retry hữu hạn cùng eventId. Beacon giới hạn byte và không được diễn giải là xác nhận server đã lưu. Dwell chỉ tính thời gian visible, dừng/reset theo consent, giữ path sản phẩm ban đầu và flush trước Beacon khi rời trang.
- useTrackImpression: ít nhất 50% diện tích liên tục 1 giây, không tính tab ẩn, dedup theo lượt hiển thị. Gắn PAGE_VIEW/SEARCH/FILTER/PRODUCT_VIEW/DWELL/RECO_IMPRESSION/RECO_CLICK. Mở widget ghi PAGE_VIEW/source=chat; CHAT_QUESTION vẫn chỉ do server phát. Không gửi event nghiệp vụ giả từ client.
- Banner consent gửi header xác nhận đúng hợp đồng; rút consent dừng client ngay cả khi API tạm lỗi. Logout quay vòng identity/session, xóa queue và hiện lại banner.
- Widget fetch + ReadableStream: UTF-8 tăng dần, parse frame SSE nhiều chunk, single refresh/retry khi 401 trước stream, không tự gửi lại lượt đã bắt đầu; hủy/timeout/lỗi/429, lịch sử riêng chủ, hội thoại mới. Text React escape, không render HTML của model. Thẻ dùng ID từ event products rồi đọc tên/giá hiện tại qua API. Lịch sử backend hiện chỉ chứa text của cửa sổ 20 tin; không lưu lại các thẻ trong lịch sử.

## Cloud và smoke thật

- Flyway V1–V5 success=true; vector_store 768 chiều. Không drop/reset hoặc thay không gian vector cũ. Mongo index/TTL đã áp qua startup.
- Backend port 8088, dev,gemini; health UP. VECTOR_INDEX_ON_STARTUP=false nên không tự reindex toàn catalog hoặc khẳng định chất lượng RAG cloud đã nghiệm thu. Chat/embedding dùng cấu hình Gemini hiện hữu.
- Script API thật: guest accepted=3; login gộp lịch sử; đối chiếu Atlas guest history còn 0, linkedEvents=14, profile tồn tại. Gợi ý trước [11,12,13,14], sau [2,10,18,11]. Đây là kết quả quan sát trên dữ liệu demo, có cả tác động popularity/profile; không chứng minh mức cải thiện chất lượng hay tách riêng nhân quả cá nhân hóa.
- Đơn COD #1 tạo/retry cùng ID/hủy thành công; đơn BANKING #2 trả PAID; đơn DEPOSIT #3 tổng 29.000.000đ, cọc 5.800.000đ, hủy thành công. Hai form tư vấn gửi thành công.
- Opt-out backend accepted=0/ignored=1. Hồ sơ PATCH thành công. Refresh cookie trả access token mới.
- Review #21 tạo 201, hiển thị public, gửi trùng 409. Riêng điều kiện DONE dùng fixture: chỉ đơn mới có note PHASE8_TEST_ONLY và đúng owner được nâng PAID→DONE bằng SQL để kiểm thử review; không phải nghiệm thu luồng nhân viên giao hàng.
- Chat Gemini thật qua SSE: HTTP200, meta → 8 delta → products [1] → done, 33.5 giây. Request đọc history ngay sau đó 401 vì TTL test30 giây; login/refresh lại đọc được200. Không coi 401 đầu là history PASS.

## Kiểm thử tự động

- Frontend: npm run build và npm run lint exit0; npm test: 24/24 test, 6 file. Bao gồm hàng đợi/consent, merge an toàn, parser UTF-8/frame, 401/429/không replay stream dở, dwell/visibility/impression.
- Backend: mvnw.cmd -q -Dmaven.repo.local=../.cache/maven-repository test exit0; 92 ca, 0 failures/errors, 76 skipped, 16 thực thi đạt. Testcontainers bị skipped vì không có Docker; cloud smoke không thay thế toàn bộ bộ integration này. Hai test mới kiểm profile principal/quyền trường và policy PATCH.
- Playwright Chrome headless chạy từ terminal: desktop guest→xem hàng→đăng ký/login→merge→checkout COD→hủy→profile→reload giữ phiên; chờ token30giây hết hạn rồi PATCH tự refresh. Mobile live chat có thẻ Honda Vision, lịch sử, hội thoại mới; từ chối consent rồi xem/tìm hàng không phát request /track/events. Không có pageerror JavaScript ở hai luồng.
- Lượt chạy live ban đầu đạt cả hai bài (desktop52.0s, mobile58.8s). Lượt mobile bổ sung sau đó gặp Gemini429 do hết quota ngày, không có thẻ; đã dừng gọi model thật. Bộ E2E mặc định hiện replay SSE/history cho bài mobile để kiểm UI lặp lại, thẻ vẫn đọc API sản phẩm thật; bật E2E_LIVE_CHAT=1 mới gọi Gemini. Không diễn giải kết quả replay thành model live PASS. Ảnh live trước khi hết quota được giữ riêng ở phase8-chat-mobile-live.png.
- Bộ E2E cuối: 2/2 PASS (desktop54.8s, mobile UI replay10.4s). Đọc Atlas sau lượt desktop cuối: 19 event mang userId thử, 3 PRODUCT_VIEW, 1 PRODUCT_DWELL, 4 RECO_IMPRESSION, 1 RECO_CLICK; profile có brandScores. Các con số là snapshot dữ liệu thử, không phải benchmark.
- Kiểm tra HTTP cuối: /actuator/health=200/UP; /v3/api-docs=200, 54 operations. Đây là backend sau bổ sung PATCH /api/me; không khẳng định số endpoint trước refactor từ kiểm tra tĩnh.
- Các lỗi mạng HTTP401 dự kiến của guest refresh/token expiry được xử lý; không tuyên bố console tuyệt đối không có dòng lỗi network. Một test ban đầu chuyển trang ngay khi consent còn đang gửi đã bị sửa để đợi consent hoàn tất. Prompt test chat ban đầu thiếu từ khóa miền bị guard từ chối đúng chính sách, không được tính là chat có thẻ đạt.

## Bằng chứng và giới hạn

Log/snapshot local ignored: .cache/phase8-cloud-api.json, phase8-database-proof.txt, phase8-browser-database-proof.txt, phase8-live-chat.json, phase8-review-history.json, phase8-backend-tests.log, phase8-playwright.json và trace Playwright. Tài khoản/đơn/review/tư vấn thử có nhãn PHASE8/phase8_; không dùng dữ liệu thật của khách. Credential thử chỉ trong .cache, không đưa vào source hoặc tài liệu.

Ảnh: [desktop đơn hàng](screenshots/phase8-orders-desktop.png), [mobile UI replay](screenshots/phase8-chat-mobile.png), [mobile live thành công trước khi hết quota](screenshots/phase8-chat-mobile-live.png). Mobile được giả lập viewport390×844, desktop1440×1000; không phải kiểm chứng điện thoại vật lý.

Môi trường hiện Node22.12.0 thấp hơn engines>=22.13.0 nên npm báo EBADENGINE; build/lint/test vẫn thực thi đạt. Nên dùng Node>=22.13.0 khi chạy lại. Cảnh báo annotation Zod ở build không làm build thất bại. AI phụ thuộc quota/độ trễ nhà cung cấp; chưa hoàn tất bộ20ca đánh giá chất lượng chatbot Giai đoạn6. Payment hoàn toàn mô phỏng; chưa có đảm bảo outbox/distributed tracking hoặc merge giỏ idempotent phía server.

## Chạy lại

1. JDK21. Trong backend đặt SPRING_PROFILES_ACTIVE=dev,gemini, EMBEDDING_DIMENSIONS=768, SERVER_PORT=8088, VECTOR_INDEX_ON_STARTUP=false rồi chạy mvnw.cmd spring-boot:run. Credential lấy ../.env; không bật seed user. Cấu hình access TTL mặc định code là30phút; lượt nghiệm thu riêng đặt30giây để kiểm refresh.
2. Trong frontend đặt API_PROXY_TARGET=http://127.0.0.1:8088 rồi chạy node node_modules/vite/bin/vite.js --host 127.0.0.1 --port 5178.
3. npm run build; npm run lint; npm test. Khi chủ đích kiểm thử có ghi dữ liệu demo lên backend đang chạy: npm run test:e2e (cần Chrome đã cài). E2E tự tạo tài khoản có nhãn phase8_, không cần password cloud trong test. Model thật có thể dùng quota.
