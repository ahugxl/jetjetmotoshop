#!/usr/bin/env python3
"""
MotoShop Image Downloader
=========================
Tải ảnh sản phẩm từ file urls.txt về thư mục cục bộ.

Nguyên tắc:
- Chỉ tải đúng URL được liệt kê trong file, KHÔNG tự crawl.
- Kiểm tra robots.txt trước khi tải.
- Giới hạn 1 request/giây (--delay).
- User-Agent rõ ràng.
- Lưu ảnh cục bộ, KHÔNG hotlink ảnh từ site khác.
- Ghi lại sourceUrl/license vào products.json.

Sử dụng:
    python download_images.py --urls urls.txt \\
        --out ../backend/src/main/resources/static/images/products/ \\
        --products ../data/import/products.json

Format file urls.txt (UTF-8, mỗi dòng):
    SKU | URL_ẢNH | license (tùy chọn)

Dòng bắt đầu bằng # là comment, dòng trống bỏ qua.

Ví dụ:
    # SKU | URL | license
    HONDA-WAVE-ALPHA-110-2024 | https://example.com/wave.jpg | CC BY 4.0
    YAMAHA-FREEGO-125-2024    | https://example.com/freego.jpg
"""

import argparse
import json
import os
import sys
import time
import urllib.parse
import urllib.request
import urllib.robotparser
from pathlib import Path

USER_AGENT = "MotoShopImporter/1.0 (educational project; non-commercial; contact: <email-của-tôi>)"
DEFAULT_DELAY = 1.0  # giây giữa các request

# Cache robots.txt đã kiểm tra để không gọi lại nhiều lần cùng domain
_robots_cache: dict[str, urllib.robotparser.RobotFileParser] = {}


def get_robots(base_url: str) -> urllib.robotparser.RobotFileParser:
    if base_url in _robots_cache:
        return _robots_cache[base_url]
    rp = urllib.robotparser.RobotFileParser()
    robots_url = base_url.rstrip("/") + "/robots.txt"
    try:
        rp.set_url(robots_url)
        rp.read()
        print(f"  [robots] Đã đọc {robots_url}")
    except Exception as e:
        print(f"  [robots] Không đọc được {robots_url}: {e} – bỏ qua kiểm tra")
    _robots_cache[base_url] = rp
    return rp


def is_allowed(url: str) -> bool:
    parsed = urllib.parse.urlparse(url)
    base = f"{parsed.scheme}://{parsed.netloc}"
    rp = get_robots(base)
    allowed = rp.can_fetch(USER_AGENT, url)
    if not allowed:
        print(f"  [robots] KHÔNG ĐƯỢC PHÉP theo robots.txt: {url}")
    return allowed


def download_image(url: str, dest_path: Path) -> bool:
    """Tải một ảnh về dest_path. Trả về True nếu thành công."""
    if dest_path.exists():
        print(f"  [skip] Đã tồn tại: {dest_path.name}")
        return True

    if not is_allowed(url):
        return False

    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            content_type = resp.headers.get("Content-Type", "")
            if not content_type.startswith("image/"):
                print(f"  [warn] Không phải ảnh (Content-Type={content_type}): {url}")
                return False
            data = resp.read()
            dest_path.parent.mkdir(parents=True, exist_ok=True)
            dest_path.write_bytes(data)
            print(f"  [ok] {dest_path.name} ({len(data) // 1024} KB)")
            return True
    except Exception as e:
        print(f"  [err] Tải thất bại {url}: {e}")
        return False


def parse_urls_file(urls_file: Path) -> list[dict]:
    """Đọc file urls.txt, trả về list {sku, url, license}."""
    entries = []
    with open(urls_file, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = [p.strip() for p in line.split("|")]
            if len(parts) < 2:
                print(f"  [warn] Bỏ qua dòng không đúng định dạng: {line!r}")
                continue
            sku = parts[0]
            url = parts[1]
            license_note = parts[2] if len(parts) >= 3 else ""
            entries.append({"sku": sku, "url": url, "license": license_note})
    return entries


def infer_filename(sku: str, url: str) -> str:
    """Sinh tên file từ SKU và URL."""
    parsed = urllib.parse.urlparse(url)
    ext = os.path.splitext(parsed.path)[1].lower()
    if ext not in {".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg"}:
        ext = ".jpg"
    # Tên file: lowercase sku, dấu gạch ngang, không ký tự đặc biệt
    safe_sku = sku.lower().replace(" ", "-")
    return f"{safe_sku}{ext}"


def update_products_json(products_file: Path, sku: str, local_path: str, source_url: str, license_note: str):
    """Cập nhật sourceUrl, license và thumbnailUrl vào products.json."""
    with open(products_file, encoding="utf-8") as f:
        data = json.load(f)

    changed = False
    for item in data:
        if item.get("sku") == sku:
            item["sourceUrl"] = source_url
            if license_note:
                item["license"] = license_note
            # Chỉ cập nhật thumbnailUrl nếu chưa trỏ đến file local
            current_thumb = item.get("thumbnailUrl", "")
            if not current_thumb or current_thumb.startswith("http"):
                item["thumbnailUrl"] = "/" + local_path.lstrip("/")
            # Thêm vào gallery nếu chưa có
            images = item.setdefault("images", [])
            local_ref = "/" + local_path.lstrip("/")
            if local_ref not in images:
                images.append(local_ref)
            changed = True

    if changed:
        with open(products_file, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
    else:
        print(f"  [warn] SKU {sku!r} không tìm thấy trong {products_file.name}")


def main():
    parser = argparse.ArgumentParser(
        description="Tải ảnh sản phẩm MotoShop từ file urls.txt"
    )
    parser.add_argument("--urls", required=True, help="Đường dẫn tới file urls.txt")
    parser.add_argument(
        "--out",
        default="../backend/src/main/resources/static/images/products/",
        help="Thư mục lưu ảnh (mặc định: ../backend/src/main/resources/static/images/products/)",
    )
    parser.add_argument(
        "--products",
        default="../data/import/products.json",
        help="Đường dẫn products.json để ghi lại sourceUrl/license",
    )
    parser.add_argument(
        "--delay",
        type=float,
        default=DEFAULT_DELAY,
        help=f"Giây chờ giữa các request (mặc định: {DEFAULT_DELAY})",
    )
    args = parser.parse_args()

    urls_file = Path(args.urls)
    out_dir = Path(args.out)
    products_file = Path(args.products)

    if not urls_file.exists():
        print(f"Lỗi: file urls.txt không tồn tại: {urls_file}")
        sys.exit(1)

    entries = parse_urls_file(urls_file)
    if not entries:
        print("Không có URL nào để tải.")
        sys.exit(0)

    print(f"Tìm thấy {len(entries)} URL cần tải → {out_dir.resolve()}")
    out_dir.mkdir(parents=True, exist_ok=True)

    ok = 0
    skipped = 0
    failed = 0

    for i, entry in enumerate(entries, 1):
        sku = entry["sku"]
        url = entry["url"]
        license_note = entry["license"]
        filename = infer_filename(sku, url)
        dest = out_dir / filename

        print(f"[{i}/{len(entries)}] {sku}")
        print(f"   URL : {url}")

        success = download_image(url, dest)
        if success:
            # Đường dẫn tương đối dùng trong JSON
            local_path = "images/products/" + filename
            if products_file.exists():
                update_products_json(products_file, sku, local_path, url, license_note)
            ok += 1
        else:
            if dest.exists():
                skipped += 1
            else:
                failed += 1

        # Nghỉ giữa các request (không áp cho lần cuối)
        if i < len(entries) and args.delay > 0:
            time.sleep(args.delay)

    print(f"\n=== Kết quả tải ảnh ===")
    print(f"  Thành công : {ok}")
    print(f"  Bỏ qua    : {skipped}")
    print(f"  Thất bại   : {failed}")
    print(f"  Tổng       : {len(entries)}")

    if failed > 0:
        sys.exit(1)


if __name__ == "__main__":
    main()
