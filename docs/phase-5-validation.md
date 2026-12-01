> Cấu hình provider trong biên bản này là lịch sử. Bản hiện tại chỉ dùng Gemini và application*.properties; xem configuration.md.

> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Nghiệm thu Giai đoạn 5

Ngày 22/11/2026, Asia/Ho_Chi_Minh. Giữ Boot 4.0.10 / Spring AI 2.0.3 / Java 21. Chưa triển khai chatbot Giai đoạn 6 hoặc cập nhật Supabase/Atlas.

## Bộ test cuối

```powershell
cd backend
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=../.cache/maven-repository' test
```

**92 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS.** Log .cache/phase5-complete.log, surefire-reports gitignored.

| Bộ test | Số ca |
| --- | --- |
| VectorIntegrationTest | 6 |
| RecommendationRankerTest | 3 |
| ProductFacadeTest | 4 |
| ContextStartupTest | 11 |
| SalesIntegrationTest | 16 |
| DemoUserSeederTest | 3 |
| SecurityIntegrationTest | 30 |
| ProfileCalculatorTest | 4 |
| TrackingIntegrationTest | 15 |

VectorIntegrationTest dùng PgVectorStore thật + PostgreSQL pgvector/Mongo standalone Testcontainers với embedding fixture xác định. Kiểm paraphrase mũ/bảo vệ đầu thời tiết ẩm, xe tiết kiệm/sinh viên, metadata filter, SQL stock/current price (kể cả giá vector cũ cao hơn maxPrice), AFTER_COMMIT cập nhật cùng UUID không trùng, article reindex idempotent, cold start trending và hai profile khác nhau cho thứ tự khác. Ranker unit kiểm profile/ranking/filter/đa dạng hãng. Fixture chỉ kiểm pipeline, không được gọi là đo chất lượng model.

Test lúc đầu phát hiện selector Ollama/OpenAI khác Google text và Google connection auto-config tạo bean dù text model none. Đã tách Google connection theo profile và loại auto PgVectorStore để ứng dụng tự quản lý bean có điều kiện. Lỗi SecurityContext fixture sau @BeforeEach cũng đã sửa. Chỉ kết quả 92 test cuối dùng làm bằng chứng cho mã hiện tại.

## Gemini embedding thật trên local

Người dùng xác nhận đã thay key mới trong .env; không sử dụng lại key từng gửi trong chat. Tạo database mới **motoshop_gemini_dev** trên PostgreSQL Docker localhost và Mongo cùng tên, chạy profile dev,gemini port **8083**, output dimensions 768. Environment override toàn bộ datasource/Flyway/Mongo để không chạm cloud. Không seed tài khoản, tracking hoặc tạo giao dịch thử.

Flyway V1–V5 local chạy thành công. Provider thực: gemini-embedding-001, SEMANTIC_SIMILARITY. Startup output probe xác nhận 768 chiều; embeddingModel.dimensions() theo tên model có thể trả 3072 nên mã so output thực thay vì metadata thư viện. Bảng có **82 vector, min/max vector_dims=768**, 70 document PRODUCT + 12 article chunk. Query đếm nhóm productId có count>1 trả 0. pg_indexes xác nhận HNSW vector_cosine_ops và PK; RLS bật.

HTTP gọi Gemini thật qua semantic endpoint:

| Query | Kết quả liên quan quan sát |
| --- | --- |
| mũ bảo hiểm đi mưa | Áo mưa Demo 13 (id 33, ~0.692), Mũ bảo hiểm Demo 1 (id 21, ~0.692), Mũ bảo hiểm Demo 11 (id 31, ~0.682), Áo mưa Demo 3 (id 23, ~0.679) |
| xe tiết kiệm xăng cho sinh viên | Suzuki Viva Demo (id 3, ~0.675), Honda Vision Demo (id 1, ~0.667), Honda Wave Demo (id 9, ~0.666), Kymco Like Demo (id 8, ~0.655), Honda Air Blade Demo (id 17, ~0.654) |

Scores là snapshot quan sát, không benchmark hoặc cam kết thứ tự cố định. Nội dung/giá xe là hư cấu phục vụ học tập, không chính thức của hãng. GET /api/recommendations guest trả danh sách, mọi mục stock>0. Evidence .cache/phase5-gemini-smoke.json gitignored. Gemini API có quota/chi phí theo tài khoản; lượt này chỉ gửi dữ liệu catalog/nội dung demo và query mẫu, không gửi hồ sơ cá nhân hoặc đơn hàng cho chat model.

## Phân biệt phạm vi

- Gemini embedding live: đã chạy. Gemini chat 3.5: chưa gọi trong giai đoạn VectorStore; tên model yêu cầu giữ cấu hình. Google docs hiện ghi 3.5 deprecated và tự route 3.6. Không tuyên bố chạy đúng 3.5 engine.
- Ollama dev/OpenAI: profile và API source đã cấu hình, chưa chạy provider thật vì máy không có Ollama và không có OpenAI credential. Không tự đổi model hoặc tải model lớn.
- Personalization CI: hai profile fixture khác hãng cho kết quả khác, không dùng thông tin riêng cloud. customer1/customer2 cloud chưa được tạo/seed vì cờ user vẫn false; chưa tuyên bố cloud persona demo đã nghiệm thu.
- Product description cập nhật/không trùng vector được chứng minh trong test AFTER_COMMIT với pgvector thật và embedding fixture; Gemini startup catalog cũng không có duplicate productId. Chưa dùng admin CRUD để sửa catalog thật trên cloud.
- V5 tạo bảng bằng Flyway placeholder, không tự drop/migrate dimension khi đổi model. Không áp V4/V5 hoặc index Mongo Giai đoạn 3–5 lên Supabase/Atlas vì chưa có xác nhận triển khai cloud; không thử lại action từng bị chặn.
- CI luôn model none/fixture, không dùng key trong .env cho model network. JWT test key riêng. Dev mặc định Ollama; muốn tắt AI cần VECTOR_ENABLED=false + EMBEDDING_PROVIDER=none.
- Reindex đồng bộ một instance, không có outbox/queue/atomic toàn bộ ETL; lỗi provider cần admin reindex lại. Không hứa concurrent multi-instance indexing hoặc automatic recovery bền vững.

Tài liệu hướng dẫn: [vector-search.md](vector-search.md), request [vector-api.http](vector-api.http). Format và git diff --check kiểm tra sau patch cuối, .env ignored/not tracked. Secret scan pattern chỉ xuất đường dẫn nếu có, không chứng nhận audit toàn lịch sử Git.

Secret check cuối: pattern rộng chỉ khớp placeholder local password trong .env.example; so sánh giá trị secret thật từ .env với các file không ignore không có hit. Không xuất giá trị secret.
