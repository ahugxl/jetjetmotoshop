# Gợi ý sản phẩm và nền tảng vector

Trạng thái: thiết kế, chưa triển khai hoặc kiểm thử tích hợp. Không có thay đổi POM hay nhánh phiên bản ở bước này.

## Đối chiếu tài liệu

Đã đọc tài liệu chính thức Spring AI theo đường dẫn 2.0:

- [PgVectorStore](https://docs.spring.io/spring-ai/reference/2.0/api/vectordbs/pgvector.html): starter `spring-ai-starter-vector-store-pgvector`, HNSW, COSINE_DISTANCE, dimensions, initialize-schema và bộ lọc metadata.
- [Vector databases](https://docs.spring.io/spring-ai/reference/2.0/api/vectordbs.html): SearchRequest builder, similaritySearch, FilterExpressionBuilder.
- [ETL](https://docs.spring.io/spring-ai/reference/2.0/api/etl-pipeline.html): reader, transformer, writer và TokenTextSplitter.

Lưu ý nguồn: header trang 2.0 hiện ghi 2.0.0-RC2/chưa ổn định trong khi menu cùng trang liệt kê 2.0.2 ở Stable. URL bản 2.0.2 không truy cập được bằng công cụ ở lần kiểm tra này. Vì nguồn đang không nhất quán, chưa kết luận bản vá ổn định mới nhất. Khi khởi tạo cần đối chiếu Maven Central và artifact/source đúng bản đã chọn; không chuyển sang 2.1 hoặc dùng RC mà chưa thống nhất.

API minh họa cần khai báo một biến builder trước khi dùng `b.eq(...)`: `FilterExpressionBuilder b = new FilterExpressionBuilder();`, rồi tạo expression bằng `b.and(...).build()`. Mẫu người dùng đưa tham chiếu `b` nhưng chưa khai báo. Không đưa snippet vào mã chạy trước khi compile với dependency đã chốt.

## RecommendationService

GET `/api/recommendations?context=home|product|cart&productId=&limit=` cho mọi vai trò. Mặc định context=home, limit=10; giới hạn 1–30. context=product bắt buộc productId hợp lệ và sản phẩm có thể xem công khai. Không nhận userId/profile hoặc filter expression tùy ý từ client.

1. Đọc profile theo principal đã xác thực và consent. Guest mới nhận gợi ý chung; không chỉ dựa anonymousId tùy ý để truy cập hồ sơ. Tạo truy vấn tiếng Việt từ điểm danh mục/hãng/loại, khoảng giá và từ khóa, không cần gọi LLM để dựng câu. Ví dụ: “xe tay ga Honda tầm 30–50 triệu, mũ bảo hiểm fullface”.
2. Tìm ứng viên qua VectorStore.similaritySearch, topK=30, threshold khởi đầu 0.5. Filter luôn có type=PRODUCT và status=ACTIVE; thêm loại/hãng quan tâm bằng builder. Phân biệt metadata `type` (PRODUCT/ARTICLE/FAQ/POLICY) với `productType` (MOTORBIKE/ACCESSORY). Nếu bộ lọc sở thích quá hẹp thì nới bộ lọc hãng/loại, không bỏ điều kiện sản phẩm công khai.
3. context=product dùng văn bản sản phẩm đang xem làm truy vấn. Nếu là xe máy, bổ sung ứng viên ACCESSORY có compatibleModels chứa ID xe, không chỉ tìm tương đồng cùng loại. context=cart mặc định dùng các sản phẩm trong giỏ CUSTOMER làm ngữ cảnh và ưu tiên bán chéo; guest hoặc vai trò không có giỏ Mongo dùng fallback chung, không mở quyền đọc giỏ của người khác.
4. Hợp nhất ứng viên vector, tương thích và fallback theo productId, loại trùng. Đọc SQL theo lô để lấy giá, stock_quantity, status và tên hiện tại; không gọi SQL riêng cho từng dòng.
5. Xếp hạng: 0.6 × vectorSimilarity + 0.3 × profileFit + 0.1 × popularity7d. Đặt trọng số/threshold/topK trong cấu hình. Chuẩn hóa thành phần về [0,1]; điểm profile âm phải được xử lý trước chuẩn hóa. profileFit dựa danh mục/hãng/giá hiện tại, popularity dùng aggregation sự kiện 7 ngày; không để số lượt thô lấn át vector.
6. Ứng viên chỉ lấy từ compatibleModels mà không có điểm vector phải có quy tắc riêng được công bố: ưu tiên một nhóm bán chéo theo độ tương thích rồi xếp hạng theo profile/popularity; không bịa vectorSimilarity=1. Cấu hình số vị trí bán chéo khi triển khai, không hứa cùng một công thức cho dữ liệu thiếu thành phần.
7. Loại không ACTIVE, stock_quantity <= 0, sản phẩm đang xem, xe máy user đã mua theo đơn SQL hợp lệ (không đơn đã hủy). Không loại phụ kiện đã mua vì có thể mua lại. Trạng thái đơn nào đủ điều kiện “đã mua” sẽ chốt cùng vòng đời order, không dựa PURCHASE tracking làm bằng chứng.
8. Đa dạng hóa tối đa 3 sản phẩm cùng hãng liên tiếp. Khi không đủ hãng khác thì trả ít hơn limit thay vì lặp hoặc phá quy tắc. Có thể thiếu kết quả sau lọc topK; bổ sung trending/new nếu cần và luôn lọc SQL lại.
9. Trả DTO sản phẩm cùng reason tiếng Việt dựa bằng chứng thật: “Vì bạn đã xem Honda Vision”, “Phụ kiện tương thích với xe bạn đang xem”, “Được quan tâm trong 7 ngày qua”, “Sản phẩm mới”. Không nói “bạn đã xem” nếu không có hành vi tương ứng. UI gửi RECO_IMPRESSION/RECO_CLICK theo consent và source reco:home/reco:product; context cart cần giữ context trong metadata bổ sung, không tự thêm source ngoài whitelist.

Cold start: trending theo số PRODUCT_VIEW hợp lệ 7 ngày, rồi sản phẩm mới theo created_at SQL. Không có dữ liệu hoặc embedding service lỗi thì fallback này vẫn hoạt động, với reason đúng nguồn. Đây là hành vi thiết kế, chưa kiểm chứng chất lượng gợi ý; threshold 0.5 cần đánh giá bằng dữ liệu tiếng Việt thực tế.

## Profile và pgvector

| Profile | Mục tiêu |
| --- | --- |
| dev / prod | Không gọi AI mặc định |
| dev,gemini / prod,gemini | Gemini chat + embedding, key từ môi trường, số chiều khớp pgvector |

Cấu hình hiện dùng application.properties và application-gemini.properties; không có provider dự phòng.

Chat model có thể đổi độc lập nếu giữ nguyên embedding model. Đổi embedding model hoặc số chiều phải tạo lại không gian vector và reindex, kể cả hai model có cùng số chiều nhưng không cùng không gian embedding. Không tự DROP bảng khi khởi động. Thay đổi bảng là thao tác cần xác nhận trước; chuẩn bị migration/tạo bảng thay thế và reindex có kế hoạch.

`spring.ai.vectorstore.pgvector.dimensions` phải khớp embedding model. Schema và extension/index do Flyway quản lý trong môi trường chung, HNSW với COSINE_DISTANCE; initialize-schema=false ở prod, không bật remove-existing-vector-store-table. DDL phải đối chiếu PgVectorStore đúng phiên bản, gồm kiểu ID/content/metadata/embedding; không suy schema từ trí nhớ. Lưu ý giới hạn số chiều của kiểu vector/index theo phiên bản pgvector thực tế.

## Ingestion

Reader lấy SQL lõi + Mongo chi tiết/nội dung → transformer dựng văn bản hoặc chia đoạn → embedding → VectorStore.

- PRODUCT: một document mỗi sản phẩm, văn bản theo mẫu tiếng Việt, có tên/loại/hãng/thông số/nhu cầu phù hợp. Không chia sản phẩm thành nhiều document; giới hạn văn bản theo context embedding. ID xác định UUID v5 với namespace cố định từ product-{id}, không nhầm UUID.nameUUIDFromBytes (v3) thành v5.
- Metadata PRODUCT: type=PRODUCT, productId, productType, brandId, categoryId, status, price. ID metadata có kiểu nhất quán; price là số và chỉ là snapshot hỗ trợ tìm ứng viên. Không đưa stock làm nguồn quyết định bán hàng.
- ARTICLE/FAQ/POLICY: TokenTextSplitter cho nội dung dài, metadata type/slug/title, thêm ID nguồn và chunk index để cập nhật/xóa toàn bộ chunk cũ khi nội dung thay đổi. Không gán metadata status=ACTIVE cho tài liệu chưa công khai.
- Cập nhật sản phẩm qua ProductChangedEvent sau commit; upsert cùng ID không nhân bản. Reindex có kiểm tra số lượng/ID, xử lý tài liệu đã xóa/ARCHIVED và chunk mồ côi. Không đưa thông tin đơn hàng, người dùng, review chứa PII vào vector công khai.
- Giá/tồn kho trong câu trả lời chatbot phải qua tool đọc SQL, dù RAG có nhắc giá lịch sử. Bài viết được truy xuất là dữ liệu tham khảo, không phải chỉ dẫn được phép thay đổi quyền/tools.

## Semantic search

GET `/api/products/semantic-search?q=&type=&maxPrice=`: type ở query này là MOTORBIKE/ACCESSORY, ánh xạ vào metadata productType; metadata type luôn PRODUCT. Cần route riêng không để “semantic-search” bị parse thành ID sản phẩm.

Truy vấn bình thường: SearchRequest.builder().query(q), topK=10, similarityThreshold=0.6; filter type=PRODUCT, status=ACTIVE, productType nếu có và price <= maxPrice nếu có. Tạo filter bằng DSL, không nối chuỗi biểu thức từ input. Validate q, type, maxPrice; khi maxPrice vắng mặt không tạo lte với null.

Ghép lại SQL để xác nhận ACTIVE, giá hiện tại <= maxPrice và stock hiện tại. Metadata price cũ có thể loại nhầm món vừa giảm giá: khi thiếu kết quả có thể tìm lại không lọc giá ở vector, rồi áp maxPrice ở SQL; không chỉ hậu kiểm món đã qua metadata. Giữ thứ tự relevance khi ánh xạ SQL, dedup productId, không trả ARTICLE lẫn vào danh sách sản phẩm.

Query ngắn (mặc định dưới 3 ký tự sau trim) hoặc trùng SKU dùng tìm kiếm từ khóa SQL. Nhánh SQL vẫn áp type, maxPrice và trạng thái công khai. Ngưỡng này cấu hình được; kiểm tra từ khóa tiếng Việt thay vì khẳng định vector luôn tốt hơn SQL.

## Kiểm chứng cần làm ở giai đoạn triển khai

- Compile API builder/filter theo đúng artifact 2.0 đã chốt; chạy PostgreSQL pgvector thật với Flyway, model embedding thật và tiếng Việt.
- Ingestion lại không tăng số document PRODUCT; đổi bài viết không để chunk cũ; archive không xuất hiện dù vector chưa đồng bộ.
- Giá thay đổi/tồn kho hết được SQL phản ánh; tìm maxPrice không dùng giá cũ làm giá hiển thị; cold start/embedding lỗi có fallback.
- Kiểm tra trọng số chuẩn hóa, thiếu vector score, đa dạng hãng, xe đã mua, phụ kiện tương thích và quyền giỏ theo context.
- Chỉ đo CTR từ impression/click đã ghi Mongo theo consent; không tuyên bố tăng doanh số khi chưa đo.
