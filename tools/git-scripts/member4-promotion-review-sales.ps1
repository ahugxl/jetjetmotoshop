# ============================================================
# SCRIPT DÀNH CHO MEMBER 4: Khuyến mãi, Đánh giá & Bán hàng
# Branch: feature/member4-promotion-review-sales
#
# FILES PHỤ TRÁCH (thực tế từ git status):
#   entity: Promotion, WarrantyClaim, VehicleAssignment, VehicleUnit,
#           AdminQuote, ChatOrderDraft, EventType
#   document: Review, WishlistItem
#   mongo: ReviewRepository
#   service: ReviewService, PromotionPricing, NegotiatedQuoteService,
#            StoreBusinessService, CounterSalesService, WishlistService,
#            SaleDocumentsService, SalesDashboardService, BusinessQueryService
#   api: ReviewManagementController, WishlistController, CounterSalesController,
#        StoreController, SaleDocumentsController, ChatOrderController,
#        LifecycleController, admin/AdminOrderController → đã xóa
#   controller: CustomerBusinessController, FeedbackController,
#               admin/BusinessAdminController, admin/AdminPageController,
#               admin/ReferencePageController
#   dto: ReviewDto, ReviewForm, ManagedReviewDto, PromotionForm, QuoteForm,
#        ReturnForm, WarrantyForm, CounterSaleForm, CounterLineForm, SalesDashboard,
#        ReferenceForm
#   templates: admin/business, admin/balance, admin/dashboard,
#              admin/analytics, admin/references, fragments/business
# ============================================================

Write-Host "======================================================" -ForegroundColor Cyan
Write-Host "  MEMBER 4 - Promotion, Review & Sales Git Script    " -ForegroundColor Cyan
Write-Host "======================================================" -ForegroundColor Cyan
Write-Host ""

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

if (!(Test-Path "backend/pom.xml") -and !(Test-Path "backend\pom.xml")) {
    Write-Host "[LOI] Ban phai CD vao thu muc goc du an truoc!" -ForegroundColor Red
    exit 1
}

# Clear old staging before selecting this member's files; keep working files intact.
Write-Host "[0] Bo staged cu (giu nguyen code)..." -ForegroundColor DarkCyan
git restore --staged -- .
if ($LASTEXITCODE -ne 0) {
    throw "Khong bo staged duoc. Script dung lai, chua commit/push."
}
Write-Host "  [OK] Da bo staged. Code van giu nguyen." -ForegroundColor Green

Write-Host "[1] Tao branch feature/member4-promotion-review-sales..." -ForegroundColor Magenta
git checkout -b feature/member4-promotion-review-sales 2>$null
if ($LASTEXITCODE -ne 0) {
    git checkout feature/member4-promotion-review-sales
}

# COMMIT 1: Promotion entities & pricing
Write-Host "`n[2] Commit 1/6 - Promotion Entities and Pricing..." -ForegroundColor Magenta
Commit-Files -Message "feat: add Promotion entity and pricing logic" -Files @(
    "backend/src/main/java/vn/motoshop/entity/Promotion.java",
    "backend/src/main/java/vn/motoshop/service/PromotionPricing.java",
    "backend/src/main/java/vn/motoshop/dto/PromotionForm.java"
)

# COMMIT 2: Review system
Write-Host "`n[3] Commit 2/6 - Review System..." -ForegroundColor Magenta
Commit-Files -Message "feat: add Review document, repository and service" -Files @(
    "backend/src/main/java/vn/motoshop/document/Review.java",
    "backend/src/main/java/vn/motoshop/mongo/ReviewRepository.java",
    "backend/src/main/java/vn/motoshop/service/ReviewService.java",
    "backend/src/main/java/vn/motoshop/dto/ReviewDto.java",
    "backend/src/main/java/vn/motoshop/dto/ReviewForm.java",
    "backend/src/main/java/vn/motoshop/dto/ManagedReviewDto.java",
    "backend/src/main/java/vn/motoshop/api/ReviewManagementController.java"
)

# COMMIT 3: Wishlist
Write-Host "`n[4] Commit 3/6 - Wishlist Feature..." -ForegroundColor Magenta
Commit-Files -Message "feat: add WishlistItem document and wishlist service" -Files @(
    "backend/src/main/java/vn/motoshop/document/WishlistItem.java",
    "backend/src/main/java/vn/motoshop/service/WishlistService.java",
    "backend/src/main/java/vn/motoshop/api/WishlistController.java",
    "backend/src/main/java/vn/motoshop/controller/FeedbackController.java"
)

# COMMIT 4: Counter Sales, Quote, Warranty
Write-Host "`n[5] Commit 4/6 - Counter Sales, Quote and Warranty..." -ForegroundColor Magenta
Commit-Files -Message "feat: implement counter sales, quote negotiation and warranty" -Files @(
    "backend/src/main/java/vn/motoshop/entity/WarrantyClaim.java",
    "backend/src/main/java/vn/motoshop/entity/VehicleAssignment.java",
    "backend/src/main/java/vn/motoshop/entity/VehicleUnit.java",
    "backend/src/main/java/vn/motoshop/entity/AdminQuote.java",
    "backend/src/main/java/vn/motoshop/entity/ChatOrderDraft.java",
    "backend/src/main/java/vn/motoshop/entity/EventType.java",
    "backend/src/main/java/vn/motoshop/service/CounterSalesService.java",
    "backend/src/main/java/vn/motoshop/service/NegotiatedQuoteService.java",
    "backend/src/main/java/vn/motoshop/service/StoreBusinessService.java",
    "backend/src/main/java/vn/motoshop/api/CounterSalesController.java",
    "backend/src/main/java/vn/motoshop/api/StoreController.java",
    "backend/src/main/java/vn/motoshop/api/ChatOrderController.java",
    "backend/src/main/java/vn/motoshop/api/LifecycleController.java",
    "backend/src/main/java/vn/motoshop/service/LifecycleService.java",
    "backend/src/main/java/vn/motoshop/dto/CounterSaleForm.java",
    "backend/src/main/java/vn/motoshop/dto/CounterLineForm.java",
    "backend/src/main/java/vn/motoshop/dto/QuoteForm.java",
    "backend/src/main/java/vn/motoshop/dto/ReturnForm.java",
    "backend/src/main/java/vn/motoshop/dto/WarrantyForm.java"
)

# COMMIT 5: Sales Dashboard & Reports
Write-Host "`n[6] Commit 5/6 - Sales Dashboard and Reports..." -ForegroundColor Magenta
Commit-Files -Message "feat: add sales dashboard, documents and business query services" -Files @(
    "backend/src/main/java/vn/motoshop/service/SalesDashboardService.java",
    "backend/src/main/java/vn/motoshop/service/SaleDocumentsService.java",
    "backend/src/main/java/vn/motoshop/service/BusinessQueryService.java",
    "backend/src/main/java/vn/motoshop/api/SaleDocumentsController.java",
    "backend/src/main/java/vn/motoshop/controller/CustomerBusinessController.java",
    "backend/src/main/java/vn/motoshop/controller/admin/BusinessAdminController.java",
    "backend/src/main/java/vn/motoshop/controller/admin/AdminPageController.java",
    "backend/src/main/java/vn/motoshop/controller/admin/ReferencePageController.java",
    "backend/src/main/java/vn/motoshop/service/ReferenceAdminService.java",
    "backend/src/main/java/vn/motoshop/service/ReferenceService.java",
    "backend/src/main/java/vn/motoshop/dto/SalesDashboard.java",
    "backend/src/main/java/vn/motoshop/dto/ReferenceForm.java"
)

# COMMIT 6: Templates
Write-Host "`n[7] Commit 6/6 - Business and Sales Templates..." -ForegroundColor Magenta
Commit-Files -Message "feat: add business, sales dashboard and analytics templates" -Files @(
    "backend/src/main/resources/templates/admin/business.html",
    "backend/src/main/resources/templates/admin/balance.html",
    "backend/src/main/resources/templates/admin/dashboard.html",
    "backend/src/main/resources/templates/admin/analytics.html",
    "backend/src/main/resources/templates/admin/references.html",
    "backend/src/main/resources/templates/fragments/business.html"
)

Write-Host "`n[PUSH] Dang push branch len GitHub..." -ForegroundColor Magenta
git push -u origin feature/member4-promotion-review-sales

Write-Host "`n========================================" -ForegroundColor Green
Write-Host "  XONG! Branch member4 da duoc push!  " -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host "-> Vao GitHub tao Pull Request de merge vao main" -ForegroundColor Yellow
