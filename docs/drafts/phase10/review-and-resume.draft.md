# Trạng thái dừng Giai đoạn 10

Theo chỉ dẫn mới của người dùng: không sửa nhóm importer, không chạy test đến khi phiên kia hoàn tất và commit. Chỉ soạn nháp ở file riêng. Khi được báo xong: git status, git log -5, đọc cấu trúc mới, xác định chủ sở hữu thay đổi rồi mới tiếp tục.

## Thay đổi đã làm trước khi nhận yêu cầu dừng

- Sáu lớp integration chuyển wiring Testcontainers sang opt-in TEST_DB_URL và ExternalTestDatabases trong test/config. Từng lớp tạo namespace riêng, DirtiesContext đóng context. Tên database rút ngắn phù hợp giới hạn Atlas quan sát38byte.
- VectorConfig thêm schema-name mặc định public để test không ghi vector public. Production logic mặc định giữ nguyên.
- ImportJsonConfig cung cấp Jackson2 ObjectMapper vì importer mới đang yêu cầu loại này, Boot4 mặc định Jackson3. File riêng; không sửa ProductImporter/controller/DTO. Cần đối chiếu với commit phiên kia, loại bean trùng nếu có.
- MongoIndexes thêm2compound index bài viết khớp filter/sort slug; bổ sung explain fixture test cho các query chính.
- ChatIntegrationTest thêm provider-error/log-redaction/lease; SecurityIntegrationTest mở rộng matrix8thao tác. Chưa có kết quả cuối cho bản sau sửa.
- application.properties tắt log thư viện Spring AI/GoogleGenAI sau khi thấy marker exception fixture trong ERROR log; giữ audit ứng dụng/micrometer. Cần regression xác nhận.
- V6__backend_only_data.sql đề xuất RLS + thu hồi quyền Data API của anon/authenticated; chưa áp dụng schema public. Test cần chứng minh không ảnh hưởng backend owner và direct API roles không có quyền.

## Kết quả thật trước khi dừng

Các lượt đầu thất bại bởi sandbox compiler, class cũ/mapper Jackson2 thiếu, rồi tên Mongo quá dài. Có lượt chat chạy tới shutdown nhưng log bị lượt sau thay, không dùng để tuyên bố toàn bộ đạt. Lượt toàn bộ mới nhất đã dừng theo yêu cầu người dùng. Không có kết luận test xanh Giai đoạn10. Chưa chạy frontend/E2E của lượt này. Không dùng kết quả Giai đoạn9 thay kết quả bản mới.

Chỉ dừng PID46908/47240 thuộc lần Maven/test vừa khởi chạy; không dừng tiến trình phiên khác. Schema/database test tạo riêng có tiền tố motoshop_test_, hiện giữ để đối chiếu; không xóa dữ liệu app. Sau cùng cần manifest/dọn chính xác namespace test, không xóa theo prefix rộng.

## Cần rà lại sau commit importer (không sửa trong lúc chờ)

- Controller comment ADMIN nhưng ApiAccessPolicy hiện xếp /api/admin/import/** vào SELLER; service tự dựng ADMIN/SELLER và tự reindex. Phải làm rõ boundary; không để SELLER dùng import để vượt quy định reindex ADMIN.
- filePath nhập tự do có thể đọc file server vào parser/log; chỉ nên nhận file trong import root được cho phép, giới hạn dung lượng/symlink, không log đường dẫn hoặc provider message nhạy cảm. Chưa test khai thác hay đọc file secret.
- Importer đang log ex.getMessage và report lỗi; rà lỗi provider có chứa header/payload. Không kết luận bí mật thật đã rò.
- Kiểm RLS/quyền thực Supabase; quyền Atlas/network; test deny role bằng SQL fixture. Một schema không exposed không thay quyền đúng cho schema public.
- Rate auth/tracking/chat đã có Caffeine, chưa multi-instance; consultations public chưa limiter riêng; search semantic/reindex chi phí cần quota/proxy.
- Performance: catalog EntityGraph brand/category + Mongo batch; consultations đã có EntityGraph product/user, không cần sửa N+1 khi không có bằng chứng. Thêm SQL query-count regression nếu cần. Analytics/time-window và compatibility $in có giới hạn quy mô.
- Secret scan phải không in giá trị; quét source/Git history riêng và dependency audit (nếu registry không kết nối thì ghi rõ). XSS React escape/URL validation; NoSQL DTO typed; kiểm IDOR HTTP và Chat tool identity.
- README hiện còn hướng dẫn Docker/giai đoạn cũ và Node22.12 khác engines22.13; hợp nhất bản nháp, thay trạng thái design thành implemented đúng bằng chứng.

## Chưa làm / giả lập phải giữ trong báo cáo cuối

Thanh toán COD/BANKING/deposit giả lập; không cổng trả tiền/webhook/refund/reconciliation thật. Ảnh nhập URL, chưa upload/storage/CDN. Không durable outbox xuyên SQL/Mongo/vector, không backup restore drill/HA/load test/multi-instance/distributed rate limiter. Chat fake và SSE replay không phải model live; tiếng Việt20câu chưa nghiệm thu live đầy đủ. Không e2e mobile vật lý. Catalog/demo là minh họa. Test trên cloud có latency/quota, test namespace không được exposed qua Data API. Không gọi production-ready từ build xanh.
