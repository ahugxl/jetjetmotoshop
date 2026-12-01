# Chatbot MotoShop — Giai đoạn 6

## Luồng xử lý

```mermaid
sequenceDiagram
    participant SPA
    participant API as ChatController
    participant Mongo
    participant Chat as ChatClient
    participant Vector as PgVectorStore
    participant Tool as Tools / SQL + Mongo
    SPA->>API: POST /api/chat + Bearer hoặc anonymousId + cookie proof
    API->>Mongo: Kiểm tra owner, giữ lượt trả lời nguyên tử
    API->>Chat: PromptTemplate + memory + ToolContext server
    Chat->>Mongo: Đọc memory (cửa sổ 20 tin)
    Chat->>Vector: similaritySearch topK=5, type/status filter
    Chat->>Tool: Tool calling có giới hạn, chỉ đọc
    Tool-->>Chat: Giá/tồn kho SQL, thông số Mongo
    Chat-->>SPA: SSE meta → delta → products/sources → done
    Chat->>Mongo: Memory, ai_audit_log TTL 30 ngày
```

Giữ nguyên Spring AI BOM 2.0.3. Đã đối chiếu API với source JAR đúng phiên bản và tài liệu chính thức [ChatClient](https://docs.spring.io/spring-ai/reference/2.0/api/chatclient.html), [Tool calling](https://docs.spring.io/spring-ai/reference/2.0/api/tools.html), [Memory](https://docs.spring.io/spring-ai/reference/2.0/api/chat-memory.html). Trang docs /2.0 hiện vẫn hiển thị nhãn RC; compile/test dùng artifact 2.0.3, không trộn nhánh 2.1.

ChatClient dựng cho từng lượt. Thứ tự advisor: Mongo MessageChatMemory (-200), ToolCallingAdvisor (-150), giới hạn vòng model (-100), RagAdvisor (-50). Khai báo ToolCallingAdvisor tường minh để chọn thứ tự, không tạo vòng thực thi tool thứ hai. RagAdvisor dùng API BaseAdvisor để bọc dữ liệu tham khảo thành JSON có nhãn không đáng tin về chỉ dẫn và ghi nguồn; metadata lọc ARTICLE/FAQ/POLICY/PRODUCT và ACTIVE. Không persist system prompt hoặc RAG context vào Mongo memory.

## API và giao thức

- POST `/api/chat`: JSON `{ "message": "xe tay ga dưới 40 triệu", "anonymousId": "UUID" }`. Có thể gửi `conversationId` từ sự kiện meta để tiếp tục. Người đăng nhập gửi Bearer, không cần anonymousId.
- GET `/api/chat/history?anonymousId=UUID&conversationId=UUID&page=0&size=20`: danh sách hội thoại, chỉ tin USER/ASSISTANT công khai. Giới hạn size 50. Đây là memory gần nhất tối đa 20 tin, không phải bản lưu toàn bộ lịch sử vô hạn.
- DELETE `/api/chat/{conversationId}?anonymousId=UUID`: xóa memory thuộc chủ hiện tại; đang trả lời trả409.

Guest lần đầu nhận cookie `MOTOSHOP_CHAT` HttpOnly, SameSite=Strict, Secure theo cấu hình prod. Mongo chỉ lưu SHA-256 proof. UUID đơn lẻ không đủ đọc/xóa/tiếp tục hội thoại. Client phải giữ cả anonymousId và cookie; dùng fetch credentials/include khi khác origin được CORS cho phép. User đăng nhập được gắn `user:{SQL id}`; guest và user không tự động gộp lịch sử khi login. Không tạo conversationId theo giá trị client cho hội thoại mới. Hội thoại hết hạn trả404 dù Mongo TTL chưa dọn kịp.

SSE dùng JSON từng event, mỗi event có dòng trống kết thúc:

```text
event:meta
data:{"conversationId":"UUID"}

event:delta
data:{"text":"Nội dung tăng dần"}

event:products
data:{"productIds":[1,2]}

event:sources
data:{"sources":["Bảo hành (bao-hanh)"]}

event:done
data:{"conversationId":"UUID"}
```

Đọc bằng fetch + ReadableStream, ghép các delta và parse theo ranh giới dòng trống, không giả định chunk mạng trùng event. products dùng ID server ghi nhận khi tool chạy, không lấy ID tùy ý từ văn bản model. Khi lỗi giữa stream: event error/code CHAT_FAILED, HTTP có thể đã200; không gửi exception/provider URL/key. Hủy fetch giải phóng lượt và hoàn lại memory trước lượt. Dùng `.stream().content()` trực tiếp; nội dung phát theo chunk provider, không chờ gom cả câu trả lời. Source/product events xuất cuối lượt.

## Tools và giới hạn

ProductTools: searchProducts (tìm tên/SKU bằng SQL trước, bổ sung ứng viên similaritySearch, giá/tồn kho SQL hiện tại), getProductDetail, compareProducts (2–4 ID), checkStock. OrderTools.getMyOrders chỉ đăng ký cho CUSTOMER; principal/username lấy từ server qua ToolContext, không có tham số username trong schema/prompt. Tool đọc đơn nạp lại tài khoản/role, kiểm tra enabled, cài SecurityContext cho luồng worker rồi khôi phục. Service đơn vẫn chống IDOR. SELLER/ADMIN không dùng tool khách hàng theo ma trận.

Mặc định 10 câu/phút/user hoặc IP guest (`CHAT_REQUESTS_PER_MINUTE`), tối đa1000 ký tự, tối đa5 tool (`CHAT_MAX_TOOL_CALLS`), số vòng model tối đa6, thời gian toàn lượt120s, output tối đa24000 ký tự. Caffeine rate limit theo một instance; không tuyên bố giới hạn phân tán. Mongo atomic findAndModify chặn hai lượt cùng conversation, lease150s phòng process chết. Không dùng transaction Mongo.

Chặn mẫu lộ prompt/phá hướng dẫn, từ chối câu ngoài phạm vi rõ ràng, hướng guest hỏi đơn sang đăng nhập. Prompt yêu cầu giá/tồn kho từ tool SQL, không dùng giá trong vector hoặc memory. Nếu câu hỏi giá/tồn kho mà chưa gọi tool thì trả thông báo chưa xác minh. Các lớp prompt, nhãn RAG, whitelist tool và lọc output là giảm rủi ro; không chứng minh chống mọi prompt injection hoặc mọi ảo giác. Trong chế độ streaming, phần đã phát không thể thu hồi khi phát hiện lỗi ở chunk sau. Cần chạy bộ eval thủ công với provider thực trước sử dụng rộng rãi.

## Lưu trữ, tracking và quan sát

`chat_conversations`: owner + updatedAt index, expiresAt TTL30ngày, messages bao gồm tool linkage. `chat_guests`: hash proof + expiresAt TTL30ngày. `ai_audit_log`: conversationId, danh sách tool, latencyMs, outcome, ts, expiresAt TTL30ngày; index conversationId/ts. Không lưu prompt/raw response/email/SĐT trong audit. Memory phục vụ hội thoại có thể chứa nội dung người dùng chủ động nhập, được xóa qua endpoint; không đưa secret vào chat.

Metric: `motoshop.ai.chat.duration`, `motoshop.ai.chat.requests`, `motoshop.ai.tools`, `motoshop.ai.errors`. Không dùng conversationId/username làm metric tag. Actuator chỉ expose health như cấu hình bảo mật hiện tại; metric vẫn có trong MeterRegistry. CHAT_QUESTION được ghi phía server qua MongoTrackingPublisher, tuân consent; không ghi nội dung câu hỏi vào tracking.

## Chạy

Profile `dev,gemini` bật Gemini chat/embedding, key lấy từ GEMINI_API_KEY, tên chat model giữ theo GEMINI_CHAT_MODEL. Gemini là provider duy nhất; dev không thêm profile gemini thì mặc định tắt AI. Model chưa bật trả 503 cho câu cần LLM; guard từ chối đơn giản vẫn hoạt động. Cấu hình ở application.properties và application-gemini.properties; xem configuration.md và vector-search.md về số chiều.

Không triển khai tool tạo/xác nhận đơn trong giai đoạn này. Không áp schema/index hoặc seed lên Supabase/Atlas ở lượt này.
