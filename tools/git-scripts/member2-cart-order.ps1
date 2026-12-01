# ============================================================
# SCRIPT DÀNH CHO MEMBER 2: Giỏ hàng & Đặt hàng
# Branch: feature/member2-cart-order
#
# FILES PHỤ TRÁCH (thực tế từ git status):
#   entity: Order, OrderItem, OrderStatus, OrderType, AppliedPromotion,
#           OutboxEvent, Refund, ReturnRequest
#   document: Cart
#   cart/: GuestCart (package riêng)
#   mongo: CartRepository
#   repository: OrderRepository, OrderItemRepository
#   service: CartService, CartStore, WebCartService, CheckoutService,
#            OrderService, OrderAfterCommit, OrderPlacedEvent, OrderTools,
#            ReservationExpiryService, OutboxWorker, CommerceOperationsService,
#            DocumentIds
#   api: CartController → đã xóa (thay bằng CommerceController),
#        OrderController → đã xóa, CommerceController, api/admin/AdminOrderController → đã xóa
#   dto: CartDto, CartRequests, CartItemForm, CheckoutForm (không phải CheckoutRequest),
#        OrderDto, OrderSummaryDto, PageResponse, AddressForm, MoneyForm
#   templates: cart/view, order/checkout, order/list, order/detail,
#              order/documents, order/quote, admin/order, admin/orders
# ============================================================

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "  MEMBER 2 - Cart & Order Git Script     " -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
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

Write-Host "[1] Tao branch feature/member2-cart-order..." -ForegroundColor Magenta
git checkout -b feature/member2-cart-order 2>$null
if ($LASTEXITCODE -ne 0) {
    git checkout feature/member2-cart-order
}

# COMMIT 1: Cart document & entity
Write-Host "`n[2] Commit 1/6 - Cart Document & Guest Cart..." -ForegroundColor Magenta
Commit-Files -Message "feat: add Cart MongoDB document and GuestCart support" -Files @(
    "backend/src/main/java/vn/motoshop/document/Cart.java",
    "backend/src/main/java/vn/motoshop/cart/GuestCart.java",
    "backend/src/main/java/vn/motoshop/mongo/CartRepository.java"
)

# COMMIT 2: Order entities
Write-Host "`n[3] Commit 2/6 - Order Entities..." -ForegroundColor Magenta
Commit-Files -Message "feat: add Order, OrderItem, status enums and related entities" -Files @(
    "backend/src/main/java/vn/motoshop/entity/Order.java",
    "backend/src/main/java/vn/motoshop/entity/OrderItem.java",
    "backend/src/main/java/vn/motoshop/entity/OrderStatus.java",
    "backend/src/main/java/vn/motoshop/entity/OrderType.java",
    "backend/src/main/java/vn/motoshop/entity/AppliedPromotion.java",
    "backend/src/main/java/vn/motoshop/entity/OutboxEvent.java",
    "backend/src/main/java/vn/motoshop/entity/Refund.java",
    "backend/src/main/java/vn/motoshop/entity/ReturnRequest.java",
    "backend/src/main/java/vn/motoshop/repository/OrderRepository.java",
    "backend/src/main/java/vn/motoshop/repository/OrderItemRepository.java"
)

# COMMIT 3: Cart & Checkout services
Write-Host "`n[4] Commit 3/6 - Cart and Checkout Services..." -ForegroundColor Magenta
Commit-Files -Message "feat: implement cart management and checkout flow" -Files @(
    "backend/src/main/java/vn/motoshop/service/CartService.java",
    "backend/src/main/java/vn/motoshop/service/CartStore.java",
    "backend/src/main/java/vn/motoshop/service/WebCartService.java",
    "backend/src/main/java/vn/motoshop/service/CheckoutService.java"
)

# COMMIT 4: Order services
Write-Host "`n[5] Commit 4/6 - Order Services..." -ForegroundColor Magenta
Commit-Files -Message "feat: implement order service, outbox worker and commerce operations" -Files @(
    "backend/src/main/java/vn/motoshop/service/OrderService.java",
    "backend/src/main/java/vn/motoshop/service/OrderAfterCommit.java",
    "backend/src/main/java/vn/motoshop/service/OrderPlacedEvent.java",
    "backend/src/main/java/vn/motoshop/service/OrderTools.java",
    "backend/src/main/java/vn/motoshop/service/ReservationExpiryService.java",
    "backend/src/main/java/vn/motoshop/service/OutboxWorker.java",
    "backend/src/main/java/vn/motoshop/service/CommerceOperationsService.java",
    "backend/src/main/java/vn/motoshop/service/DocumentIds.java"
)

# COMMIT 5: DTOs & Controllers
Write-Host "`n[6] Commit 5/6 - DTOs and Controllers..." -ForegroundColor Magenta
Commit-Files -Message "feat: add cart/order DTOs, forms and commerce controllers" -Files @(
    "backend/src/main/java/vn/motoshop/dto/CartDto.java",
    "backend/src/main/java/vn/motoshop/dto/CartRequests.java",
    "backend/src/main/java/vn/motoshop/dto/CartItemForm.java",
    "backend/src/main/java/vn/motoshop/dto/CheckoutForm.java",
    "backend/src/main/java/vn/motoshop/dto/OrderDto.java",
    "backend/src/main/java/vn/motoshop/dto/OrderSummaryDto.java",
    "backend/src/main/java/vn/motoshop/dto/PageResponse.java",
    "backend/src/main/java/vn/motoshop/dto/AddressForm.java",
    "backend/src/main/java/vn/motoshop/dto/MoneyForm.java",
    "backend/src/main/java/vn/motoshop/api/CommerceController.java",
    "backend/src/main/java/vn/motoshop/controller/OrderPageController.java",
    "backend/src/main/java/vn/motoshop/controller/CartPageController.java"
)

# COMMIT 6: Templates
Write-Host "`n[7] Commit 6/6 - Cart and Order Templates..." -ForegroundColor Magenta
Commit-Files -Message "feat: add cart, checkout and order management templates" -Files @(
    "backend/src/main/resources/templates/cart/view.html",
    "backend/src/main/resources/templates/order/checkout.html",
    "backend/src/main/resources/templates/order/list.html",
    "backend/src/main/resources/templates/order/detail.html",
    "backend/src/main/resources/templates/order/documents.html",
    "backend/src/main/resources/templates/order/quote.html",
    "backend/src/main/resources/templates/admin/order.html",
    "backend/src/main/resources/templates/admin/orders.html"
)

Write-Host "`n[PUSH] Dang push branch len GitHub..." -ForegroundColor Magenta
git push -u origin feature/member2-cart-order

Write-Host "`n========================================" -ForegroundColor Green
Write-Host "  XONG! Branch member2 da duoc push!  " -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host "-> Vao GitHub tao Pull Request de merge vao main" -ForegroundColor Yellow
