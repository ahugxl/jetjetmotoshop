package vn.motoshop.service;

import vn.motoshop.entity.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import vn.motoshop.config.VectorProperties;
import vn.motoshop.dto.ImportReport;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.dto.ProductImportRecord;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.entity.Brand;
import vn.motoshop.entity.Category;
import vn.motoshop.entity.ProductType;
import vn.motoshop.repository.BrandRepository;
import vn.motoshop.repository.CategoryRepository;
import vn.motoshop.repository.ProductRepository;

/**
 * Nhập sản phẩm từ file JSON vào MotoShop thông qua ProductFacade.
 *
 * <p>Chỉ được nạp ở profile {@code dev}. Idempotent theo SKU: chạy lại không tạo bản trùng mà cập
 * nhật bản đã có.
 *
 * <p>Luồng: đọc JSON → validate từng bản ghi → gọi ProductFacade.save() (DRAFT → Mongo → ACTIVE) →
 * reindex vector chỉ các productId bị ảnh hưởng. Không ghi thẳng vào SQL hoặc Mongo.
 */
@Service
@Profile("dev")
public class ProductImporter {

  private static final Logger log = LoggerFactory.getLogger(ProductImporter.class);
  private static final Pattern SLUG_SAFE = Pattern.compile("[^a-z0-9]+");
  private static final Pattern SLUG_OK = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

  private final ProductFacade facade;
  private final ProductRepository products;
  private final BrandRepository brands;
  private final CategoryRepository categories;
  private final ObjectMapper mapper;
  private final ObjectProvider<ProductIndexer> productIndexerProvider;
  private final ObjectProvider<VectorProperties> vectorPropertiesProvider;

  public ProductImporter(
      ProductFacade facade,
      ProductRepository products,
      BrandRepository brands,
      CategoryRepository categories,
      ObjectMapper mapper,
      ObjectProvider<ProductIndexer> productIndexerProvider,
      ObjectProvider<VectorProperties> vectorPropertiesProvider) {
    this.facade = facade;
    this.products = products;
    this.brands = brands;
    this.categories = categories;
    this.mapper = mapper;
    this.productIndexerProvider = productIndexerProvider;
    this.vectorPropertiesProvider = vectorPropertiesProvider;
  }

  // ------------------------------------------------------------------ //
  //  Public API                                                          //
  // ------------------------------------------------------------------ //

  /**
   * Nhập từ đường dẫn file JSON.
   *
   * @param filePath đường dẫn tuyệt đối hoặc tương đối tới products.json
   * @return báo cáo kết quả
   * @throws IOException nếu không đọc được file
   */
  public ImportReport importFrom(Path filePath) throws IOException {
    String json = Files.readString(filePath);
    return importFromJson(json);
  }

  /** Nhập từ chuỗi JSON (tiện cho test và gọi trực tiếp). */
  public ImportReport importFromJson(String json) throws IOException {
    List<ProductImportRecord> records = mapper.readValue(json, new TypeReference<>() {});
    return process(records);
  }

  // ------------------------------------------------------------------ //
  //  Core processing                                                     //
  // ------------------------------------------------------------------ //

  private ImportReport process(List<ProductImportRecord> records) {
    ImportReport report = new ImportReport();

    // Nâng quyền ADMIN để gọi ProductFacade (vốn yêu cầu ADMIN).
    // Ghi nhớ authentication trước đó và BẢO ĐẢM luôn khôi phục trong finally.
    Authentication prevAuth = SecurityContextHolder.getContext().getAuthentication();
    try {
      SecurityContextHolder.getContext()
          .setAuthentication(
              new UsernamePasswordAuthenticationToken(
                  "product-importer", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

      for (int i = 0; i < records.size(); i++) {
        processOne(records.get(i), i + 1, report);
      }

      // Reindex vector chỉ các productId vừa thêm/cập nhật
      reindexAffected(report.affectedProductIds(), report);
    } finally {
      SecurityContextHolder.getContext().setAuthentication(prevAuth);
    }

    log.info("\n{}", report);
    return report;
  }

  private void processOne(ProductImportRecord rec, int lineNo, ImportReport report) {
    // 1. Validate cơ bản
    List<String> errors = validate(rec, lineNo);
    if (!errors.isEmpty()) {
      errors.forEach(e -> report.recordError(lineNo, safeSku(rec), e));
      return;
    }

    // 2. Tra cứu brand / category theo slug
    Optional<Brand> brandOpt = brands.findBySlug(rec.brandSlug());
    if (brandOpt.isEmpty()) {
      report.recordError(lineNo, rec.sku(), "Brand slug không tồn tại: " + rec.brandSlug());
      return;
    }
    Optional<Category> categoryOpt = categories.findBySlug(rec.categorySlug());
    if (categoryOpt.isEmpty()) {
      report.recordError(lineNo, rec.sku(), "Category slug không tồn tại: " + rec.categorySlug());
      return;
    }

    // 3. Kiểm tra SKU đã tồn tại chưa
    Optional<Product> existing = products.findBySku(rec.sku());
    boolean isUpdate = existing.isPresent();

    // 4. Sinh slug
    String slug = buildSlug(rec, existing.map(p -> p.getSlug()).orElse(null));

    // 5. Xây ProductRequest
    ProductType type;
    try {
      type = ProductType.valueOf(rec.productType());
    } catch (IllegalArgumentException e) {
      report.recordError(lineNo, rec.sku(), "productType không hợp lệ: " + rec.productType());
      return;
    }

    ProductRequest request =
        new ProductRequest(
            rec.sku(),
            rec.name(),
            slug,
            type,
            brandOpt.get().getId(),
            categoryOpt.get().getId(),
            rec.price(),
            rec.stockQuantity(),
            rec.thumbnailUrl(),
            isUpdate ? existing.get().getVersion() : null,
            rec.description(),
            rec.specs() != null ? rec.specs() : Map.of(),
            rec.features(),
            rec.images(), // gallery
            rec.colors(),
            rec.compatibleModels(),
            null, // tags
            null, // seoTitle
            null); // seoDescription

    // 6. Gọi Facade
    try {
      Long id = isUpdate ? existing.get().getId() : null;
      ProductDto savedDto = facade.save(id, request);
      Long savedId = savedDto != null ? savedDto.id() : (isUpdate ? existing.get().getId() : null);
      if (isUpdate) {
        log.info("Cập nhật SKU={} (id={})", rec.sku(), savedId);
        report.recordUpdated(savedId);
      } else {
        log.info("Thêm mới SKU={} (id={})", rec.sku(), savedId);
        report.recordCreated(savedId);
      }
    } catch (Exception ex) {
      log.warn("Lỗi khi lưu SKU={}: {}", rec.sku(), ex.getMessage());
      report.recordError(lineNo, rec.sku(), ex.getMessage());
    }
  }

  // ------------------------------------------------------------------ //
  //  Reindex vector chỉ các productId bị ảnh hưởng                     //
  // ------------------------------------------------------------------ //

  private void reindexAffected(List<Long> affectedIds, ImportReport report) {
    if (affectedIds.isEmpty()) {
      report.setReindexStatus("Không có sản phẩm nào thay đổi để reindex.");
      return;
    }

    VectorProperties props = vectorPropertiesProvider.getIfAvailable();
    if (props != null && !props.isEnabled()) {
      report.setReindexStatus("Bỏ qua: VectorStore chưa bật (app.vector.enabled=false).");
      return;
    }

    ProductIndexer indexer = productIndexerProvider.getIfAvailable();
    if (indexer == null) {
      report.setReindexStatus("Bỏ qua: Không tìm thấy ProductIndexer bean.");
      return;
    }

    int successCount = 0;
    try {
      for (Long id : affectedIds) {
        indexer.index(id);
        successCount++;
      }
      report.setReindexStatus(
          String.format("Thành công: Đã reindex %d sản phẩm (ID: %s)", successCount, affectedIds));
    } catch (Exception ex) {
      log.warn("Reindex vector lỗi cho danh sách ID {}: {}", affectedIds, ex.getMessage());
      report.setReindexStatus(
          String.format(
              "Lỗi: %s. Hướng dẫn: Dữ liệu sản phẩm đã lưu thành công vào SQL và Mongo. Hãy kiểm"
                  + " tra quota/dịch vụ embedding rồi gọi POST /api/admin/ai/reindex hoặc chạy lại"
                  + " import để bù vector.",
              ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName()));
    }
  }

  // ------------------------------------------------------------------ //
  //  Validation                                                          //
  // ------------------------------------------------------------------ //

  private List<String> validate(ProductImportRecord r, int line) {
    ArrayList<String> errs = new ArrayList<String>();
    if (r.sku() == null || r.sku().isBlank()) errs.add("sku bắt buộc");
    else if (!r.sku().matches("[A-Za-z0-9_-]+"))
      errs.add("sku chứa ký tự không hợp lệ: " + r.sku());
    else if (r.sku().length() > 64) errs.add("sku quá dài (> 64): " + r.sku());

    if (r.name() == null || r.name().isBlank()) errs.add("name bắt buộc");
    else if (r.name().length() > 200) errs.add("name quá dài (> 200)");

    if (r.brandSlug() == null || r.brandSlug().isBlank()) errs.add("brandSlug bắt buộc");
    if (r.categorySlug() == null || r.categorySlug().isBlank()) errs.add("categorySlug bắt buộc");

    if (r.productType() == null || r.productType().isBlank())
      errs.add("productType bắt buộc (MOTORBIKE|ACCESSORY)");
    else {
      try {
        ProductType.valueOf(r.productType());
      } catch (IllegalArgumentException ex) {
        errs.add("productType không hợp lệ: " + r.productType());
      }
    }

    if (r.price() == null) errs.add("price bắt buộc");
    else if (r.price().compareTo(BigDecimal.ZERO) < 0) errs.add("price không được âm");

    if (r.stockQuantity() == null) errs.add("stockQuantity bắt buộc");
    else if (r.stockQuantity() < 0) errs.add("stockQuantity không được âm");

    if (r.thumbnailUrl() != null
        && !r.thumbnailUrl().isBlank()
        && !r.thumbnailUrl().matches("^(https?://|/).*"))
      errs.add("thumbnailUrl phải bắt đầu bằng '/' hoặc 'https?://'");

    if (r.specs() != null) {
      if (r.specs().size() > 50) errs.add("specs vượt 50 cặp (" + r.specs().size() + ")");
      r.specs()
          .forEach(
              (k, v) -> {
                if (!k.matches("[a-zA-Z][a-zA-Z0-9]{0,49}"))
                  errs.add("specs key không hợp lệ: " + k);
                if (v != null && v.length() > 500)
                  errs.add("specs value quá dài (> 500) ở key: " + k);
              });
    }

    if (r.features() != null && r.features().size() > 30) errs.add("features vượt 30 mục");
    try {
      ProductColorService.validate(r.colors());
    } catch (IllegalArgumentException ex) {
      errs.add(ex.getMessage());
    }
    if (r.images() != null) {
      if (r.images().size() > 20) errs.add("images (gallery) vượt 20 ảnh");
      for (String url : r.images()) {
        if (url != null && !url.isBlank() && !url.matches("^(https?://|/).*"))
          errs.add("images URL không hợp lệ: " + url);
      }
    }

    return errs;
  }

  // ------------------------------------------------------------------ //
  //  Slug helper                                                         //
  // ------------------------------------------------------------------ //

  private String buildSlug(ProductImportRecord rec, String existingSlug) {
    // Nếu đã có slug trong JSON và hợp lệ, dùng ngay
    if (rec.slug() != null && !rec.slug().isBlank() && SLUG_OK.matcher(rec.slug()).matches()) {
      return rec.slug();
    }
    // Nếu đang cập nhật, giữ nguyên slug cũ
    if (existingSlug != null) return existingSlug;
    // Sinh mới từ name
    return toSlug(rec.name());
  }

  public static String toSlug(String name) {
    // 1. Xử lý riêng ký tự đ/Đ (không decompose được bằng NFD chuẩn)
    String s = name.replace('đ', 'd').replace('Đ', 'D');
    // 2. Normalize NFD rồi bỏ combining diacritical marks
    s =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    // 3. Lowercase và thay ký tự không hợp lệ bằng "-"
    String slug = SLUG_SAFE.matcher(s.toLowerCase(Locale.ROOT)).replaceAll("-");
    // 4. Bỏ dấu gạch ngang thừa đầu/cuối
    slug = slug.replaceAll("^-+|-+$", "");
    // 5. Giới hạn 200 ký tự
    if (slug.length() > 200) slug = slug.substring(0, 200);
    return slug;
  }

  private static String safeSku(ProductImportRecord rec) {
    return rec.sku() != null ? rec.sku() : "(không có SKU)";
  }
}
