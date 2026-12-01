package vn.motoshop.service;

import java.io.*;
import java.security.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.motoshop.config.CloudinaryProperties;
import vn.motoshop.exception.ApiException;

@Service
public class MediaService {
  private final CloudinaryGateway cloud;
  private final CloudinaryProperties config;

  @org.springframework.beans.factory.annotation.Value("${app.media.public-map:}")
  private String publicMapFile;

  private Map<String, String> publicUrls = Map.of();
  private final com.github.benmanes.caffeine.cache.Cache<Long, java.util.concurrent.atomic.AtomicInteger> reviewUploads =
      com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(10000)
          .expireAfterWrite(java.time.Duration.ofHours(24)).build();

  @jakarta.annotation.PostConstruct
  void loadPublicUrls() throws IOException {
    if (publicMapFile != null && !publicMapFile.isBlank()) {
      com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
      Map<String,String> loaded =
          mapper.readValue(
              new File(publicMapFile),
              new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {});
      for (Map.Entry<String,String> entry : loaded.entrySet()) {
        java.net.URI uri = java.net.URI.create(entry.getValue());
        if (!entry.getKey().startsWith("/catalog")
            || !"https".equals(uri.getScheme())
            || !"res.cloudinary.com".equals(uri.getHost()))
          throw new IOException("Public media manifest contains an invalid URL");
      }
      publicUrls = Map.copyOf(loaded);
    }
  }

  public MediaService(CloudinaryGateway cloud, CloudinaryProperties config) {
    this.cloud = cloud;
    this.config = config;
  }

  public static String hash(byte[] data) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public void requireConfigured() {
    if (!config.configured())
      throw new ApiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Chưa cấu hình Cloudinary. Điền CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY và"
              + " CLOUDINARY_API_SECRET vào .env của backend rồi khởi động lại.");
  }

  public Map<String, Object> upload(MultipartFile file, String purpose, Long owner) throws IOException {
    requireConfigured();
    byte[] bytes = file.getBytes();
    validate(bytes);
    java.util.concurrent.atomic.AtomicInteger quota = null;
    if ("REVIEW".equals(purpose)) {
      quota = reviewUploads.get(owner, key -> new java.util.concurrent.atomic.AtomicInteger());
      if (quota.incrementAndGet() > 20) {
        quota.decrementAndGet();
        throw ApiException.conflict("Bạn đã tải đủ 20 ảnh đánh giá; vui lòng thử lại sau");
      }
    }
    try { return store(bytes, purpose, owner, null); }
    catch (RuntimeException ex) { if (quota != null) quota.decrementAndGet(); throw ex; }
  }

  public static void validate(byte[] bytes) throws IOException {
    if (bytes.length == 0 || bytes.length > 8 * 1024 * 1024)
      throw ApiException.conflict("Ảnh tối đa 8 MB");
    boolean png =
        bytes.length > 8
            && (bytes[0] & 255) == 137
            && bytes[1] == 80
            && bytes[2] == 78
            && bytes[3] == 71;
    boolean jpeg = bytes.length > 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216;
    if (!png && !jpeg) throw ApiException.conflict("Chọn ảnh PNG hoặc JPEG");
    try (javax.imageio.stream.ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      java.util.Iterator<javax.imageio.ImageReader> readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) throw ApiException.conflict("Ảnh không đọc được");
      javax.imageio.ImageReader reader = readers.next();
      try {
        reader.setInput(input);
        int w = reader.getWidth(0), h = reader.getHeight(0);
        if (w < 100 || h < 100 || (long) w * h > 25000000)
          throw ApiException.conflict("Ảnh cần ít nhất 100 px mỗi chiều, tối đa 25 triệu pixel");
        if (reader.read(0) == null) throw ApiException.conflict("Ảnh bị hỏng");
      } finally {
        reader.dispose();
      }
    } catch (javax.imageio.IIOException ex) {
      throw ApiException.conflict("Ảnh bị hỏng hoặc không đúng định dạng");
    }
  }

  public Map<String, Object> store(byte[] bytes, String purpose, Long owner, String legacyPath) {
    requireConfigured();
    if (owner == null || !Set.of("CATALOG", "REVIEW").contains(purpose) || legacyPath != null)
      throw new IllegalArgumentException("Loại ảnh không hợp lệ");
    String publicId = config.folder() + "/" + purpose.toLowerCase(Locale.ROOT) + "/" + owner + "/" + hash(bytes);
    CloudinaryGateway.Uploaded uploaded = cloud.upload(bytes, publicId);
    return Map.of("id", uploaded.publicId(), "url", uploaded.url(), "publicId", uploaded.publicId(),
        "width", uploaded.width(), "height", uploaded.height(), "bytes", uploaded.bytes(), "format", uploaded.format());
  }

  public Map<String, String> urls() { return publicUrls; }

  public void validateReviewImages(Long owner, List<String> urls, List<String> previous) {
    if (urls == null) return;
    String suffix = "/" + config.folder() + "/review/" + owner + "/";
    for (String url : urls) {
      if (previous != null && previous.contains(url)) continue;
      try {
        java.net.URI uri = java.net.URI.create(url);
        String path = uri.getPath();
        if (!"https".equals(uri.getScheme()) || !"res.cloudinary.com".equals(uri.getHost())
            || !path.startsWith("/" + config.getCloudName() + "/image/upload/")
            || !path.matches(".*" + java.util.regex.Pattern.quote(suffix) + "[a-f0-9]{64}\\.[a-zA-Z0-9]+"))
          throw new IllegalArgumentException();
      } catch (IllegalArgumentException ex) {
        throw ApiException.conflict("Ảnh đánh giá phải được tải lên từ tài khoản của bạn");
      }
    }
  }
}
