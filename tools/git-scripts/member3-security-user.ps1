# ============================================================
# SCRIPT DÀNH CHO MEMBER 3: Bảo mật & Người dùng
# Branch: feature/member3-security-user
#
# FILES PHỤ TRÁCH (thực tế từ git status):
#   entity: User, UserRole, RefreshToken, Address
#   document: UserProfile, UserEvent
#   exception: ApiException (thực tế nằm trong package exception/)
#   repository: UserRepository, RefreshTokenRepository
#   security/: SecurityConfig, JwtService, JwtAuthenticationFilter,
#              AuthRequestFilter, CustomUserDetailsService, ShopPrincipal,
#              CurrentUser, SecurityErrorHandler, SessionAccountFilter,
#              WebLoginRateFilter, AuthRateLimiter, ApiAccessPolicy,
#              ChatGuard, ChatLimits, TrackingRateLimiter, TrackingRequestFilter
#   service: AuthService, RefreshTokenService, UserAdminService,
#            AccountSecurityService, DemoUserSeeder,
#            ProfileBuilder, ProfileCalculator, ProfileScheduler
#   api: AuthController, AccountSecurityController, UserController,
#        admin/AdminUserController → đã xóa (thay bằng UserController)
#   controller: AccountController, AccountSecurityPageController
#   dto: UserDto, LoginRequest, RegisterRequest, RegisterForm, ProfileForm,
#        PasswordForm, TokenResponse
#   templates: account/login, account/register, account/profile,
#              account/password, account/business, admin/users,
#              error/404, error/500
# ============================================================

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "  MEMBER 3 - Security & User Git Script  " -ForegroundColor Cyan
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

Write-Host "[1] Tao branch feature/member3-security-user..." -ForegroundColor Magenta
git checkout -b feature/member3-security-user 2>$null
if ($LASTEXITCODE -ne 0) {
    git checkout feature/member3-security-user
}

# COMMIT 1: User & Token entities
Write-Host "`n[2] Commit 1/6 - User and Token Entities..." -ForegroundColor Magenta
Commit-Files -Message "feat: add User entity with roles, address and refresh token" -Files @(
    "backend/src/main/java/vn/motoshop/entity/User.java",
    "backend/src/main/java/vn/motoshop/entity/UserRole.java",
    "backend/src/main/java/vn/motoshop/entity/RefreshToken.java",
    "backend/src/main/java/vn/motoshop/entity/Address.java",
    "backend/src/main/java/vn/motoshop/document/UserProfile.java",
    "backend/src/main/java/vn/motoshop/document/UserEvent.java",
    "backend/src/main/java/vn/motoshop/exception/ApiException.java",
    "backend/src/main/java/vn/motoshop/repository/UserRepository.java",
    "backend/src/main/java/vn/motoshop/repository/RefreshTokenRepository.java"
)

# COMMIT 2: JWT core
Write-Host "`n[3] Commit 2/6 - JWT Authentication Core..." -ForegroundColor Magenta
Commit-Files -Message "feat: implement JWT service, filter and user details service" -Files @(
    "backend/src/main/java/vn/motoshop/security/JwtService.java",
    "backend/src/main/java/vn/motoshop/security/JwtAuthenticationFilter.java",
    "backend/src/main/java/vn/motoshop/security/CustomUserDetailsService.java",
    "backend/src/main/java/vn/motoshop/security/ShopPrincipal.java",
    "backend/src/main/java/vn/motoshop/security/CurrentUser.java"
)

# COMMIT 3: Security config & filters
Write-Host "`n[4] Commit 3/6 - Security Config and Filters..." -ForegroundColor Magenta
Commit-Files -Message "feat: configure Spring Security with rate limiting and session filters" -Files @(
    "backend/src/main/java/vn/motoshop/security/SecurityConfig.java",
    "backend/src/main/java/vn/motoshop/security/SecurityErrorHandler.java",
    "backend/src/main/java/vn/motoshop/security/AuthRequestFilter.java",
    "backend/src/main/java/vn/motoshop/security/SessionAccountFilter.java",
    "backend/src/main/java/vn/motoshop/security/WebLoginRateFilter.java",
    "backend/src/main/java/vn/motoshop/security/AuthRateLimiter.java",
    "backend/src/main/java/vn/motoshop/security/ApiAccessPolicy.java",
    "backend/src/main/java/vn/motoshop/security/ChatGuard.java",
    "backend/src/main/java/vn/motoshop/security/ChatLimits.java",
    "backend/src/main/java/vn/motoshop/security/TrackingRateLimiter.java",
    "backend/src/main/java/vn/motoshop/security/TrackingRequestFilter.java"
)

# COMMIT 4: User & Auth services
Write-Host "`n[5] Commit 4/6 - Auth and User Services..." -ForegroundColor Magenta
Commit-Files -Message "feat: implement auth, refresh token, user admin and profile services" -Files @(
    "backend/src/main/java/vn/motoshop/service/AuthService.java",
    "backend/src/main/java/vn/motoshop/service/RefreshTokenService.java",
    "backend/src/main/java/vn/motoshop/service/UserAdminService.java",
    "backend/src/main/java/vn/motoshop/service/AccountSecurityService.java",
    "backend/src/main/java/vn/motoshop/service/DemoUserSeeder.java",
    "backend/src/main/java/vn/motoshop/service/ProfileBuilder.java",
    "backend/src/main/java/vn/motoshop/service/ProfileCalculator.java",
    "backend/src/main/java/vn/motoshop/service/ProfileScheduler.java"
)

# COMMIT 5: DTOs & Controllers
Write-Host "`n[6] Commit 5/6 - DTOs and Auth Controllers..." -ForegroundColor Magenta
Commit-Files -Message "feat: add auth/user DTOs, REST and page controllers" -Files @(
    "backend/src/main/java/vn/motoshop/dto/UserDto.java",
    "backend/src/main/java/vn/motoshop/dto/LoginRequest.java",
    "backend/src/main/java/vn/motoshop/dto/RegisterRequest.java",
    "backend/src/main/java/vn/motoshop/dto/RegisterForm.java",
    "backend/src/main/java/vn/motoshop/dto/ProfileForm.java",
    "backend/src/main/java/vn/motoshop/dto/PasswordForm.java",
    "backend/src/main/java/vn/motoshop/dto/TokenResponse.java",
    "backend/src/main/java/vn/motoshop/api/AuthController.java",
    "backend/src/main/java/vn/motoshop/api/AccountSecurityController.java",
    "backend/src/main/java/vn/motoshop/api/UserController.java",
    "backend/src/main/java/vn/motoshop/api/ApiExceptionHandler.java",
    "backend/src/main/java/vn/motoshop/dto/ApiError.java",
    "backend/src/main/java/vn/motoshop/controller/AccountController.java",
    "backend/src/main/java/vn/motoshop/controller/AccountSecurityPageController.java",
    "backend/src/main/java/vn/motoshop/controller/WebExceptionHandler.java"
)

# COMMIT 6: Templates
Write-Host "`n[7] Commit 6/6 - Account and Error Templates..." -ForegroundColor Magenta
Commit-Files -Message "feat: add login, register, profile and account management templates" -Files @(
    "backend/src/main/resources/templates/account/login.html",
    "backend/src/main/resources/templates/account/register.html",
    "backend/src/main/resources/templates/account/profile.html",
    "backend/src/main/resources/templates/account/password.html",
    "backend/src/main/resources/templates/account/business.html",
    "backend/src/main/resources/templates/admin/users.html",
    "backend/src/main/resources/templates/error/404.html",
    "backend/src/main/resources/templates/error/500.html"
)

Write-Host "`n[PUSH] Dang push branch len GitHub..." -ForegroundColor Magenta
git push -u origin feature/member3-security-user

Write-Host "`n========================================" -ForegroundColor Green
Write-Host "  XONG! Branch member3 da duoc push!  " -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host "-> Vao GitHub tao Pull Request de merge vao main" -ForegroundColor Yellow
