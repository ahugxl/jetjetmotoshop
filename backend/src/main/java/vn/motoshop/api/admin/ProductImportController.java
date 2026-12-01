package vn.motoshop.api.admin;

import java.io.IOException;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.ImportReport;
import vn.motoshop.service.ProductImporter;

/**
 * Endpoint ADMIN để kích hoạt nhập sản phẩm từ file JSON.
 *
 * <p>Chỉ được kích hoạt ở profile {@code dev}. Bảo mật ở tầng URL: {@code /api/admin/import/**} yêu
 * cầu ADMIN.
 *
 * <pre>
 * POST /api/admin/import/products
 * Body: { "filePath": "../data/import/products.json" }
 * Header: Authorization: Bearer &lt;JWT_ADMIN&gt;
 * </pre>
 */
@RestController
@RequestMapping("/api/admin/import")
@Profile("dev")
public class ProductImportController {

  private static final Logger log = LoggerFactory.getLogger(ProductImportController.class);

  private final ProductImporter importer;

  public ProductImportController(ProductImporter importer) {
    this.importer = importer;
  }

  public record ImportRequest(String filePath) {}

  @PostMapping("/products")
  @ResponseStatus(HttpStatus.OK)
  public ImportReport importProducts(@RequestBody ImportRequest request) throws IOException {
    if (request.filePath() == null || request.filePath().isBlank()) {
      throw new IllegalArgumentException("filePath không được để trống");
    }
    Path path = Path.of(request.filePath());
    if (!path.toFile().exists()) {
      throw new IllegalArgumentException("File không tồn tại: " + request.filePath());
    }

    log.info("Bắt đầu nhập sản phẩm từ: {}", path.toAbsolutePath());
    return importer.importFrom(path);
  }
}
