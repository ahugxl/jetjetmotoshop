# ============================================================
# SCRIPT MERGE CUỐI - Team Lead chạy để merge tất cả branches
# Chạy SAU KHI tất cả thành viên đã push branch của mình
# ============================================================

Write-Host "=============================================" -ForegroundColor Cyan
Write-Host "  TEAM LEAD - Merge All Branches into Main  " -ForegroundColor Cyan
Write-Host "=============================================" -ForegroundColor Cyan
Write-Host ""
Write-Host "Thu tu merge: member3 -> member1 -> member2 -> member4 -> member5" -ForegroundColor Yellow
Write-Host ""

function Merge-Branch {
    param([string]$Branch, [string]$Label)
    Write-Host "`nMerge $Label ($Branch)..." -ForegroundColor Magenta
    git fetch origin $Branch
    git merge "origin/$Branch" --no-ff -m "merge: integrate $Label features into main"
    if ($LASTEXITCODE -ne 0) {
        Write-Host "  [CONFLICT] Co conflict! Giai quyet conflict roi chay: git merge --continue" -ForegroundColor Red
        Write-Host "  Sau khi giai quyet, chay lai script nay tu buoc tiep theo." -ForegroundColor Red
        exit 1
    }
    Write-Host "  [OK] $Label merged successfully!" -ForegroundColor Green
}

git checkout main
git pull origin main

# Thứ tự merge quan trọng!
Merge-Branch -Branch "feature/member3-security-user" -Label "Member 3 - Security & User"
Merge-Branch -Branch "feature/member1-product-catalog" -Label "Member 1 - Product & Catalog"
Merge-Branch -Branch "feature/member2-cart-order" -Label "Member 2 - Cart & Order"
Merge-Branch -Branch "feature/member4-promotion-review-sales" -Label "Member 4 - Promotion & Review"
Merge-Branch -Branch "feature/member5-config-ai-infra" -Label "Member 5 - Config & AI"

git push origin main

Write-Host "`n=============================================" -ForegroundColor Green
Write-Host "  XONG! Tat ca branches da duoc merge!       " -ForegroundColor Green
Write-Host "=============================================" -ForegroundColor Green
