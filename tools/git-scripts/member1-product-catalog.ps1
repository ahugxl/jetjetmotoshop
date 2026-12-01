# ============================================================
# SCRIPT DÀNH CHO MEMBER 1: Quản lý Sản phẩm & Danh mục
# Branch: feature/member1-product-catalog
#
# FILES PHỤ TRÁCH (thực tế từ git status):
#   entity: Product, Category, Brand, ProductStatus, ProductType,
#           ProductVariant, ProductColorStock, PriceHistory, StockMovement
#   repository: ProductRepository, CategoryRepository, BrandRepository,
#               ProductVariantRepository, ProductColorStockRepository
#   mongo: ProductDetailsRepository
#   document: ProductDetails
#   service: ProductCoreService, ProductDetailsService, ProductFacade,
#            ProductColorService, ProductChangedEvent, InventoryService,
#            ProductImporter, ProductImportRunner, ProductIndexer,
#            ProductTools, SelectionService, MediaService
#   api: ProductController, PublicMediaController, admin/ProductImportController,
#        admin/MediaController
#   controller: admin/ProductPageController, ShopController
#   dto: ProductDto, ProductRequest, ProductForm, ProductColor,
#        ProductImportRecord, StockForm, StockReceiptForm, VariantForm, ImportReport
#   templates: shop/home, shop/index, shop/detail, shop/info,
#              admin/products, admin/product-form
#   static: art/*, images/*
# ============================================================

Write-Host "============================================" -ForegroundColor Cyan
Write-Host "  MEMBER 1 - Product & Catalog Git Script  " -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host ""

# --- Hàm commit an toàn: chỉ add file tồn tại ---
function Commit-Files {
    param([string[]]$Files, [string]$Message)
    $found = $Files | Where-Object { Test-Path $_ }
    if ($found.Count -eq 0) {
        Write-Host "  [SKIP] Khong co file nao ton tai cho: $Message" -ForegroundColor Yellow
        return
    }
    foreach ($f in $found) { git add -- $f }
    $staged = git diff --cached --name-only
    if ($staged) {
        git commit -m $Message
        Write-Host "  [OK] $Message" -ForegroundColor Green
    } else {
        Write-Host "  [SKIP] Khong co gi moi de commit: $Message" -ForegroundColor DarkYellow
    }
}

# --- Kiểm tra đang ở đúng thư mục ---
if (!(Test-Path "backend/pom.xml") -and !(Test-Path "backend\pom.xml")) {
    Write-Host "[LOI] Ban phai CD vao thu muc goc du an truoc!" -ForegroundColor Red
    Write-Host "      Vi du: cd D:\WWW\chuanbidoan\jetjetmotoshop" -ForegroundColor Yellow
    exit 1
}

# --- Tạo/chuyển branch ---
# Clear old staging before selecting this member's files; keep working files intact.
Write-Host "[0] Bo staged cu (giu nguyen code)..." -ForegroundColor DarkCyan
git restore --staged -- .
if ($LASTEXITCODE -ne 0) {
    throw "Khong bo staged duoc. Script dung lai, chua commit/push."
}
Write-Host "  [OK] Da bo staged. Code van giu nguyen." -ForegroundColor Green

Write-Host "[1] Tao branch feature/member1-product-catalog..." -ForegroundColor Magenta
git checkout -b feature/member1-product-catalog 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Host "  Branch da ton tai, chuyen sang..." -ForegroundColor Yellow
    git checkout feature/member1-product-catalog
}

# --- COMMIT 1: Entity lõi ---
Write-Host "`n[2] Commit 1/6 - Core Product Entities..." -ForegroundColor Magenta
Commit-Files -Message "feat: add core product domain entities (Product, Category, Brand)" -Files @(
    "backend/src/main/java/vn/motoshop/entity/Product.java",
    "backend/src/main/java/vn/motoshop/entity/Category.java",
    "backend/src/main/java/vn/motoshop/entity/Brand.java",
    "backend/src/main/java/vn/motoshop/entity/ProductStatus.java",
    "backend/src/main/java/vn/motoshop/entity/ProductType.java"
)

# --- COMMIT 2: Variant, Color & Stock entities ---
Write-Host "`n[3] Commit 2/6 - Variant, Color and Stock Entities..." -ForegroundColor Magenta
Commit-Files -Message "feat: add product variant, color stock and price history entities" -Files @(
    "backend/src/main/java/vn/motoshop/entity/ProductVariant.java",
    "backend/src/main/java/vn/motoshop/entity/PriceHistory.java",
    "backend/src/main/java/vn/motoshop/entity/StockMovement.java",
    "backend/src/main/java/vn/motoshop/dto/ProductColor.java"
)

# --- COMMIT 3: Repositories ---
Write-Host "`n[4] Commit 3/6 - Product Repositories..." -ForegroundColor Magenta
Commit-Files -Message "feat: add product, category, brand and stock repositories" -Files @(
    "backend/src/main/java/vn/motoshop/repository/ProductRepository.java",
    "backend/src/main/java/vn/motoshop/repository/CategoryRepository.java",
    "backend/src/main/java/vn/motoshop/repository/BrandRepository.java",
    "backend/src/main/java/vn/motoshop/repository/ProductVariantRepository.java",
    "backend/src/main/java/vn/motoshop/mongo/ProductDetailsRepository.java",
    "backend/src/main/java/vn/motoshop/document/ProductDetails.java"
)

# --- COMMIT 4: Services ---
Write-Host "`n[5] Commit 4/6 - Product Services..." -ForegroundColor Magenta
Commit-Files -Message "feat: implement product core, inventory and import services" -Files @(
    "backend/src/main/java/vn/motoshop/service/ProductCoreService.java",
    "backend/src/main/java/vn/motoshop/service/ProductDetailsService.java",
    "backend/src/main/java/vn/motoshop/service/ProductFacade.java",
    "backend/src/main/java/vn/motoshop/service/ProductColorService.java",
    "backend/src/main/java/vn/motoshop/service/ProductChangedEvent.java",
    "backend/src/main/java/vn/motoshop/service/InventoryService.java",
    "backend/src/main/java/vn/motoshop/service/ProductImporter.java",
    "backend/src/main/java/vn/motoshop/service/ProductImportRunner.java",
    "backend/src/main/java/vn/motoshop/service/ProductIndexer.java",
    "backend/src/main/java/vn/motoshop/service/ProductTools.java",
    "backend/src/main/java/vn/motoshop/service/SelectionService.java",
    "backend/src/main/java/vn/motoshop/service/MediaService.java"
)

# --- COMMIT 5: DTOs & Controllers ---
Write-Host "`n[6] Commit 5/6 - DTOs and Controllers..." -ForegroundColor Magenta
Commit-Files -Message "feat: add product DTOs, forms and REST/page controllers" -Files @(
    "backend/src/main/java/vn/motoshop/dto/ProductDto.java",
    "backend/src/main/java/vn/motoshop/dto/ProductRequest.java",
    "backend/src/main/java/vn/motoshop/dto/ProductForm.java",
    "backend/src/main/java/vn/motoshop/dto/ProductImportRecord.java",
    "backend/src/main/java/vn/motoshop/dto/StockForm.java",
    "backend/src/main/java/vn/motoshop/dto/StockReceiptForm.java",
    "backend/src/main/java/vn/motoshop/dto/VariantForm.java",
    "backend/src/main/java/vn/motoshop/dto/ImportReport.java",
    "backend/src/main/java/vn/motoshop/api/ProductController.java",
    "backend/src/main/java/vn/motoshop/api/PublicMediaController.java",
    "backend/src/main/java/vn/motoshop/api/admin/ProductImportController.java",
    "backend/src/main/java/vn/motoshop/api/admin/MediaController.java",
    "backend/src/main/java/vn/motoshop/controller/admin/ProductPageController.java",
    "backend/src/main/java/vn/motoshop/controller/ShopController.java"
)

# --- COMMIT 6: Templates & Static assets ---
Write-Host "`n[7] Commit 6/6 - Thymeleaf Templates and Static Assets..." -ForegroundColor Magenta
Commit-Files -Message "feat: add shop and product admin Thymeleaf templates" -Files @(
    "backend/src/main/resources/templates/shop/home.html",
    "backend/src/main/resources/templates/shop/index.html",
    "backend/src/main/resources/templates/shop/detail.html",
    "backend/src/main/resources/templates/shop/info.html",
    "backend/src/main/resources/templates/admin/products.html",
    "backend/src/main/resources/templates/admin/product-form.html"
)
Commit-Files -Message "feat: add product SVG artwork and static images" -Files @(
    "backend/src/main/resources/static/art",
    "backend/src/main/resources/static/images"
)

# --- Push ---
Write-Host "`n[PUSH] Dang push branch len GitHub..." -ForegroundColor Magenta
git push -u origin feature/member1-product-catalog

Write-Host "`n========================================" -ForegroundColor Green
Write-Host "  XONG! Branch member1 da duoc push!  " -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host "-> Vao GitHub tao Pull Request de merge vao main" -ForegroundColor Yellow
