@echo off
:: Chuyển thư mục làm việc về đúng vị trí đặt file .bat
cd /d "%~dp0"

echo Dang khoi chay các container Docker...
docker compose up -d

echo.
echo ==========================================
echo Trang thai cac container hiện tai:
echo ==========================================
docker compose ps

echo.
pause