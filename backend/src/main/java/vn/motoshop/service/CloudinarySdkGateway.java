package vn.motoshop.service;

import com.cloudinary.Cloudinary;
import java.net.URI;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.motoshop.config.CloudinaryProperties;
import vn.motoshop.exception.ApiException;

@Component
public class CloudinarySdkGateway implements CloudinaryGateway {
  private final CloudinaryProperties config;
  private final Cloudinary sdk;

  public CloudinarySdkGateway(CloudinaryProperties config) {
    this.config = config;
    this.sdk =
        config.configured()
            ? new Cloudinary(
                Map.of(
                    "cloud_name",
                    config.getCloudName(),
                    "api_key",
                    config.getApiKey(),
                    "api_secret",
                    config.getApiSecret(),
                    "secure",
                    true))
            : null;
  }

  public Uploaded upload(byte[] bytes, String publicId) {
    if (!config.configured())
      throw new ApiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Chưa cấu hình Cloudinary: cần Cloud name, API key và API secret ở backend");
    try {
      Map result =
          sdk.uploader()
              .upload(
                  bytes,
                  Map.of(
                      "public_id",
                      publicId,
                      "overwrite",
                      false,
                      "resource_type",
                      "image",
                      "allowed_formats",
                      List.of("png", "jpg", "jpeg", "webp")));
      String url = Objects.toString(result.get("secure_url"), "");
      URI uri = URI.create(url);
      if (!"https".equals(uri.getScheme())
          || !"res.cloudinary.com".equals(uri.getHost())
          || !uri.getPath().startsWith("/" + config.getCloudName() + "/image/upload/")
          || !publicId.equals(result.get("public_id")))
        throw new IllegalStateException("Invalid media response");
      return new Uploaded(
          publicId,
          url,
          ((Number) result.get("bytes")).longValue(),
          ((Number) result.get("width")).intValue(),
          ((Number) result.get("height")).intValue(),
          Objects.toString(result.get("format")));
    } catch (Exception ex) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Cloudinary upload chưa hoàn tất: {}", ex.getClass().getSimpleName());
      String cause = Objects.toString(ex.getMessage(), "").toLowerCase(Locale.ROOT);
      String message =
          cause.contains("file size too large")
              ? "Ảnh vượt giới hạn kích thước file của tài khoản Cloudinary"
              : cause.contains("invalid signature") || cause.contains("unknown api_key")
                  ? "Cloudinary từ chối API key hoặc API secret"
                  : cause.contains("quota") || cause.contains("limit reached")
                      ? "Tài khoản Cloudinary đã chạm hạn mức; kiểm tra dung lượng và lượt sử dụng"
                      : "Cloudinary chưa nhận được ảnh. Kiểm tra cấu hình, quyền upload và kết nối"
                          + " rồi thử lại.";
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
  }
}
