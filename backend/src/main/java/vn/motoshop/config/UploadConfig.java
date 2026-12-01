package vn.motoshop.config;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class UploadConfig implements WebMvcConfigurer {
  private final String directory;

  public UploadConfig(@Value("${app.upload-directory:../.runtime/uploads}") String directory) {
    this.directory = Path.of(directory).toAbsolutePath().normalize().toUri().toString();
  }

  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/uploads/**")
        .addResourceLocations(directory.endsWith("/") ? directory : directory + "/")
        .setCacheControl(
            org.springframework.http.CacheControl.maxAge(java.time.Duration.ofDays(30)));
  }
}
