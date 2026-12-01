package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import vn.motoshop.config.CloudinaryProperties;
import vn.motoshop.service.*;

class MediaUploadTest {
  byte[] image(int width, int height) throws Exception {
    java.io.ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
    return out.toByteArray();
  }

  CloudinaryProperties configured() {
    vn.motoshop.config.CloudinaryProperties c = new CloudinaryProperties();
    c.setCloudName("test-cloud");
    c.setApiKey("test-key");
    c.setApiSecret("test-secret");
    return c;
  }

  @Test
  void missingConfigurationNeverPretendsToUploadOrWritesDatabase() throws Exception {
    vn.motoshop.service.CloudinaryGateway cloud = mock(CloudinaryGateway.class);
    org.springframework.jdbc.core.JdbcTemplate db = mock(JdbcTemplate.class);
    vn.motoshop.service.MediaService service = new MediaService(cloud, new CloudinaryProperties());
    assertThatThrownBy(
            () -> service.upload(new MockMultipartFile("file", image(150, 120)), "CATALOG", 1L))
        .hasMessageContaining("CLOUDINARY_CLOUD_NAME");
    verifyNoInteractions(cloud, db);
  }

  @Test
  void validatesPixelsAndActualFileContentBeforeCloudinary() throws Exception {
    assertThatThrownBy(() -> MediaService.validate(image(10, 10))).hasMessageContaining("100 px");
    assertThatThrownBy(() -> MediaService.validate("<script>not an image</script>".getBytes()))
        .hasMessageContaining("PNG");
    assertThatThrownBy(() -> MediaService.validate(new byte[8 * 1024 * 1024 + 1]))
        .hasMessageContaining("8 MB");
  }

  @Test
  void uploadReturnsCloudinaryMetadataAndUsesStablePublicId() throws Exception {
    org.springframework.jdbc.core.JdbcTemplate db = mock(JdbcTemplate.class);
    vn.motoshop.service.CloudinaryGateway cloud = mock(CloudinaryGateway.class);
    vn.motoshop.service.MediaService service = new MediaService(cloud, configured());
    byte[] bytes = image(150, 120);
    String id = "jetjetmotoshop/catalog/7/" + MediaService.hash(bytes),
        url = "https://res.cloudinary.com/test-cloud/image/upload/v1/" + id + ".png";
    java.util.Map<java.lang.String,java.lang.Object> row =
        Map.<String, Object>of(
            "id",
            1L,
            "secure_url",
            url,
            "public_id",
            id,
            "width",
            150,
            "height",
            120,
            "bytes",
            bytes.length,
            "format",
            "png");
    when(cloud.upload(any(byte[].class), eq(id)))
        .thenReturn(new CloudinaryGateway.Uploaded(id, url, bytes.length, 150, 120, "png"));
    org.springframework.mock.web.MockMultipartFile file = new MockMultipartFile("file", "../../outside.png", "image/png", bytes);
    assertThat(service.upload(file, "CATALOG", 7L).get("url")).isEqualTo(url);
    assertThat(service.upload(file, "CATALOG", 7L).get("url")).isEqualTo(url);
    verify(cloud, times(2)).upload(eq(bytes), eq(id));
  }

  @Test
  void reviewCannotUseAnotherPersonsAssetButCanKeepExistingLegacyPhotos() {
    org.springframework.jdbc.core.JdbcTemplate db = mock(JdbcTemplate.class);
    vn.motoshop.service.MediaService service = new MediaService(mock(CloudinaryGateway.class), configured());
    assertThatThrownBy(
            () ->
                service.validateReviewImages(
                    7L, List.of("https://foreign.example/photo.png"), List.of()))
        .hasMessageContaining("tài khoản của bạn");
    String own = "https://res.cloudinary.com/test-cloud/image/upload/v1/jetjetmotoshop/review/7/" + "a".repeat(64) + ".png";
    service.validateReviewImages(7L, List.of(own), List.of());
    assertThatThrownBy(() -> service.validateReviewImages(8L, List.of(own), List.of())).hasMessageContaining("tài khoản của bạn");
    service.validateReviewImages(7L, List.of("/uploads/legacy.png"), List.of("/uploads/legacy.png"));
  }

}
