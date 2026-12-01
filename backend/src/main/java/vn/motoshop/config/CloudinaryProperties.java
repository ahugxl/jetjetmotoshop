package vn.motoshop.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("app.cloudinary")
@Getter
@Setter
public class CloudinaryProperties {
  private String cloudName = "", apiKey = "", apiSecret = "", folder = "jetjetmotoshop";

  public boolean configured() {
    return cloudName != null
        && cloudName.matches("[a-zA-Z0-9_-]{1,100}")
        && apiKey != null
        && !apiKey.isBlank()
        && apiSecret != null
        && !apiSecret.isBlank();
  }

  public String folder() {
    if (folder == null || !folder.matches("[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*"))
      throw new IllegalArgumentException("Thư mục Cloudinary không hợp lệ");
    return folder;
  }
}
