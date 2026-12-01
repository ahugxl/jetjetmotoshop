# ============================================================
# SCRIPT DÀNH CHO MEMBER 5: Config, AI & Infrastructure
# Branch: feature/member5-config-ai-infra
#
# QUAN TRỌNG: Member 5 merge VÀO CUỐI CÙNG
#
# FILES PHỤ TRÁCH (thực tế từ git status):
#   Untracked mới (chưa add lần nào):
#     - backend/pom.xml, backend/mvnw, backend/mvnw.cmd, backend/.mvn/
#     - backend/MotoShopApplication.java
#     - config/: GeminiConnectionConfig, VectorConfig, VectorProperties,
#               CloudinaryProperties, ImportJsonConfig, ProductColorMongoConfig,
#               RetiredContentCleanup, StarterDataInitializer, TrackingDemoSeeder,
#               TrackingProperties, UploadConfig
#     - mongo/: ChatMemoryMongoRepository
#     - document/: AiAuditLog (phần untracked)
#     - service/: ChatService, ChatOwnership, ChatTurn, ChatOrderService,
#               AiAuditService, SemanticSearchService, IndexingService,
#               TrackingService, TrackingAnalyticsService, TrackingPublisher,
#               MongoTrackingPublisher, TrackingLock, RecommendationService,
#               RecommendationRanker, RagAdvisor, ToolBudgetAdvisor,
#               CloudinaryGateway, CloudinarySdkGateway
#     - api/: ChatController, VectorController, TrackingController,
#            AccountSecurityController, admin/AiAuditController,
#            admin/DataReconciliationController, admin/AdminReferenceController
#     - backend/src/main/resources/ (application.properties, DB migrations, templates, static/css, static/js)
#     - backend/src/test/
#     - compose.yaml, data/, docker/, docs/, tools/, README.md
#     - .env.example, .env.test.example
#
#   Staged + modified (cần unstage và re-add):
#     - config/DevDataSeeder, MongoIndexes, OpenApiConfig, PersistenceConfig
#     - document/AiAuditLog, ChatConversation, ChatGuest, ...
# ============================================================

Write-Host "======================================================" -ForegroundColor Cyan
Write-Host "  MEMBER 5 - Config, AI & Infrastructure Git Script  " -ForegroundColor Cyan
Write-Host "======================================================" -ForegroundColor Cyan
Write-Host "  QUAN TRONG: Member 5 se merge VAO CUOI CUNG!       " -ForegroundColor Red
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

function Commit-Dir {
    param([string]$Dir, [string]$Message)
    if (!(Test-Path $Dir)) {
        Write-Host "  [SKIP] Khong tim thay: $Dir" -ForegroundColor Yellow
        return
    }
    git add $Dir
    $staged = git diff --cached --name-only
    if ($staged) {
        git commit -m $Message
        Write-Host "  [OK] $Message" -ForegroundColor Green
    } else {
        Write-Host "  [SKIP] Khong co gi moi: $Message" -ForegroundColor DarkYellow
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

Write-Host "`n[1] Tao branch feature/member5-config-ai-infra..." -ForegroundColor Magenta
git checkout -b feature/member5-config-ai-infra 2>$null
if ($LASTEXITCODE -ne 0) {
    git checkout feature/member5-config-ai-infra
}

# COMMIT 1: Entry point & build files
Write-Host "`n[2] Commit 1/9 - Application Entry Point and Build Config..." -ForegroundColor Magenta
# Xoa cac file skeleton cu o thu muc goc (da chuyen vao backend/)
git rm -f --ignore-unmatch pom.xml mvnw mvnw.cmd .mvn/wrapper/maven-wrapper.properties src/main/java/iuh/fit/jetjetmotoshop/JetjetmotoshopApplication.java src/main/resources/application.properties src/test/java/iuh/fit/jetjetmotoshop/JetjetmotoshopApplicationTests.java 2>$null
Commit-Files -Message "feat: add MotoShop Spring Boot application and Maven build config" -Files @(
    "backend/src/main/java/vn/motoshop/MotoShopApplication.java",
    "backend/pom.xml",
    "backend/mvnw",
    "backend/mvnw.cmd",
    "backend/.mvn/wrapper/maven-wrapper.properties",
    "backend/AGENTS.md",
    ".env.example",
    ".env.test.example",
    ".gitignore"
)

# COMMIT 2: Core Spring config
Write-Host "`n[3] Commit 2/9 - Core Application Configuration..." -ForegroundColor Magenta
Commit-Files -Message "feat: add persistence, OpenAPI, Mongo indexes and data seeder config" -Files @(
    "backend/src/main/java/vn/motoshop/config/PersistenceConfig.java",
    "backend/src/main/java/vn/motoshop/config/OpenApiConfig.java",
    "backend/src/main/java/vn/motoshop/config/MongoIndexes.java",
    "backend/src/main/java/vn/motoshop/config/DevDataSeeder.java",
    "backend/src/main/java/vn/motoshop/config/ImportJsonConfig.java",
    "backend/src/main/java/vn/motoshop/config/ProductColorMongoConfig.java",
    "backend/src/main/java/vn/motoshop/config/RetiredContentCleanup.java",
    "backend/src/main/java/vn/motoshop/config/StarterDataInitializer.java",
    "backend/src/main/java/vn/motoshop/config/TrackingDemoSeeder.java",
    "backend/src/main/java/vn/motoshop/config/TrackingProperties.java",
    "backend/src/main/java/vn/motoshop/config/UploadConfig.java"
)

# COMMIT 3: Cloudinary
Write-Host "`n[4] Commit 3/9 - Cloudinary Media Storage..." -ForegroundColor Magenta
Commit-Files -Message "feat: integrate Cloudinary SDK for media upload and storage" -Files @(
    "backend/src/main/java/vn/motoshop/config/CloudinaryProperties.java",
    "backend/src/main/java/vn/motoshop/service/CloudinaryGateway.java",
    "backend/src/main/java/vn/motoshop/service/CloudinarySdkGateway.java"
)

# COMMIT 4: AI & Vector Search
Write-Host "`n[5] Commit 4/9 - Gemini AI and Vector Search..." -ForegroundColor Magenta
Commit-Files -Message "feat: configure Gemini AI, vector search and semantic indexing" -Files @(
    "backend/src/main/java/vn/motoshop/config/GeminiConnectionConfig.java",
    "backend/src/main/java/vn/motoshop/config/VectorConfig.java",
    "backend/src/main/java/vn/motoshop/config/VectorProperties.java",
    "backend/src/main/java/vn/motoshop/service/SemanticSearchService.java",
    "backend/src/main/java/vn/motoshop/service/IndexingService.java",
    "backend/src/main/java/vn/motoshop/service/RecommendationService.java",
    "backend/src/main/java/vn/motoshop/service/RecommendationRanker.java",
    "backend/src/main/java/vn/motoshop/service/RagAdvisor.java",
    "backend/src/main/java/vn/motoshop/service/ToolBudgetAdvisor.java",
    "backend/src/main/java/vn/motoshop/api/VectorController.java"
)

# COMMIT 5: AI Chat
Write-Host "`n[6] Commit 5/9 - AI Chat Service..." -ForegroundColor Magenta
Commit-Files -Message "feat: implement AI chat with conversation memory and order drafts" -Files @(
    "backend/src/main/java/vn/motoshop/document/ChatConversation.java",
    "backend/src/main/java/vn/motoshop/document/ChatGuest.java",
    "backend/src/main/java/vn/motoshop/mongo/ChatMemoryMongoRepository.java",
    "backend/src/main/java/vn/motoshop/service/ChatService.java",
    "backend/src/main/java/vn/motoshop/service/ChatOwnership.java",
    "backend/src/main/java/vn/motoshop/service/ChatTurn.java",
    "backend/src/main/java/vn/motoshop/service/ChatOrderService.java",
    "backend/src/main/java/vn/motoshop/api/ChatController.java"
)

# COMMIT 6: Tracking & Analytics
Write-Host "`n[7] Commit 6/9 - Tracking and Analytics..." -ForegroundColor Magenta
Commit-Files -Message "feat: add user behavior tracking, analytics and audit logging" -Files @(
    "backend/src/main/java/vn/motoshop/document/TrackingIdentity.java",
    "backend/src/main/java/vn/motoshop/document/TrackingState.java",
    "backend/src/main/java/vn/motoshop/document/AiAuditLog.java",
    "backend/src/main/java/vn/motoshop/service/TrackingService.java",
    "backend/src/main/java/vn/motoshop/service/TrackingAnalyticsService.java",
    "backend/src/main/java/vn/motoshop/service/TrackingPublisher.java",
    "backend/src/main/java/vn/motoshop/service/MongoTrackingPublisher.java",
    "backend/src/main/java/vn/motoshop/service/TrackingLock.java",
    "backend/src/main/java/vn/motoshop/service/AiAuditService.java",
    "backend/src/main/java/vn/motoshop/api/TrackingController.java",
    "backend/src/main/java/vn/motoshop/api/admin/AiAuditController.java",
    "backend/src/main/java/vn/motoshop/api/admin/DataReconciliationController.java",
    "backend/src/main/java/vn/motoshop/api/admin/AdminReferenceController.java",
    "backend/src/main/java/vn/motoshop/dto/TrackingRequest.java"
)

# COMMIT 7: DB Migrations & Application Properties
Write-Host "`n[8] Commit 7/9 - Database Migrations and Application Properties..." -ForegroundColor Magenta
Commit-Dir -Message "feat: add Flyway database migration scripts (V1-V21)" -Dir "backend/src/main/resources/db"
Commit-Files -Message "feat: add application properties and prompt configurations" -Files @(
    "backend/src/main/resources/application.properties",
    "backend/src/main/resources/application-dev.properties",
    "backend/src/main/resources/application-local.properties",
    "backend/src/main/resources/application-prod.properties",
    "backend/src/main/resources/application-gemini.properties",
    "backend/src/main/resources/ValidationMessages.properties",
    "backend/src/main/resources/prompts/motoshop-system.st"
)

# COMMIT 8: Shared templates, CSS, JS
Write-Host "`n[9] Commit 8/9 - Shared Layout, CSS and JavaScript..." -ForegroundColor Magenta
Commit-Files -Message "feat: add shared layout fragment, global CSS and JavaScript" -Files @(
    "backend/src/main/resources/templates/fragments/layout.html",
    "backend/src/main/resources/static/css/shop.css",
    "backend/src/main/resources/static/js/shop.js"
)

# COMMIT 9: Docker, Data, Docs, Tools, README
Write-Host "`n[10] Commit 9/9 - Docker, Data, Docs and README..." -ForegroundColor Magenta
Commit-Files -Message "feat: add Docker Compose and startup scripts for local development" -Files @(
    "compose.yaml",
    "docker",
    "run-docker.bat",
    "setup.bat"
)
Commit-Dir -Message "feat: add starter catalog data and import scripts" -Dir "data"
Commit-Files -Message "docs: add project README" -Files @("README.md")
Commit-Dir -Message "docs: add project design documentation and screenshots" -Dir "docs"
Commit-Files -Message "chore: add backend tests and development tools" -Files @(
    "backend/src/test",
    "tools"
)

Write-Host "`n[PUSH] Dang push branch len GitHub..." -ForegroundColor Magenta
git push -u origin feature/member5-config-ai-infra

Write-Host "`n=============================================" -ForegroundColor Green
Write-Host "  XONG! Branch member5 da duoc push!         " -ForegroundColor Green
Write-Host "=============================================" -ForegroundColor Green
Write-Host "-> QUAN TRONG: Merge branch nay VAO CUOI CUNG!" -ForegroundColor Red
Write-Host "-> Vao GitHub tao Pull Request de merge vao main" -ForegroundColor Yellow
