> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Giai đoạn 6 — triển khai và kiểm chứng

Ngày kiểm tra: 22/11/2026. Backend Boot4.0.10 / Spring AI2.0.3 / Java21. Không chuyển nhánh phiên bản, không có tool tạo/xác nhận đơn.

## Tự động

Chạy Maven wrapper với Java21 và Testcontainers PostgreSQL pgvector16 + Mongo7 standalone; CI không gọi LLM thật. Kết quả cuối: **103 test, 0 failure, 0 error, 0 skip**, BUILD SUCCESS (log local gitignored `.cache/phase6-regression-final2.log`).

| Suite | Số test |
| --- | ---: |
| ChatIntegrationTest | 11 |
| VectorIntegrationTest | 6 |
| ProductFacadeTest | 4 |
| ContextStartupTest | 11 |
| RecommendationRankerTest | 3 |
| SalesIntegrationTest | 16 |
| DemoUserSeederTest | 3 |
| SecurityIntegrationTest | 30 |
| ProfileCalculatorTest | 4 |
| TrackingIntegrationTest | 15 |

ChatModel giả phát tool call thật qua ToolCallingAdvisor, không mock ProductTools/OrderTools. Test tìm kiếm ghép dữ liệu SQL (giá demo29000000), compare đọc specs Mongo, customer getMyOrders và danh tính server, guest không có order tool, nguồn RAG có nhãn dữ liệu không phải chỉ dẫn, memory theo ID và serialize tool linkage, guest cần cookie proof, userA không đọc/xóa hội thoại userB, guard chặn off-topic/injection, message quá1000, rate429, loop vượt budget trả SSE error. Fake model có ToolCallingChatOptions để chạy đúng vòng tool và kiểm tra tối đa một system message như Gemini. Thêm test giữ đúng Yamaha Janus trước ứng viên vector không đúng mẫu, cùng kiểm tra RAG context không được persist vào user memory. Test bảo mật hiện hữu quét toàn bộ controller mappings vẫn xanh.

## Gemini thực trên dữ liệu local

Backend `localhost:8084`, profile dev,gemini; DB/Mongo đều được override localhost với database riêng `motoshop_gemini_dev`, vector768 và catalog demo Giai đoạn5. Không dùng Supabase/Atlas cho lần chạy này. `/actuator/health` trả UP.

Lần đầu phát hiện Gemini yêu cầu duy nhất một system message. Đã sửa RagAdvisor: đưa JSON tham khảo vào user message, giữ system prompt riêng; thêm regression assertion vào fake model. Không persist RAG/System vào memory.

Lượt hỏi “Tôi cần xe tay ga dưới40triệu để đi làm” sau sửa nhận provider503 “model currently experiencing high demand” sau khoảng103s; API trả meta rồi error, không trả giá bịa. Câu so sánh tên tự nhiên tiếp theo gọi searchProducts nhiều lần rồi vượt budget5tool; không có câu trả lời hoàn tất. Sau đó đã bổ sung lexical candidates trước vector và đánh dấu filter không bắt buộc trong schema tool. Câu bảo hành hoàn tất sau57s, stream4delta + sources + done; trả đúng rằng bài `bai-viet-demo-2` chưa nêu thời hạn cụ thể (đã đối chiếu Article Mongo qua API), không bịa số tháng. Vì vậy **RAG chính sách đã kiểm chứng bằng Gemini thật; hai ca giá/so sánh tự nhiên chưa đạt ở lượt này**. Không tự chuyển model khi nhà cung cấp quá tải. Model cấu hình gemini-3.5-flash là alias, không khẳng định engine phục vụ cuối cùng.

## Phạm vi và giới hạn

- Code RAG/memory/tools/SSE/audit/tracking và API ownership đã triển khai; chưa triển khai React chat widget trong giai đoạn backend này.
- Bộ20ca đánh giá bằng người thật nằm trong chatbot-eval.md; test mô hình giả không thay cho đánh giá chất lượng model thực.
- Output stream theo chunk provider. Bộ lọc phát hiện một số mẫu rò prompt nhưng không thu hồi được chunk đã phát; prompt injection/ảo giác không được tuyên bố giải quyết tuyệt đối. Tool chỉ đọc, service vẫn kiểm tra quyền/IDOR.
- Rate limit dùng cache một instance; chưa có limiter phân tán. Cửa sổ20tin là memory gần nhất, không phải lịch sử vô hạn.
- Mongo index chat/memory/audit TTL30ngày; không dùng transaction Mongo. Chưa áp index/seed của Giai đoạn6 lên cloud.
- Metric Micrometer ghi trong registry, không mở thêm actuator nhạy cảm. Audit không ghi raw prompt/response, token usage chưa đo vì provider/mode khác nhau.
- `.env` nằm trong gitignore và không tracked. So giá trị secret thực trong .env với file không ignore không có hit; không phải chứng nhận audit toàn lịch sử Git.

Hướng dẫn đầy đủ: [chatbot.md](chatbot.md), request mẫu [chat-api.http](chat-api.http).

Mongo local xác nhận audit được lưu bền cho các lượt thành công/lỗi, danh sách tool thực đã gọi; index owner/updatedAt và expiresAt expireAfterSeconds=0 hiện diện. Evidence smoke local nằm trong .cache/phase6-live-smoke2.json (ignored).

## Kiểm tra cuối sau cải thiện tool

103/103 test xanh, không skip. Tool search kết hợp lexical SQL trước vector; filter type/brand/minPrice/maxPrice dùng ToolParam(required=false), không ép model bịa bộ lọc thiếu. Lượt Gemini có hướng dẫn tool rõ ràng tiếp theo nhận provider429 hết quota; cả hai câu giá/so sánh không hoàn tất. Không đổi model/credential và đã dừng server test local8084 để không tiếp tục gọi API. Evidence `.cache/phase6-live-tools.json`; không coi prompt có ID/tool chỉ dẫn là bằng chứng đạt các ca ngôn ngữ tự nhiên.

HTTP local còn xác nhận guard trả done cho guest hỏi đơn, ngoài chủ đề, yêu cầu lộ system prompt; history với proof200, thiếu proof403. Evidence `.cache/phase6-live-guard.json`. Test bổ sung cũng xác nhận Mongo memory chỉ lưu câu hỏi gốc, không chứa khối RAG tham khảo.

Google Java Format dry-run và git diff --check qua sau patch cuối. Không triển khai cloud. Lệnh chạy backend cần Java21 và profile/model tương ứng như chatbot.md; port8084 test đã dừng.
