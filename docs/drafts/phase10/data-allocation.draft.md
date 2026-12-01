# Phân bổ dữ liệu — bản nháp cần hợp nhất

| Kho | Dữ liệu nguồn | Ràng buộc / chỉ mục chính |
|---|---|---|
| SQL | brand, category, product | FK, SKU/slug unique, version, giá/tồn kho không âm; EntityGraph brand/category, truy vấn phân trang |
| SQL | users, refresh_token | username/email unique; BCrypt, hash refresh; token row lock |
| SQL | orders, order_item | FK, snapshot giá/tên, checkout key theo user; index user/date, status/date; row lock và atomic inventory UPDATE |
| SQL | consultation_request | product/user FK; status/date, product, user index |
| pgvector | vector_store | nội dung + metadata tham chiếu SQL/Mongo; HNSW cosine; RLS; cloud Gemini768, fixture test1024 ở schema riêng |
| Mongo | product_details | productId unique, compatibleModels multikey; specs linh hoạt theo loại |
| Mongo | articles | slug unique; status/createdAt; đề xuất thêm status/createdAt/slug và status/type/createdAt/slug cho sort/filter public |
| Mongo | carts, reviews | cart userId unique/TTL30ngày; review unique(userId,productId), productId/createdAt |
| Mongo | user_events, user_profiles | userId/ts, anonymousId/ts, eventType/ts; TTL180ngày; user profile userId sparse unique |
| Mongo | tracking_identities, tracking_states | proof hash, consent, link; dirty/consent cho scheduler; TTL identity180ngày |
| Mongo | chat_conversations, chat_guests, ai_audit_logs | owner/updatedAt, proof hash, expiresAt TTL; audit chỉ metadata, không prompt đầy đủ |

SQL ID là tham chiếu trong Mongo/vector, không FK xuyên DB. Xóa/ẩn phải đối chiếu ACTIVE lúc đọc, không chỉ tin vector cũ. TTL Mongo xóa trễ; truy vấn vẫn kiểm thời gian hết hạn. Không lưu access token, API key hay raw refresh/proof trong Mongo.

Migration V6 đang soạn: RLS + thu hồi quyền anon/authenticated trên bảng nghiệp vụ, vì REST của ứng dụng đi qua Spring chứ không Supabase Auth/Data API. Backend table owner/BYPASSRLS tiếp tục làm việc; role JDBC khác cần chính sách riêng. Chưa áp dụng public trong lượt đang dừng. Tham khảo chính thức: https://supabase.com/docs/guides/api/securing-your-api

Explain phải ghi winningPlan, nReturned, totalKeysExamined, totalDocsExamined cho user_events, product_details, carts, reviews, chat_conversations, articles; không dùng hint để giả kết quả optimizer. Dữ liệu fixture nhỏ không chứng minh tải production. Aggregate analytics theo thời gian có thể vẫn quét phần lớn cửa sổ; không đồng nghĩa mọi query là O(1).
