@echo off
:: Chuyển thư mục làm việc về đúng vị trí file .bat
cd /d "%~dp0"

:: 1. Kiểm tra nếu chưa có file .env thì tự động ghi mới
if not exist .env (
    echo [1/2] Dang tao file .env mac dinh...
    (
        echo POSTGRES_USER=motoshop
        echo POSTGRES_PASSWORD=ukY1Il8cvhMWp3sZruwYM-QhO8n2HhIA5FuUPCWL_4Y
        echo DB_URL=jdbc:postgresql://127.0.0.1:5433/motoshop
        echo DB_USERNAME=motoshop
        echo DB_PASSWORD=ukY1Il8cvhMWp3sZruwYM-QhO8n2HhIA5FuUPCWL_4Y
        echo MONGODB_URI=mongodb://motoshop:ukY1Il8cvhMWp3sZruwYM-QhO8n2HhIA5FuUPCWL_4Y@127.0.0.1:27018/motoshop?authSource=motoshop
        echo SEED_DEMO_USERS=false
        echo DEMO_USERS_PASSWORD=
        echo JWT_SECRET=KpcQQeEdXh/iH0xgcB1/AZu4h1mbW2h9le1jdDtSzKJ05G6b8n/jgyJbQs0s1z4r
        echo CORS_ORIGINS=http://localhost:5173
        echo SEED_DEMO_TRACKING=false
        echo TRACKING_REQUESTS_PER_MINUTE=60
        echo TRACKING_SCHEDULING_ENABLED=true
        echo CHAT_PROVIDER=google-genai
        echo GEMINI_API_KEY=your_gemini_api_key_here
        echo GEMINI_CHAT_MODEL=gemini-3.5-flash-lite
        echo GEMINI_MAX_OUTPUT_TOKENS=768
        echo GEMINI_THINKING_LEVEL=MINIMAL
        echo POSTGRES_DB=motoshop
        echo POSTGRES_PORT=5433
        echo MONGO_PORT=27018
        echo DATABASE_MODE=docker
        echo COMPOSE_PROJECT_NAME=motoshop-thymeleaf-local
        echo SERVER_PORT=8080
        echo VECTOR_ENABLED=true
        echo EMBEDDING_PROVIDER=google-genai
        echo VECTOR_INDEX_ON_STARTUP=false
        echo STARTER_SEED=true
        echo CLOUDINARY_CLOUD_NAME=your_cloudinary_cloud_name
        echo CLOUDINARY_API_KEY=your_cloudinary_api_key
        echo CLOUDINARY_API_SECRET=your_cloudinary_api_secret
        echo CLOUDINARY_FOLDER=jetjetmotoshop
        echo PUBLIC_MEDIA_MAP=../data/starter/media-urls.json
        echo APP_PUBLIC_URL=http://127.0.0.1:8080
        echo SPRING_PROFILES_ACTIVE=local,starter,gemini
        echo spring.profiles.active=local,starter,gemini
        echo STARTER_ADMIN_PASSWORD=29fc6e6821543c44185e9641
        echo STARTER_CUSTOMER_PASSWORD=bb9e2ec9dc134341666a1ef7
    ) > .env
    echo Da tao xong file .env!
) else (
    echo [1/2] Giu file .env hien co va cap nhat cau hinh AI/vector.
)

:: Cap nhat co AI cho ca may moi va may da pull ban cu; khong thay key/mat khau.
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $path=Join-Path (Get-Location) '.env'; $lines=[System.Collections.Generic.List[string]]::new(); foreach($line in [System.IO.File]::ReadAllLines($path)){$lines.Add($line)}; $settings=[ordered]@{'VECTOR_ENABLED'='true';'EMBEDDING_PROVIDER'='google-genai';'VECTOR_INDEX_ON_STARTUP'='false';'STARTER_SEED'='true';'CHAT_PROVIDER'='google-genai';'GEMINI_CHAT_MODEL'='gemini-3.5-flash-lite';'GEMINI_MAX_OUTPUT_TOKENS'='768';'GEMINI_THINKING_LEVEL'='MINIMAL';'SPRING_PROFILES_ACTIVE'='local,starter,gemini';'spring.profiles.active'='local,starter,gemini'}; foreach($key in $settings.Keys){$pattern='^\s*'+[regex]::Escape($key)+'\s*='; $found=$false; for($i=0;$i -lt $lines.Count;$i++){if($lines[$i] -match $pattern){$lines[$i]=$key+'='+$settings[$key]; $found=$true}}; if(-not $found){$lines.Add($key+'='+$settings[$key])}}; [System.IO.File]::WriteAllLines($path,$lines,[System.Text.UTF8Encoding]::new($false))"
if errorlevel 1 (
    echo Khong cap nhat duoc cau hinh AI/vector. Kiem tra file .env.
    pause
    exit /b 1
)

echo.
:: 2. Khởi chạy Docker Container
echo [2/2] Dang khoi chay cac container Docker...
docker compose up -d --wait --wait-timeout 120
if errorlevel 1 (
    echo Khoi dong database that bai. Kiem tra Docker Desktop va docker compose logs.
    pause
    exit /b 1
)

echo.
echo ==========================================
echo Trang thai cac container hien tai:
echo ==========================================
docker compose ps
echo.
echo Database da khoi dong. Hay chay backend voi profile local,starter,gemini.
echo Ten dang nhap quan tri: admin. Mat khau: STARTER_ADMIN_PASSWORD trong .env.
echo Bat chat AI: dien GEMINI_API_KEY that trong .env; CHAT_PROVIDER da dat google-genai.
echo Vector da duoc bat. Backend tu nap 442 vector co san khi bang vector_store trong.
echo Khong can bam reindex. Sau khi dien key, khoi dong lai backend.

echo.
pause
