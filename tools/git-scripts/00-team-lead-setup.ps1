# ============================================================
# SCRIPT SETUP BAN ĐẦU - Dành cho Team Lead (người tạo repo)
# Chạy 1 lần duy nhất trước khi các thành viên clone
# ============================================================

Write-Host "=============================================" -ForegroundColor Cyan
Write-Host "  TEAM LEAD - Initial GitHub Repository Setup" -ForegroundColor Cyan
Write-Host "=============================================" -ForegroundColor Cyan
Write-Host ""

# --- Nhập thông tin ---
$defaultRemote = git remote get-url origin 2>$null
if ($defaultRemote) {
    Write-Host "Da phat hien remote origin: $defaultRemote" -ForegroundColor Green
    $repoUrl = Read-Host "Nhan Enter de giu nguyen, hoac nhap URL moi"
    if ([string]::IsNullOrWhiteSpace($repoUrl)) { $repoUrl = $defaultRemote }
} else {
    $repoUrl = Read-Host "Nhap GitHub repository URL (vd: https://github.com/username/jetjetmotoshop.git)"
}
$authorName = Read-Host "Nhap ten cua ban (Team Lead)"
$authorEmail = Read-Host "Nhap email GitHub cua ban"

Write-Host ""
Write-Host "Dang cau hinh Git..." -ForegroundColor Magenta
git config user.name $authorName
git config user.email $authorEmail

# --- Init nếu chưa có git ---
if (!(Test-Path ".git")) {
    Write-Host "Khoi tao Git repository..." -ForegroundColor Magenta
    git init
    git branch -M main
} else {
    Write-Host "Da co .git, giu nguyen lich su hien tai..." -ForegroundColor Yellow
}

# --- Commit khởi tạo .gitignore ---
Write-Host "Tao .gitignore..." -ForegroundColor Magenta
$gitignoreContent = @"
# Maven
target/
*.class
*.jar
*.war

# IDE
.idea/
*.iml
.vscode/

# Cache & runtime (không push lên GitHub)
.cache/
.runtime/
.run/

# Logs
*.log

# OS
.DS_Store
Thumbs.db

# Node
node_modules/
"@

if (!(Test-Path ".gitignore")) {
    $gitignoreContent | Out-File -FilePath ".gitignore" -Encoding UTF8
    git add .gitignore
    git commit -m "init: add .gitignore for Java Spring Boot project"
    Write-Host "  [OK] .gitignore committed" -ForegroundColor Green
}

# --- Add remote ---
Write-Host "Them remote origin..." -ForegroundColor Magenta
git remote remove origin 2>$null
git remote add origin $repoUrl

# --- Push main ---
Write-Host "Push branch main..." -ForegroundColor Magenta
git push -u origin main

Write-Host ""
Write-Host "=============================================" -ForegroundColor Green
Write-Host "  XONG! Repository da duoc setup!            " -ForegroundColor Green
Write-Host "=============================================" -ForegroundColor Green
Write-Host ""
Write-Host "Chia se link nay cho cac thanh vien:" -ForegroundColor Yellow
Write-Host "  $repoUrl" -ForegroundColor White
Write-Host ""
Write-Host "Cac thanh vien clone ve bang lenh:" -ForegroundColor Yellow
Write-Host "  git clone $repoUrl" -ForegroundColor White
Write-Host ""
Write-Host "Sau do moi nguoi chay script tuong ung trong tools/git-scripts/" -ForegroundColor Yellow
