package vn.motoshop.service;

import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import vn.motoshop.dto.ImportReport;

/**
 * Runner hỗ trợ chạy ProductImporter bằng dòng lệnh qua tham số:
 *
 * <pre>
 * --import.file=../data/import/products.json
 * </pre>
 */
@Component
@Profile("dev")
public class ProductImportRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(ProductImportRunner.class);

  private final ProductImporter importer;

  public ProductImportRunner(ProductImporter importer) {
    this.importer = importer;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (args.containsOption("import.file")) {
      for (String filePath : args.getOptionValues("import.file")) {
        try {
          Path path = Path.of(filePath);
          log.info("Chạy ProductImporter từ dòng lệnh: {}", path.toAbsolutePath());
          ImportReport report = importer.importFrom(path);
          System.out.println(report);
        } catch (Exception ex) {
          log.error("Lỗi khi nhập dữ liệu từ file {}: {}", filePath, ex.getMessage(), ex);
        }
      }
    }
  }
}
