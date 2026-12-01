# 🏍️ JetJet MotoShop — Hướng dẫn Git cho nhóm (5 thành viên)

> **Mục tiêu:** Mỗi thành viên push lên branch riêng → có lịch sử commit cá nhân → merge vào `main`

---

## 📋 Phân công nhanh

| Thành viên | Script cần chạy | Module |
|---|---|---|
| **Member 1** | `member1-product-catalog.ps1` | Sản phẩm, Danh mục, Kho hàng |
| **Member 2** | `member2-cart-order.ps1` | Giỏ hàng, Đặt hàng, Thanh toán |
| **Member 3** | `member3-security-user.ps1` | Người dùng, JWT, Bảo mật |
| **Member 4** | `member4-promotion-review-sales.ps1` | Khuyến mãi, Đánh giá, Bán hàng |
| **Member 5** | `member5-config-ai-infra.ps1` | Cấu hình, AI, Docker, DB, Docs |

---

## 🚀 BƯỚC 1 — Trưởng nhóm: Tạo repo GitHub và push lần đầu

> Chỉ làm **1 lần duy nhất**, trước khi các thành viên clone.

### 1.1. Tạo repo trên GitHub

1. Vào [github.com/new](https://github.com/new)
2. Đặt tên repo: `jetjetmotoshop`
3. Chọn **Private** (hoặc Public tùy nhóm)
4. **KHÔNG** tick "Add README" hay ".gitignore"
5. Nhấn **Create repository**
6. Copy URL dạng: `https://github.com/ten-ban/jetjetmotoshop.git`

### 1.2. Mời thành viên vào repo

1. Vào repo → **Settings** → **Collaborators** → **Add people**
2. Nhập username GitHub của từng thành viên → gửi lời mời

### 1.3. Push code lần đầu (chạy script setup)

```powershell
# Mở PowerShell, CD vào thư mục dự án
cd D:\WWW\chuanbidoan\jetjetmotoshop

# Cho phép chạy script
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass

# Chạy script setup
.\tools\git-scripts\00-team-lead-setup.ps1
```

> Script sẽ hỏi URL repo và email GitHub, rồi tự push branch `main`.

---

## 🧑‍💻 BƯỚC 2 — Thành viên: Chuẩn bị code và chạy script

> [!IMPORTANT]
> Vì toàn bộ code hiện đang nằm trên máy của Trưởng nhóm (chưa push lên `main`), nếu bạn chỉ `git clone` từ GitHub về thì sẽ **chưa có code để commit**.
> Chọn **1 trong 2 cách** sau để lấy code về máy trước khi chạy script:
> - **Cách A (Khuyên dùng):** Trưởng nhóm nén thư mục `jetjetmotoshop` (bỏ `.cache`, `backend/target`, `tools/web/node_modules`) gửi cho 4 bạn còn lại giải nén ra máy.
> - **Cách B:** Làm trực tiếp trên máy Trưởng nhóm (hoặc từng bạn `git clone` rồi copy đè folder code từ Trưởng nhóm vào).

### 2.1. Mở PowerShell tại thư mục dự án

```powershell
cd D:\duong-dan-toi\jetjetmotoshop
```

### 2.2. Cấu hình tên và email Git (quan trọng để GitHub tính commit cho đúng người!)

```powershell
git config user.name "Nguyen Van A"       # Tên thật của bạn
git config user.email "a@email.com"       # ĐÚNG email tài khoản GitHub của bạn!
```

> [!WARNING]
> Nếu dùng chung máy với Trưởng nhóm, nhớ chạy lại `git config user.name` và `git config user.email` thành thông tin của bạn TRƯỚC khi chạy script!

### 2.3. Cho phép chạy script

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
```

### 2.4. Chạy script tương ứng

```powershell
# Member 1
.\tools\git-scripts\member1-product-catalog.ps1

# Member 2
.\tools\git-scripts\member2-cart-order.ps1

# Member 3
.\tools\git-scripts\member3-security-user.ps1

# Member 4
.\tools\git-scripts\member4-promotion-review-sales.ps1

# Member 5 (chạy CUỐI CÙNG, hoặc từ máy gốc vì có bước reset staged files)
.\tools\git-scripts\member5-config-ai-infra.ps1
```

> Script sẽ tự động:
> - ✅ Tạo branch riêng của bạn
> - ✅ Commit từng nhóm file nhỏ (6–9 commit)
> - ✅ Push lên GitHub

---

## 🔀 BƯỚC 3 — Merge vào main (Pull Request)

Sau khi mỗi người đã push branch của mình:

### Cách 1: Dùng Pull Request (Khuyến nghị ✅)

1. Vào repo GitHub → tab **Pull requests** → **New pull request**
2. Chọn: `base: main` ← `compare: feature/memberX-...`
3. Điền tiêu đề, nhấn **Create pull request**
4. Trưởng nhóm review và nhấn **Merge pull request**

**Thứ tự merge quan trọng:**
```
1. feature/member3-security-user       ← merge đầu tiên (nền tảng bảo mật)
2. feature/member1-product-catalog     ← merge thứ hai
3. feature/member2-cart-order          ← merge thứ ba
4. feature/member4-promotion-review-sales ← merge thứ tư
5. feature/member5-config-ai-infra     ← merge CUỐI CÙNG (có pom.xml, config, DB)
```

### Cách 2: Trưởng nhóm merge tự động bằng script

```powershell
cd D:\WWW\chuanbidoan\jetjetmotoshop
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\tools\git-scripts\99-team-lead-merge-all.ps1
```

---

## ❓ Xử lý sự cố thường gặp

### Lỗi: `fatal: branch already exists`
```powershell
# Script đã tự xử lý, bỏ qua. Nếu vẫn lỗi:
git checkout feature/member1-product-catalog
```

### Lỗi: `error: failed to push some refs`
```powershell
# Xảy ra khi remote đã có commits khác. Chạy:
git pull origin feature/member1-product-catalog --rebase
git push origin feature/member1-product-catalog
```

### Lỗi: `Please tell me who you are`
```powershell
# Chưa cấu hình tên/email:
git config user.name "Ten cua ban"
git config user.email "email@gmail.com"
```

### Lỗi: `Authentication failed`
> GitHub đã tắt xác thực bằng password. Cần dùng **Personal Access Token (PAT)**:
> 1. Vào GitHub → Avatar → **Settings** → **Developer settings** → **Personal access tokens** → **Generate new token**
> 2. Tick quyền: `repo`
> 3. Copy token, dùng thay password khi git hỏi

### Script báo `[SKIP]` cho nhiều file
> Bình thường nếu file đó thuộc phần của người khác. Script chỉ commit file thực sự tồn tại trên máy bạn.

### Có conflict khi merge
```powershell
# Mở file conflict, sửa tay rồi:
git add <file-bi-conflict>
git commit -m "fix: resolve merge conflict"
```

---

## 📊 Kết quả mong đợi sau khi hoàn thành

```
main
├── merge: integrate member3 (Security & User)
│   ├── feat: add auth/user DTOs, REST and page controllers
│   ├── feat: configure Spring Security with rate limiting
│   ├── feat: implement JWT service and authentication filter
│   └── feat: add User entity with roles and refresh token
│
├── merge: integrate member1 (Product & Catalog)
│   ├── feat: add shop and product admin templates
│   ├── feat: add product DTOs and REST controllers
│   ├── feat: implement product core and inventory services
│   └── feat: add core product domain entities
│
├── merge: integrate member2 (Cart & Order)
│   └── ...6 commits...
│
├── merge: integrate member4 (Promotion & Review)
│   └── ...6 commits...
│
└── merge: integrate member5 (Config & AI)
    └── ...9 commits...
```

---

> 💡 **Tip:** Nếu giảng viên yêu cầu xem ai làm gì, có thể dùng lệnh:
> ```bash
> git log --oneline --author="Nguyen Van A"
> ```
