# Thiết kế User Tracking

Trạng thái: yêu cầu và thiết kế, chưa triển khai SDK, endpoint, scheduler hoặc aggregation.

## Dữ liệu và nguồn tin cậy

MongoDB `user_events` lưu bền vững: `_id, eventType, ts, userId, anonymousId, sessionId, productId?, categoryId?, brandId?, productType?, keyword?, price?, quantity?, dwellMs?, source?, page, referrer, device, userAgent`. Khách có userId null; anonymousId là UUID do client sinh và lưu localStorage. Không đưa email, SĐT hoặc thông tin tài khoản vào payload.

Danh sách loại hợp lệ: PAGE_VIEW, PRODUCT_VIEW, PRODUCT_DWELL, SEARCH, FILTER, ADD_TO_CART, REMOVE_FROM_CART, WISHLIST (tùy chọn), CHECKOUT_START, PURCHASE, RECO_IMPRESSION, RECO_CLICK, CHAT_QUESTION, CONSULTATION_SUBMIT. Source hợp lệ: home, search, reco:home, reco:product, chat; device: mobile hoặc desktop.

`price` trong tracking là quan sát lịch sử phục vụ ước lượng sở thích, không phải giá bán hiện tại. Mặc định server lấy giá và thuộc tính sản phẩm từ SQL khi làm giàu sự kiện; không tin giá client gửi. Đây là ngoại lệ có chủ đích đối với quy tắc “Mongo không lưu giá”: product_details và carts không sao chép giá/tồn kho, còn sự kiện có thể chứa giá lịch sử. Checkout và recommendation vẫn đọc giá hiện tại từ SQL.

| Nguồn | Trách nhiệm |
| --- | --- |
| Client | PAGE_VIEW, PRODUCT_VIEW, PRODUCT_DWELL, SEARCH, FILTER, RECO_IMPRESSION, RECO_CLICK; WISHLIST nếu có tính năng |
| Service backend | ADD_TO_CART, REMOVE_FROM_CART, CHECKOUT_START, PURCHASE, CHAT_QUESTION; CONSULTATION_SUBMIT sau khi yêu cầu được lưu thành công |

Endpoint client không được ghi các loại dành cho server; tránh sự kiện mua hàng giả và đếm trùng. ADD_TO_CART/REMOVE_FROM_CART của giỏ guest local chưa có xác nhận server nên không tính như hành động giỏ Mongo đã thành công. PURCHASE mặc định biểu diễn tạo đơn thành công; doanh thu và trạng thái thanh toán phải lấy SQL, không coi sự kiện này là bằng chứng đã trả tiền. Cần gắn nhãn định nghĩa này trên dashboard.

## SDK React và API nhận lô

- `tracker.ts` chỉ hoạt động sau khi đồng ý theo dõi. Hàng đợi gửi POST `/api/track/events` mỗi 5 giây hoặc khi đủ 20 sự kiện; mỗi request tối đa 50. Có giới hạn hàng đợi và retry hữu hạn, không giữ dữ liệu vô hạn khi offline.
- PRODUCT_DWELL chỉ cộng thời gian trang chi tiết đang hiển thị; tạm dừng khi tab ẩn, kết thúc khi đổi sản phẩm/rời trang, tránh tính trùng khi lifecycle gọi lại.
- Khi tab ẩn hoặc rời trang, gửi nốt bằng navigator.sendBeacon. Beacon không đặt được Authorization Bearer tùy biến, nên lô cuối được tiếp nhận như guest bằng anonymousId, không nhận userId do client tự khai. Gộp danh tính xử lý riêng khi có xác thực; không hứa Beacon luôn được giao hoặc liên kết ngay với user.
- Nếu cần nhiều lô thì tách tối đa 50/lô và giới hạn tổng byte để phù hợp giới hạn gửi cuối phiên. Không coi giá trị true từ sendBeacon là xác nhận Mongo đã ghi thành công.
- API cho GUEST, rate limit IP; whitelist loại/source/device, validate UUID, số lượng/độ dài trường và tổng byte. Chọn mặc định thiết kế 64 KiB mỗi request, rate limit cấu hình bằng property. userId luôn lấy SecurityContext; DTO đầu vào không có trường userId.
- Server ghi nhận thời gian tiếp nhận; timestamp client chỉ được chấp nhận trong khoảng sai lệch cấu hình, tránh thời điểm tương lai làm sai TTL/điểm decay. Các ID/thuộc tính tham chiếu phải được kiểm tra, không tin category/brand từ client.
- Thêm eventId UUID ở hợp đồng triển khai để retry không nhân đôi sự kiện; server có quy tắc dedup riêng cho sự kiện nghiệp vụ. Đây là metadata bổ sung, không thay đổi ý nghĩa các trường bắt buộc.

## Consent, quyền riêng tư và danh tính

Banner consent xuất hiện lần đầu; mặc định chưa ghi cho đến khi đồng ý. Từ chối hoặc rút consent: ngừng SDK, xóa hàng đợi và server bỏ qua tracking, kể cả sự kiện phát từ service. Giao dịch nghiệp vụ vẫn chạy và được lưu ở bảng nghiệp vụ; consent chỉ điều khiển bản ghi tracking. Không coi gửi event tự nó là bằng chứng consent; cơ chế lưu/xác nhận consent phải được triển khai cho cả guest và user.

Page/referrer chỉ lưu đường dẫn đã loại query/fragment nhạy cảm; keyword và userAgent giới hạn độ dài, lọc dữ liệu cá nhân. CHAT_QUESTION chỉ ghi hành vi/metadata đã làm sạch, không mặc định chép nguyên prompt có thể chứa SĐT/email. IP dùng cho rate limit, không thêm vào document hành vi theo mặc định.

Khi đăng nhập, client gửi anonymousId. Server chỉ gán các sự kiện chưa có userId sang principal hiện tại; không ghi đè sự kiện của tài khoản khác. UUID không phải bí mật hoặc bằng chứng sở hữu: cần ràng buộc anonymousId với trình duyệt bằng bằng chứng do server cấp trước khi cho phép cập nhật hàng loạt. Không chỉ nhận UUID tùy ý rồi updateMany. Cơ chế bằng chứng cụ thể được chốt khi triển khai auth/tracking; không dùng quyền sở hữu giả định để mở quyền đọc dữ liệu.

Đăng xuất/chuyển tài khoản cần quay vòng anonymousId và sessionId để không gán hành vi tài khoản A sang B trên cùng trình duyệt. Các event đến muộn từ Beacon cần tuân theo ràng buộc danh tính đã xác minh, không tự gán cho tài khoản đăng nhập gần nhất.

DELETE `/api/me/tracking` xóa user_events và user_profiles của principal, không nhận userId đích từ client. Quyền này áp dụng cho mọi tài khoản đã xác thực đối với dữ liệu của chính mình. Guest chưa có principal cần luồng xóa theo anonymousId kèm bằng chứng sở hữu; đường dẫn/cơ chế xác thực luồng guest chưa được yêu cầu cụ thể. Không cho xóa chỉ bằng UUID. Khi xóa, phối hợp với scheduler để profile không bị tạo lại từ batch cũ; việc xóa lịch sử không tự thay thế thao tác rút consent.

## Index

Sửa tên trường index từ `type` trong đặc tả trước sang `eventType` để khớp document hiện tại:

- `{ userId: 1, ts: 1 }`.
- `{ anonymousId: 1, ts: 1 }`.
- `{ eventType: 1, ts: 1 }`.
- TTL riêng `{ ts: 1 }`, 180 ngày, 15552000 giây; ts lưu BSON date.
- `user_profiles`: `{ userId: 1 }` unique sparse. Nếu triển khai profile guest, dùng khóa anonymousId riêng; không tạo nhiều profile guest có userId null trong unique sparse index.

## Tổng hợp hồ sơ

`score = Σ weight(eventType) × exp(-ln(2) × ageDays / 14)`.

Trọng số nằm trong application.properties, không hard-code: PRODUCT_VIEW (VIEW) = 1; SEARCH = 1.5; RECO_CLICK = 2; ADD_TO_CART = 4; PURCHASE = 6; REMOVE_FROM_CART = -1. Các loại chưa có trọng số mặc định 0 để không vô tình đếm PAGE_VIEW/PRODUCT_DWELL thành lần xem bổ sung. SEARCH không có product/category/brand đã xác định chỉ đóng góp topKeywords, không tự suy đoán hãng hoặc danh mục.

Profile gồm categoryScores, brandScores, typeScores, priceRange, topKeywords, recentProductIds (20 sản phẩm phân biệt gần nhất), cùng metadata thời điểm tổng hợp/checkpoint. categoryScores/brandScores/typeScores dùng ID chuẩn; priceRange ước lượng từ giá lịch sử của sản phẩm đã xem/mua, không lấy từ giá do client khai.

Chọn lịch mặc định mỗi 5 phút, chỉ tìm user có sự kiện mới; tính lại sau PURCHASE khi đơn SQL đã commit và event đã ghi Mongo. Không gọi provider AI trên đường ghi tracking.

Mỗi lần tổng hợp tính lại từ tập sự kiện trong cửa sổ giữ lại thay vì cộng dồn thiếu kiểm soát; cập nhật checkpoint theo snapshot đã xử lý để không bỏ sự kiện đến trong lúc chạy. Với user không có sự kiện mới, profile vẫn cần decay khi đọc từ thời điểm tổng hợp; nếu không điểm sẽ bị đóng băng. Các nhóm điểm có cùng half-life có thể decay bằng cùng hệ số; trường recentProductIds/keyword cần loại dữ liệu hết cửa sổ khi đọc hoặc trong đợt làm sạch. Không tuyên bố checkpoint/scheduler là giao dịch xuyên SQL và Mongo.

Tracking lỗi sau commit PURCHASE không làm đơn thất bại; ghi log có cấu trúc, không lộ PII. Cơ chế giao sự kiện bền vững/retry chưa triển khai; dashboard tracking không thay thế báo cáo giao dịch SQL.

## Aggregation cho ADMIN

Chỉ ADMIN truy cập dưới `/api/admin/analytics/**`; dùng MongoTemplate aggregation pipeline, không tải toàn bộ events về Java rồi thống kê. Validate khoảng ngày, phân trang và timezone hiển thị Asia/Ho_Chi_Minh.

| Chỉ số | Định nghĩa thiết kế |
| --- | --- |
| Top sản phẩm xem | Match PRODUCT_VIEW theo thời gian, group productId, đếm, sort giảm, limit; ghép tên hiện tại từ SQL |
| Top từ khóa | Match SEARCH, keyword đã trim/chuẩn hóa và không rỗng, group keyword, sort/limit |
| Phễu | PRODUCT_VIEW → ADD_TO_CART → CHECKOUT_START → PURCHASE; đếm phiên có các bước theo thứ tự thời gian. Đây là funnel theo phiên, chưa phải attribution theo từng sản phẩm |
| CTR | RECO_CLICK / RECO_IMPRESSION trong cùng khoảng thời gian/source; mẫu số 0 trả 0 kèm số đếm. Impression tính mỗi sản phẩm được hiển thị thực sự, click chỉ phát một lần mỗi thao tác; có thể bổ sung mã lượt gợi ý để liên kết attribution |
| Phiên mỗi ngày | Đếm sessionId phân biệt theo ngày địa phương; định nghĩa phiên mặc định kết thúc sau 30 phút không hoạt động, không coi user/anonymousId là sessionId |

Funnel tracking có thể thiếu bước do consent, Beacon thất bại hoặc mất sự kiện; công bố đây là thống kê hành vi quan sát được. Các tổng số đơn/tiền chính thức đọc SQL.

## Tiêu chí kiểm thử khi triển khai

- Event thực sự tồn tại trong Mongo sau request hợp lệ; không chỉ xuất hiện trong log hoặc bộ nhớ.
- Batch 51, UUID sai, loại ngoài whitelist, payload quá lớn và userId giả bị từ chối theo hợp đồng API; server-only event không được ghi qua endpoint client.
- Không consent thì không ghi event ở cả client và service; định danh/lịch sử không chứa PII từ URL hoặc chat.
- Rotation danh tính và merge không ghi đè user khác; xóa tracking đúng chủ và không bị scheduler khôi phục.
- Retry không nhân đôi; timestamp/TTL đúng; decay sau 14 ngày còn một nửa, trọng số âm và user có event mới được xử lý đúng.
- Pipeline có fixture kiểm tra thứ tự funnel, CTR mẫu số 0, phiên qua ranh giới ngày và quyền ADMIN.
