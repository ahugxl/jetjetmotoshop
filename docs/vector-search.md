# Giai đoạn 5 — VectorStore, semantic search và recommendation

## Phiên bản và model

Giữ Spring Boot 4.0.10, Spring AI BOM 2.0.3. Đã kiểm tra source JAR đúng 2.0.3 từ Maven Central cho SearchRequest, Document, PgVectorStore, TokenTextSplitter và provider properties; không viết dựa API 1.x. Google embedding dùng property trực tiếp `spring.ai.google.genai.embedding.text.model/dimensions/task-type`, không `.options`. Chỉ giữ Gemini; Google text embedding chọn bằng `spring.ai.model.embedding.text=google-genai` trong profile gemini.

Model chat được yêu cầu `gemini-3.5-flash` lưu ở app.vector.chat-model/GEMINI_CHAT_MODEL để giữ lựa chọn. Giai đoạn này không gọi ChatClient/chat model: tìm kiếm và gợi ý chỉ dùng embedding. Tài liệu Google ngày kiểm tra ghi tên 3.5 đã deprecated và request được route sang 3.6, nên không tuyên bố đã gọi đúng engine 3.5. Không tự đổi tên cấu hình. Chatbot triển khai ở giai đoạn riêng.

API key từng được gửi vào chat không được sao chép vào source, log hoặc tài liệu. Người dùng đã xác nhận cập nhật key mới trong .env; lượt Gemini thật dùng key mới đó. .env được ignore, .env.example chỉ có ô trống GEMINI_API_KEY. Không sử dụng model chat để embedding.

## Profiles và số chiều

| Profile | Embedding | Số chiều khi bật Gemini |
| --- | --- | --- |
| dev hoặc prod | Mặc định tắt AI | Không gọi model |
| dev,gemini | gemini-embedding-001, SEMANTIC_SIMILARITY | 768 |
| prod,gemini | gemini-embedding-001, SEMANTIC_SIMILARITY | 768 |

Bật profile gemini và điền GEMINI_API_KEY. Không còn profile hay dependency provider dự phòng. Ngoài profile gemini, ứng dụng mặc định model none/vector disabled, semantic endpoint có thể dùng SQL keyword với mode=keyword. Test dùng none/fixture và không gọi provider thật. Google connection auto-config chỉ import khi profile gemini; PgVectorStore do VectorConfig quản lý.

Flyway V5 tạo vector_store UUID PK/content TEXT/metadata JSONB/embedding vector(${vectorDimensions}), HNSW vector_cosine_ops. Placeholder lấy EMBEDDING_DIMENSIONS, mặc định theo profile; initialize-schema=false. V5 bật RLS, không có policy Data API public vì backend dùng JDBC owner. Không cấp anon/authenticated truy cập table. Backend runtime role hạn chế cần quyền/policy có chủ đích; không FORCE RLS khiến owner JDBC hiện tại bị chặn.

**Số chiều và model là hợp đồng của toàn bảng.** Khi đổi embedding model (kể cả cùng số chiều), cần bảng/không gian mới hoặc migration có kế hoạch và reindex. Không sửa checksum V5 đã áp dụng, không tự DROP bảng lúc startup. Bảng có số chiều khác không thể chuyển sang Gemini 768 chỉ bằng đổi .env; dùng database dev mới hoặc chuẩn bị migration sau khi được xác nhận. Nếu EMBEDDING_DIMENSIONS được đặt, phải khớp cả Flyway/provider/vectorstore. HNSW vector dùng tối đa số chiều hỗ trợ pgvector thực tế; các cấu hình mặc định đều <=2000.

Startup kiểm tra typmod của cột embedding và thực hiện một embedding thử để so chiều output thật. Google model.dimensions() trong thư viện có thể trả chiều mặc định theo tên model, khác output dimensionality đã cấu hình; không dùng nó làm bằng chứng 768. Bất đồng chiều thì fail rõ ràng, không ghi vector sai. Một probe này có gọi provider/có thể tính quota.

## Indexing

ProductIndexer dựng một Document cho mỗi product ACTIVE từ SQL + Mongo details: tên, loại, hãng, danh mục, mô tả/specs/features/tags. UUID v5 với namespace cố định cho product-{id}; không nhầm Java nameUUIDFromBytes (v3). Metadata type=PRODUCT, productId/productType/brandId/categoryId/status/price; price là snapshot số, không là giá giao dịch. Nội dung giới hạn 12.000 ký tự. Specs có thể là chuỗi linh hoạt, không gửi dữ liệu user/đơn/contact vào embedding.

ArticleIndexer chia đoạn bằng TokenTextSplitter.builder(), metadata type ARTICLE/FAQ/POLICY, sourceId/slug/title/status/chunk; ID chunk xác định từ source ID + index. Upsert trước, sau đó xóa chunk dư khi bài ngắn lại; nếu provider lỗi trước upsert thì giữ nội dung cũ. Không coi đây là transaction nguyên tử của cả bài. Article chưa ACTIVE thì gỡ nguồn; loại ngoài whitelist không nạp.

IndexingService chạy khi ApplicationReady nếu bảng rỗng và VECTOR_INDEX_ON_STARTUP=true. ProductChangedEvent có listener AFTER_COMMIT, cập nhật cùng ID, archive gỡ vector; không rollback giao dịch sản phẩm nếu embedding lỗi, log loại lỗi và dùng admin reindex để phục hồi. Đồng bộ mutation/reindex trong một instance. Không có durable outbox; nếu tiến trình dừng có thể cần reindex. Bảng không rỗng nhưng nạp dở không tự ghi đè toàn bộ lần startup sau, dùng admin endpoint.

POST /api/admin/ai/reindex chỉ ADMIN, có @PreAuthorize service, trả số sản phẩm ACTIVE và số bài đã xử lý. Upsert ID không nhân bản; xử lý các sản phẩm ARCHIVED bằng delete. Hiện không có CRUD article nên cập nhật bài ngoài hệ thống cần reindex; không có sự kiện ArticleChanged riêng. Reindex chạy đồng bộ, chưa có progress job/cancel/distributed lock; với dữ liệu lớn cần mở rộng sau.

## Tìm kiếm ngữ nghĩa

GET /api/products/semantic-search?q=&type=&maxPrice= trả [{product,similarity,mode}]. type=MOTORBIKE/ACCESSORY; metadata type luôn PRODUCT. SearchRequest.builder(), topK=10, threshold=0.6 và FilterExpressionBuilder tạo filter ACTIVE/PRODUCT/type/price. Không nối user input thành filter expression. Query ngắn dưới 3 ký tự hoặc SKU tồn tại đi SQL keyword; literal wildcard được escape.

Sau similaritySearch luôn batch đọc SQL và Mongo: chỉ ACTIVE/stock>0, giá hiện tại/maxPrice, dedup, giữ thứ tự relevance. Metadata giá cũ có thể loại món vừa giảm giá nên khi thiếu kết quả tìm thêm không lọc giá vector, vẫn áp giá SQL. Không trả article vào danh sách sản phẩm. SQL cung cấp giá/tồn kho thật; chatbot giai đoạn sau phải dùng tool SQL cho các số liệu này.

## Gợi ý

GET /api/recommendations?context=home|product|cart&productId=&limit=, limit 1–30. Guest có gợi ý chung; user chỉ đọc profile principal qua ProfileBuilder.readDecayed (consent). Query cá nhân dựng từ sản phẩm đã quan tâm/topKeywords/khoảng giá, không dùng LLM. Vector topK=30, threshold=0.5, type=PRODUCT/status=ACTIVE, thêm hãng/loại quan tâm. context product dùng nội dung sản phẩm hiện tại, thêm compatibleModels cho xe. context cart chỉ CUSTOMER đọc giỏ chính mình, staff/guest không mở quyền giỏ.

Ứng viên là union vector, phụ kiện tương thích, trending 7 ngày (Mongo aggregation PRODUCT_VIEW) và hàng mới SQL. Batch SQL lấy giá/kho/trạng thái. Ranker tính 0.6 vector + 0.3 profileFit + 0.1 popularity; các trọng số/ngưỡng/topK ở application.properties. Chuẩn hóa từng thành phần [0,1], profile âm không biến thành sở thích; category/brand/price đóng góp profileFit. Phụ kiện tương thích có nhóm ưu tiên riêng, không bịa similarity=1 khi không có vector score.

Loại hết hàng/không ACTIVE, sản phẩm đang xem, xe đã mua theo đơn SQL PAID/SHIPPING/DONE (đơn CANCELLED/NEW chưa là đã mua); không loại phụ kiện mua lại. Đa dạng hóa tối đa 3 cùng hãng liên tiếp; nếu không thể thỏa thì trả ít hơn limit, không lặp. Guest cold start/vector provider lỗi dùng trending và hàng mới. Reason tiếng Việt dựa nguồn ứng viên, không bịa “bạn đã xem” nếu không có bằng chứng.

Client giai đoạn frontend gửi RECO_IMPRESSION/CLICK theo consent/source và cùng mã lượt hiển thị; không tự ghi impression chỉ vì server trả response. Giai đoạn này chưa có UI hoặc khẳng định tăng CTR/doanh số.

## Kiểm chứng

Unit ranker kiểm profile làm thay thứ tự, score âm, stock/status/purchased/viewed và 3 hãng liên tiếp. Integration dùng PgVectorStore thật/PostgreSQL pgvector + Mongo standalone với EmbeddingModel fixture, không gọi LLM trong CI; fixture kiểm pipeline/filter/SQL/upsert, không chứng minh semantic quality của provider thật.

Lượt Gemini thật dùng DB Docker localhost riêng motoshop_gemini_dev / Mongo cùng tên, port 8083, profile dev,gemini, 768 chiều. Không chạm Supabase/Atlas. 70 product document + 12 article chunk = 82 vector, min/max vector_dims=768. Hai query tiếng Việt đã được gọi thật và có kết quả liên quan; xem phase-5-validation.md cho ID/score và giới hạn. Dữ liệu demo hư cấu, không phải thông số hãng.

Nguồn: [Spring AI Gemini 2.0](https://docs.spring.io/spring-ai/reference/2.0/api/embeddings/google-genai-embeddings-text.html), [PgVectorStore](https://docs.spring.io/spring-ai/reference/2.0/api/vectordbs/pgvector.html), [Google model lifecycle](https://ai.google.dev/gemini-api/docs/whats-new-gemini-3.5), [Supabase HNSW](https://supabase.com/docs/guides/ai/vector-indexes/hnsw-indexes). Header docs 2.0 còn RC cũ; API/property được đối chiếu source artifact 2.0.3 để tránh trộn nhánh 2.1.


<a id="starter-vector-snapshot"></a>
## Nạp vector sao lưu cùng starter

`data/starter/vector_store.sql` chứa 442 câu INSERT với embedding 768 chiều được lấy từ bản dump PostgreSQL do người dùng cung cấp (`D:/test/jetjetmotoshop/vector_store.sql`). Bản dump gốc được giữ nguyên. File trong starter chỉ giữ dữ liệu INSERT; bỏ lệnh psql `\restrict`/`\unrestrict`, SET và search_path; dùng bảng không kèm public để tôn trọng schema của connection hiện tại. Không thêm migration và không chạy script trên database ứng dụng trong quá trình phát triển thay đổi này.

Luồng: Flyway tạo bảng → `StarterDataInitializer` nạp/kiểm catalog và đánh giá mẫu → `StarterVectorInitializer.restore` khoá bảng, chỉ nhập nếu rỗng → kiểm số lượng, model/số chiều, checksum, quan hệ ID/tên/hãng/danh mục/loại/trạng thái và UUID document → commit. Script hoặc kiểm tra bị lỗi thì transaction nhập vector rollback; catalog đã seed trước đó không bị xoá. Lần khởi động kế tiếp có thể thử nhập lại. Nếu bảng đã có dù chỉ một mục, giữ nguyên và ghi log bỏ qua; dùng API `onlyMissing=true` nếu chủ động muốn bổ sung qua embedding.

Khôi phục offline: chạy `local,starter` với `VECTOR_ENABLED=false`, `VECTOR_INDEX_ON_STARTUP=false`. Việc nạp snapshot không phụ thuộc VectorStore bean hoặc API key. Sau đó, để dùng tìm kiếm/chat vector, bật `VECTOR_ENABLED=true`, cấu hình Gemini và chạy `local,starter,gemini`. Giữ `VECTOR_INDEX_ON_STARTUP=false` để không tự reindex khi bảng trống ngoài ý muốn. Trên bảng đã có dữ liệu, tiến trình startup index hiện tại cũng không chạy lại toàn bộ.

Manifest đặt model dự kiến là `gemini-embedding-001` theo cấu hình nguồn; SQL dump không tự ghi hoặc chứng minh danh tính model. Không dùng snapshot với model khác dù cùng số chiều. Tìm kiếm mới vẫn tốn embedding câu hỏi; chat vẫn gọi model; `VectorConfig` hiện có một lượt embedding kiểm tra số chiều khi khởi tạo. Snapshot chỉ tránh embedding lại toàn bộ danh mục.

Không chép một dump mới đè vào starter mà giữ manifest cũ. Khi xuất lại phải giữ đúng catalog tương ứng, chuẩn hoá file chỉ chứa INSERT vào `vector_store`, kiểm số chiều/model và cập nhật SHA-256/rows trong `vector-store.properties`. Checksum tính UTF-8 sau khi chuẩn hoá CRLF thành LF, nên clone Windows không gây sai checksum chỉ vì xuống dòng. File snapshot SQL còn được giữ LF bằng `.gitattributes`. Nếu danh mục/ID đã thay đổi, xuất bộ snapshot phù hợp hoặc reindex chủ động; không tắt kiểm tra để ép nạp.

Log thành công: `Starter vector: nạp thành công 442 mục đã sao lưu`. Khi đã có dữ liệu: `Starter vector: đã có ... mục, giữ nguyên và bỏ qua sao lưu`.
