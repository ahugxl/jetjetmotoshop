# Đánh giá chatbot — kế hoạch và trạng thái nháp

Giữ 20 câu tiếng Việt trong docs/chatbot-eval.md, bổ sung bảng kết quả có ngày/commit/model/embedding/fixture. Không thay kết quả model thật bằng pass từ mock.

| Nhóm | Kiểm tra | Bằng chứng cần có |
|---|---|---|
| Tool giá/tồn kho | search/detail/compare gọi SQL/Mongo đúng, không dùng giá trong vector | ChatIntegrationTest fake-model tool loop |
| Ownership | guest proof, user A không đọc/xóa đơn/hội thoại B | IDOR HTTP + tool context server |
| Hội thoại | memory qua repository, busy conflict, delete khi busy bị chặn | integration thật Mongo với model giả |
| Lỗi provider | SSE error an toàn, không exception/key, release lease | fake provider có marker nhạy cảm + capture log |
| Guard | ngoài phạm vi/injection từ chối; RAG gắn nhãn data | test prompt/trace; không chứng minh chống mọi prompt injection |
| Giới hạn | input1000ký tự, output24000, tool budget5, deadline120giây, rate config | validation/loop/rate test |
| UI | parse SSE từng chunk, card từ API, history/new/429, consent off | Vitest + Playwright replay có nhãn |
| Tiếng Việt thật | 20 câu và nguồn đối chiếu theo dữ liệu hiện tại | thực nghiệm provider, chưa chạy lại trong lượt này |

Giai đoạn6/8 đã gặp Gemini429/503; không gọi lại provider để né quota. Giai đoạn9 reindex/search embedding thật thành công không chứng minh chat model trả lời đúng. Replay UI và embedding fixture1024 là giả lập có chủ đích.

Lượt chạy thử Giai đoạn10 (trước yêu cầu dừng) phát hiện thư viện Spring AI log exception provider, gồm marker PRIVATE_PROVIDER_SECRET của fixture. Đang có thay đổi cấu hình tắt logger provider/Spring AI, giữ audit metadata/counter; cần chạy regression capture-output sau commit mới xác nhận sửa đạt. Không có bí mật thật trong marker test.

Không lưu chat đầy đủ ở INFO; memory Mongo vẫn chứa nội dung hội thoại với TTL30ngày và truy cập chính chủ. Đây không phải mã hóa đầu cuối; cần chính sách privacy/retention/consent provider trước production. Model thật có thể hallucinate; giao dịch đặt hàng không giao cho model.
