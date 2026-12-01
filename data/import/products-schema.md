# Schema: data/import/products.json

Mỗi phần tử trong mảng JSON mô tả một sản phẩm cần nhập vào MotoShop.
`ProductImporter` đọc file này, validate từng bản ghi, rồi gọi `ProductFacade.save()`.

---

## Cấu trúc bản ghi

```jsonc
{
  // --- ĐỊNH DANH (bắt buộc) ---
  "sku": "HONDA-WAVE-ALPHA-110-2024",
  // Khóa idempotent. Chỉ chứa [A-Za-z0-9_-], tối đa 64 ký tự.
  // Chạy lại importer với cùng SKU sẽ CẬP NHẬT chứ không tạo bản trùng.

  "name": "Honda Wave Alpha 110 2024",
  // Tên hiển thị, tối đa 200 ký tự. Bắt buộc.

  // --- PHÂN LOẠI (bắt buộc) ---
  "brandSlug": "honda",
  // Slug của thương hiệu đã có trong bảng brand (ví dụ: honda, yamaha, suzuki, sym, piaggio, vinfast, kawasaki, kymco).
  // Importer sẽ báo lỗi nếu slug không tồn tại.

  "categorySlug": "xe-so",
  // Slug danh mục đã có trong bảng category:
  //   xe-so, xe-tay-ga, xe-con-tay, xe-dien,
  //   mu-bao-hiem, gang-tay, ao-mua, guong,
  //   khoa-chong-trom, nhot, lop, ac-quy, camera, gia-do-dien-thoai

  "productType": "MOTORBIKE",
  // Enum: "MOTORBIKE" | "ACCESSORY"

  // --- GIÁ & KHO (bắt buộc) ---
  "price": 18990000,
  // Giá bán lẻ (VNĐ). Số nguyên hoặc thập phân, >= 0.

  "stockQuantity": 15,
  // Số lượng tồn kho. Số nguyên >= 0.

  // --- ẢNH (tùy chọn) ---
  "thumbnailUrl": "/images/products/honda-wave-alpha-110-2024.jpg",
  // URL hoặc đường dẫn tương đối bắt đầu bằng "/" hoặc "https?://".
  // Đặt ảnh vào backend/src/main/resources/static/images/products/.

  "images": [
    "/images/products/honda-wave-alpha-110-2024.jpg"
  ],
  // Danh sách ảnh cho gallery Mongo. Tối đa 20 ảnh.
  // Quy tắc giống thumbnailUrl.

  // --- CHI TIẾT MONGO (tùy chọn nhưng nên có) ---
  "specs": {
    "engineCc": "110",
    "engineType": "4 thì, SOHC",
    "maxPowerKw": "5.5",
    "transmission": "Số tay 4 cấp",
    "fuelType": "Xăng",
    "fuelTankL": "3.7",
    "weightKg": "96",
    "seatHeightMm": "761",
    "fuelConsumptionL100km": "1.86"
  },
  // Map<String,String>. Key: [a-zA-Z][a-zA-Z0-9]{0,49}, Value: tối đa 500 ký tự.
  // Tối đa 50 cặp. Giá trị luôn là chuỗi (kể cả số).
  // Khóa gợi ý cho MOTORBIKE: engineCc, engineType, maxPowerKw, maxTorqueNm,
  //   transmission, fuelType, fuelTankL, weightKg, seatHeightMm,
  //   fuelConsumptionL100km, motorPowerW (xe điện), battery (xe điện)
  // Khóa gợi ý cho ACCESSORY: size, material, certification, weightG,
  //   viscosity (nhớt), volume (nhớt), innerFoam (mũ BH)

  "description": "Mô tả sản phẩm...",
  // HTML hoặc plaintext. Tối đa 20000 ký tự.

  "features": [
    "Tiêu thụ nhiên liệu 1.86 lít/100 km",
    "Động cơ eSP giảm ma sát"
  ],
  // Danh sách điểm nổi bật. Tối đa 30 mục, mỗi mục tối đa 300 ký tự.

  "colors": [
    {"name": "Đen Mờ", "code": "black", "hex": "#242831",
     "image": "/art/colors/scooter-black.svg",
     "gallery": ["/art/colors/scooter-black-detail.svg"]},
    {"name": "Đỏ Ánh Kim", "code": "red", "hex": "#bc303b",
     "image": "/art/colors/scooter-red.svg", "gallery": []}
  ],
  // Tối đa 20 màu; code ổn định, không đổi khi đổi tên/ảnh màu.
  // Bỏ hex/image hoặc dùng null nếu chưa có; gallery mặc định [].

  "compatibleModels": [],
  // Danh sách product_id (Long) của các xe MOTORBIKE ACTIVE mà phụ kiện này tương thích.
  // Chỉ dùng cho ACCESSORY. Để rỗng [] nếu không rõ.

  // --- NGUỒN GỐC (tùy chọn, dùng để ghi nhớ nguồn dữ liệu) ---
  "sourceUrl": "https://www.honda.com.vn/xe-may/wave-alpha",
  // URL nguồn thông số kỹ thuật. Không hotlink.

  "license": "Thông số kỹ thuật từ trang chính thức Honda Việt Nam – chỉ dùng mục đích học tập phi thương mại"
  // Ghi chú bản quyền / điều khoản sử dụng dữ liệu.
}
```

---

## Quy tắc validate (ProductImporter kiểm tra trước khi gọi Facade)

| Trường | Ràng buộc |
|---|---|
| `sku` | Bắt buộc, `[A-Za-z0-9_-]+`, ≤ 64 ký tự |
| `name` | Bắt buộc, ≤ 200 ký tự |
| `brandSlug` | Bắt buộc, phải tồn tại trong DB |
| `categorySlug` | Bắt buộc, phải tồn tại trong DB |
| `productType` | Bắt buộc, `MOTORBIKE` hoặc `ACCESSORY` |
| `price` | Bắt buộc, ≥ 0 |
| `stockQuantity` | Bắt buộc, ≥ 0 |
| `thumbnailUrl` | Tùy chọn; nếu có phải bắt đầu bằng `/` hoặc `https?://` |
| `specs` | Tùy chọn; ≤ 50 cặp; key `[a-zA-Z][a-zA-Z0-9]{0,49}` |
| `features` | Tùy chọn; ≤ 30 mục |
| `colors` | ≤20 object; name 1–80 ký tự; code duy nhất `[a-z0-9][a-z0-9_-]{0,39}`; hex `#RRGGBB` hoặc null; image URL ≤1000 ký tự hoặc null; gallery ≤20 URL |
| `images` (→ gallery) | Tùy chọn; ≤ 20 ảnh, mỗi URL hợp lệ |
| `compatibleModels` | Tùy chọn; nếu có, phải là ID sản phẩm MOTORBIKE ACTIVE |

---

## Slug tự động

Nếu không cung cấp `slug` trong JSON, importer tự sinh từ `name`:
- Lowercase
- Thay chữ có dấu → không dấu (tiếng Việt)
- Thay khoảng trắng và ký tự đặc biệt → `-`
- Bỏ dấu gạch ngang thừa đầu/cuối
- Nối thêm `-YYYYMM` nếu slug đã tồn tại

---

## Chạy importer

```bash
# Qua Maven (dev profile)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev \
  -Dspring-boot.run.arguments="--import.file=../data/import/products.json"

# Qua endpoint HTTP (cần JWT ADMIN)
POST /api/admin/import/products
Content-Type: application/json
Authorization: Bearer <JWT_ADMIN>

{"filePath": "../data/import/products.json"}
```

---

## Tải ảnh

Trước khi nhập, chạy script tải ảnh:

```bash
cd tools
python download_images.py --urls urls.txt --out ../backend/src/main/resources/static/images/products/
```

Format file `urls.txt`:
```
# sku | url_ảnh
HONDA-WAVE-ALPHA-110-2024 | https://example.com/wave-alpha.jpg
```

## Tương thích màu cũ và ảnh minh họa

Mongo `product_details.colors` cũ dạng `["Đen", "Đỏ"]` vẫn đọc được qua converter, trả object trong ProductDto; chỉ đọc không ghi lại document. Importer/HTTP mapper cũng chấp nhận chuỗi cũ và chuyển thành code xác định theo tên (Đen→black, Đỏ→red; tên khác slug + hash ổn định). Không dùng vị trí trong mảng làm code. Với dữ liệu nhập mới, luôn khai object và giữ code khi sửa tên/ảnh; mã đã xóa khiến giỏ chứa mã đó không còn khả dụng, khách cần chọn lại.

`images` vẫn là thư viện chung của sản phẩm. Màu có image/gallery riêng thì hiển thị riêng; thiếu thì dùng ảnh/thư viện mặc định. File `/art/colors/*.svg` do dự án tự vẽ, đổi cùng hình theo màu, chỉ là minh họa giữ chỗ. Không tải hoặc hotlink ảnh bản quyền; ảnh thật sẽ nhập URL hợp lệ sau khi có quyền sử dụng. Dữ liệu `products.json` cập nhật cục bộ, chưa chạy importer lên cloud trong lượt màu này.

## Tồn kho từng màu

Object màu bổ sung `stockQuantity` (số nguyên không âm, bắt buộc khi nhập sản phẩm có màu). Ví dụ:

```json
{"name":"Đỏ","code":"red","hex":"#bc303b","image":"/red.svg","gallery":[],"stockQuantity":5}
```

Server lấy tổng các màu làm `product.stock_quantity`, không dùng tổng đầu vào để phân chia tự động. `stockQuantity` cấp sản phẩm chỉ quyết định tồn kho của sản phẩm không màu. SQL giữ tồn kho từng màu; Mongo lưu metadata đã bỏ số lượng. Chuỗi màu cũ đọc được khi xem sản phẩm, nhưng không đủ dữ liệu để import tồn kho: cần đổi thành object có số lượng. Các số lượng trong `products.json` chỉ minh họa; không dùng làm kiểm kê thật.
