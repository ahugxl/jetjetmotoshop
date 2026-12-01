# Cấu hình properties và Gemini - 26/11/2026

## Các file hiện tại

| File trong backend/src/main/resources | Vai trò |
|---|---|
| application.properties | Giá trị chung, Supabase/Atlas, Flyway, Security, tracking; AI tắt mặc định |
| application-dev.properties | Dev: pool 5, health chi tiết, migration dev và docs công khai |
| application-prod.properties | Cookie bảo mật cho auth và docs không công khai |
| application-gemini.properties | Provider duy nhất: Gemini chat + text embedding |

Đã xóa application.yml, application-dev.yml, application-prod.yml, application-gemini.yml sau chuyển đổi; xóa hoàn toàn application-ollama.yml và application-openai.yml. Không còn YAML cấu hình trong source. Hai dependency spring-ai-starter-model-ollama và spring-ai-starter-model-openai đã bỏ khỏi pom.xml. Thư viện Gemini/pgvector giữ nguyên phiên bản.

Cấu hình Java trong config/ vẫn giữ: properties chỉ chứa thông số, không thay lớp PersistenceConfig, VectorConfig hoặc converter. Các biến OpenAI/Ollama và selector CHAT_PROVIDER/EMBEDDING_PROVIDER không còn trong cấu hình mẫu/cách chạy. .env và .env.test không có key provider cũ cần xóa, nên không sửa các file chứa credential này.

## Chạy

Không bật AI: profile dev mặc định; chạy Maven wrapper từ backend. Khi bật Gemini, điền GEMINI_API_KEY trong .env hoặc môi trường và đặt SPRING_PROFILES_ACTIVE=dev,gemini (production: prod,gemini). Giữ GEMINI_CHAT_MODEL đang chọn. Gemini embedding dùng gemini-embedding-001, SEMANTIC_SIMILARITY, mặc định 768 chiều.

Các file properties vẫn đọc .env thông qua spring.config.import=optional:file:../.env[.properties]. Biến môi trường và tham số dòng lệnh vẫn có thể override cấu hình. Không ghi secret vào các file properties được commit.

Dev không chọn Gemini thì không tự gọi model local hay provider khác; app.vector.enabled mặc định false. Khi Gemini chưa bật, tìm kiếm có thể dùng keyword SQL và chat cần LLM trả lỗi chưa bật model. Profile gemini bật chat/embedding/vector như trước; nó cần key và có thể dùng quota khi thực sự khởi động hoặc gọi AI.

## Bảo toàn cấu hình

Trước khi sửa có chủ đích, đã dùng parser YAML chuyển bốn file còn giữ sang properties và kiểm tra map property giống nhau: 72/8/2/12 key tương ứng application/dev/prod/gemini. Bản đối chiếu ở .cache/properties-conversion-before/.

Thay đổi có chủ đích: bỏ selector/địa chỉ/model của provider đã xóa; dev kế thừa model none và vector disabled mặc định; Gemini chọn google-genai trực tiếp. Không thay giá trị số chiều của bốn profile còn giữ. Tất cả key spring.flyway.* của bốn profile giữ nguyên; không đổi SQL migration/checksum, schema hoặc dữ liệu cloud. Giá trị 1024 ngoài profile Gemini được giữ từ cấu hình nền/test cũ; nó không đại diện cho một provider local còn hoạt động. Khi dùng Gemini, profile ghi rõ 768 hoặc EMBEDDING_DIMENSIONS khớp database đã tạo.

Không được đổi số chiều/model của không gian vector đang dùng chỉ bằng chỉnh file properties rồi xóa/reindex tùy ý. Các chốt test namespace/migration vẫn giữ nguyên.

## Kết quả lệnh

- tools/test-backend.ps1 -UnitOnly thực thi Maven clean test: exit 0, 188 discovered, 106 executed/pass, 82 skipped, 0 failures, 0 errors.
- Log .cache/test-runs/20261126-224748-backend.log; summary tương ứng .summary.json.
- 4 test mới kiểm tra dev không chọn AI, binding trọng số tracking, prod giữ policy, Gemini selector/số chiều đồng bộ và classpath không có model provider đã bỏ. Các test này chỉ nạp cấu hình, không gọi AI hoặc database.
- Maven dependency:tree/build-classpath exit 0; không còn artifact provider đã bỏ, vẫn có Google GenAI chat/embedding. Bằng chứng .cache/gemini-only-dependencies.txt và .cache/gemini-only-classpath.txt.
- git diff --check: exit 0. Các biên bản phase cũ có nhắc provider cũ là lịch sử, không phải hướng dẫn chạy hiện tại.

82 integration cloud skip theo UnitOnly, chưa chạy ghi dữ liệu hoặc AI thật trong lượt này. Flyway vẫn là thành phần đang dùng, không bị xóa.

- Khởi động Spring Boot bằng classpath mới không có provider đã bỏ: thành công. Profile verification tắt Flyway/vector/lịch tracking và không có seed dev; health UP, GET / 200, GET /api/products?size=1 200 trên Supabase/Atlas. Log .cache/properties-server.log. Server kiểm tra dừng sau xác minh.
- Chưa gọi Gemini thật trong lượt này; test profile chỉ xác minh cấu hình/selector/số chiều. Không tuyên bố đã kiểm chứng quota hoặc chất lượng model.
