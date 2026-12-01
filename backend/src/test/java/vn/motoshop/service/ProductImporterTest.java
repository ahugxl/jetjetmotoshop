package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.motoshop.config.VectorProperties;
import vn.motoshop.dto.ImportReport;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.*;
import vn.motoshop.entity.Product;
import vn.motoshop.repository.BrandRepository;
import vn.motoshop.repository.CategoryRepository;
import vn.motoshop.repository.ProductRepository;

/**
 * Unit tests cho ProductImporter trong package vn.motoshop.service.
 *
 * <p>Kiểm tra:
 *
 * <ol>
 *   <li>SKU mới -> tạo mới
 *   <li>SKU trùng -> cập nhật chứ không tạo bản trùng (idempotent)
 *   <li>Dữ liệu thiếu trường bắt buộc -> ghi lỗi, không gọi Facade
 *   <li>Brand/Category slug không tồn tại -> ghi lỗi
 *   <li>Giá âm, tồn kho âm, productType sai -> ghi lỗi
 *   <li>Chạy lại 2 lần -> idempotent
 *   <li>SecurityContext: Luôn được khôi phục về trạng thái trước đó (test cả khi thành công lẫn khi
 *       có ngoại lệ)
 *   <li>Reindex chỉ cho các productId vừa tạo/cập nhật
 *   <li>Reindex gặp lỗi -> import vẫn ghi nhận thành công, báo cáo tách riêng "reindex: lỗi" kèm
 *       hướng dẫn
 *   <li>Slug được sinh tự động từ name tiếng Việt (xử lý cả đ/Đ)
 * </ol>
 */
class ProductImporterTest {

  ProductFacade facade;
  ProductRepository products;
  BrandRepository brands;
  CategoryRepository categories;
  ProductIndexer productIndexer;
  VectorProperties vectorProperties;
  ObjectProvider<ProductIndexer> indexerProvider;
  ObjectProvider<VectorProperties> propsProvider;
  ProductImporter importer;
  ObjectMapper mapper = new ObjectMapper();

  Brand honda;
  Category xeGa;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setup() {
    facade = mock(ProductFacade.class);
    products = mock(ProductRepository.class);
    brands = mock(BrandRepository.class);
    categories = mock(CategoryRepository.class);
    productIndexer = mock(ProductIndexer.class);
    vectorProperties = mock(VectorProperties.class);
    indexerProvider = mock(ObjectProvider.class);
    propsProvider = mock(ObjectProvider.class);

    when(propsProvider.getIfAvailable()).thenReturn(vectorProperties);
    when(vectorProperties.isEnabled()).thenReturn(true);
    when(indexerProvider.getIfAvailable()).thenReturn(productIndexer);

    importer =
        new ProductImporter(
            facade, products, brands, categories, mapper, indexerProvider, propsProvider);

    honda = new Brand();
    honda.setId(1L);
    honda.setName("Honda");
    honda.setSlug("honda");

    xeGa = new Category();
    xeGa.setId(2L);
    xeGa.setName("Xe tay ga");
    xeGa.setSlug("xe-tay-ga");

    when(brands.findBySlug("honda")).thenReturn(Optional.of(honda));
    when(categories.findBySlug("xe-tay-ga")).thenReturn(Optional.of(xeGa));
    when(products.findBySku(anyString())).thenReturn(Optional.empty());

    when(facade.save(any(), any())).thenReturn(dummyDto(1L));
    SecurityContextHolder.clearContext();
  }

  @AfterEach
  void cleanup() {
    SecurityContextHolder.clearContext();
  }

  // ------------------------------------------------------------------ //
  //  Test cases                                                          //
  // ------------------------------------------------------------------ //

  @Test
  void newProduct_isCreated_andReindexed() throws Exception {
    when(facade.save(isNull(), any())).thenReturn(dummyDto(123L));
    String json = oneProduct("HONDA-TEST-001", "honda", "xe-tay-ga", "MOTORBIKE", 30000000, 5);
    ImportReport report = importer.importFromJson(json);

    assertThat(report.created()).isEqualTo(1);
    assertThat(report.updated()).isEqualTo(0);
    assertThat(report.errors()).isEmpty();
    assertThat(report.affectedProductIds()).containsExactly(123L);
    verify(facade).save(isNull(), any());
    verify(productIndexer).index(123L);
    assertThat(report.reindexStatus()).contains("Thành công: Đã reindex 1 sản phẩm");
  }

  @Test
  void duplicateSku_isUpdated_notCreated() throws Exception {
    Product existing = existingProduct(99L, "HONDA-TEST-001", 0L);
    when(products.findBySku("HONDA-TEST-001")).thenReturn(Optional.of(existing));
    when(facade.save(eq(99L), any())).thenReturn(dummyDto(99L));

    String json = oneProduct("HONDA-TEST-001", "honda", "xe-tay-ga", "MOTORBIKE", 30000000, 5);
    ImportReport report = importer.importFromJson(json);

    assertThat(report.created()).isEqualTo(0);
    assertThat(report.updated()).isEqualTo(1);
    assertThat(report.errors()).isEmpty();
    assertThat(report.affectedProductIds()).containsExactly(99L);
    verify(facade).save(eq(99L), any());
    verify(productIndexer).index(99L);
  }

  @Test
  void runTwice_isIdempotent() throws Exception {
    // Lần 1: tạo mới
    when(facade.save(isNull(), any())).thenReturn(dummyDto(100L));
    String json = oneProduct("HONDA-TEST-IDEM", "honda", "xe-tay-ga", "MOTORBIKE", 30000000, 5);
    ImportReport report1 = importer.importFromJson(json);
    assertThat(report1.created()).isEqualTo(1);
    assertThat(report1.errors()).isEmpty();

    // Lần 2: SKU đã tồn tại -> cập nhật
    Product existing = existingProduct(100L, "HONDA-TEST-IDEM", 1L);
    when(products.findBySku("HONDA-TEST-IDEM")).thenReturn(Optional.of(existing));
    when(facade.save(eq(100L), any())).thenReturn(dummyDto(100L));

    ImportReport report2 = importer.importFromJson(json);
    assertThat(report2.updated()).isEqualTo(1);
    assertThat(report2.created()).isEqualTo(0);
    assertThat(report2.errors()).isEmpty();

    verify(facade, times(2)).save(any(), any());
  }

  @Test
  void missingSku_recordsError_doesNotCallFacade() throws Exception {
    String json =
        """
        [{"name":"Test","brandSlug":"honda","categorySlug":"xe-tay-ga",
          "productType":"MOTORBIKE","price":30000000,"stockQuantity":5}]
        """;
    ImportReport report = importer.importFromJson(json);

    assertThat(report.errors()).hasSize(1);
    assertThat(report.errors().get(0).reason()).contains("sku bắt buộc");
    assertThat(report.created()).isEqualTo(0);
    verifyNoInteractions(facade);
  }

  @Test
  void missingName_recordsError() throws Exception {
    String json =
        """
        [{"sku":"TEST-002","brandSlug":"honda","categorySlug":"xe-tay-ga",
          "productType":"MOTORBIKE","price":30000000,"stockQuantity":5}]
        """;
    ImportReport report = importer.importFromJson(json);

    assertThat(report.errors()).hasSize(1);
    assertThat(report.errors().get(0).reason()).contains("name bắt buộc");
    verifyNoInteractions(facade);
  }

  @Test
  void unknownBrandSlug_recordsError() throws Exception {
    when(brands.findBySlug("unknown-brand")).thenReturn(Optional.empty());
    String json = oneProduct("TEST-003", "unknown-brand", "xe-tay-ga", "MOTORBIKE", 30000000, 5);
    ImportReport report = importer.importFromJson(json);

    assertThat(report.errors()).hasSize(1);
    assertThat(report.errors().get(0).reason()).contains("Brand slug không tồn tại");
    verifyNoInteractions(facade);
  }

  @Test
  void unknownCategorySlug_recordsError() throws Exception {
    when(categories.findBySlug("unknown-cat")).thenReturn(Optional.empty());
    String json = oneProduct("TEST-004", "honda", "unknown-cat", "MOTORBIKE", 30000000, 5);
    ImportReport report = importer.importFromJson(json);

    assertThat(report.errors()).hasSize(1);
    assertThat(report.errors().get(0).reason()).contains("Category slug không tồn tại");
    verifyNoInteractions(facade);
  }

  @Test
  void negativePrice_recordsError() throws Exception {
    String json = oneProduct("TEST-005", "honda", "xe-tay-ga", "MOTORBIKE", -1, 5);
    ImportReport report = importer.importFromJson(json);

    assertThat(report.errors()).hasSize(1);
    assertThat(report.errors().get(0).reason()).contains("price không được âm");
    verifyNoInteractions(facade);
  }

  @Test
  void negativeStock_recordsError() throws Exception {
    String json =
        """
        [{"sku":"TEST-006","name":"Test","brandSlug":"honda","categorySlug":"xe-tay-ga",
          "productType":"MOTORBIKE","price":30000000,"stockQuantity":-1}]
        """;
    ImportReport report = importer.importFromJson(json);

    assertThat(report.errors()).hasSize(1);
    assertThat(report.errors().get(0).reason()).contains("stockQuantity không được âm");
    verifyNoInteractions(facade);
  }

  @Test
  void invalidProductType_recordsError() throws Exception {
    String json = oneProduct("TEST-007", "honda", "xe-tay-ga", "INVALID_TYPE", 30000000, 5);
    ImportReport report = importer.importFromJson(json);

    assertThat(report.errors()).hasSize(1);
    assertThat(report.errors().get(0).reason()).contains("productType không hợp lệ");
    verifyNoInteractions(facade);
  }

  // ------------------------------------------------------------------ //
  //  Yêu cầu 2: SecurityContext luôn được khôi phục trong finally        //
  // ------------------------------------------------------------------ //

  @Test
  void securityContextRestored_onNormalCompletion() throws Exception {
    Authentication originalAuth =
        new UsernamePasswordAuthenticationToken(
            "original-user",
            "cred",
            java.util.List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
    SecurityContextHolder.getContext().setAuthentication(originalAuth);

    String json = oneProduct("HONDA-SEC-001", "honda", "xe-tay-ga", "MOTORBIKE", 30000000, 5);
    importer.importFromJson(json);

    // Bắt buộc sau khi chạy xong, SecurityContext phải trả về nguyên vẹn auth ban đầu
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(originalAuth);
  }

  @Test
  void securityContextRestored_evenWhenExceptionThrown() {
    Authentication originalAuth =
        new UsernamePasswordAuthenticationToken(
            "original-user",
            "cred",
            java.util.List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
    SecurityContextHolder.getContext().setAuthentication(originalAuth);

    // Cố ý truyền JSON lỗi cú pháp để ném Jackson exception
    assertThatThrownBy(() -> importer.importFromJson("INVALID_JSON_SYNTAX"))
        .isInstanceOf(Exception.class);

    // Dù có exception văng ra ngoài, context vẫn phải được khôi phục
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(originalAuth);
  }

  // ------------------------------------------------------------------ //
  //  Yêu cầu 3: Reindex scoped & lỗi embedding không làm hỏng import    //
  // ------------------------------------------------------------------ //

  @Test
  void reindexFailure_doesNotFailImport_andReportsErrorWithGuidance() throws Exception {
    when(facade.save(isNull(), any())).thenReturn(dummyDto(555L));
    // Giả lập lỗi quota embedding (ví dụ Gemini quota exceeded)
    doThrow(new RuntimeException("Quota exceeded for model text-embedding"))
        .when(productIndexer)
        .index(555L);

    String json = oneProduct("HONDA-FAIL-EMBED", "honda", "xe-tay-ga", "MOTORBIKE", 30000000, 5);
    ImportReport report = importer.importFromJson(json);

    // Import vẫn thành công (1 sản phẩm tạo mới được lưu vào DB)
    assertThat(report.created()).isEqualTo(1);
    assertThat(report.errors()).isEmpty();

    // Báo cáo reindex ghi nhận lỗi riêng biệt và hướng dẫn chạy lại
    assertThat(report.reindexStatus())
        .contains("Lỗi:")
        .contains("Quota exceeded")
        .contains("POST /api/admin/ai/reindex");
  }

  @Test
  void reindexSkipped_whenVectorStoreDisabled() throws Exception {
    when(vectorProperties.isEnabled()).thenReturn(false);
    when(facade.save(isNull(), any())).thenReturn(dummyDto(777L));

    String json = oneProduct("HONDA-NO-VEC", "honda", "xe-tay-ga", "MOTORBIKE", 30000000, 5);
    ImportReport report = importer.importFromJson(json);

    assertThat(report.created()).isEqualTo(1);
    verifyNoInteractions(productIndexer);
    assertThat(report.reindexStatus()).contains("Bỏ qua: VectorStore chưa bật");
  }

  // ------------------------------------------------------------------ //
  //  Slug generation test                                                //
  // ------------------------------------------------------------------ //

  @Test
  void slugGeneration_vietnamese() {
    assertThat(ProductImporter.toSlug("Honda Wave Alpha 110")).isEqualTo("honda-wave-alpha-110");
    assertThat(ProductImporter.toSlug("Xe máy điện VinFast")).isEqualTo("xe-may-dien-vinfast");
    assertThat(ProductImporter.toSlug("Đồng hồ đo tốc độ Koso"))
        .isEqualTo("dong-ho-do-toc-do-koso");
    assertThat(ProductImporter.toSlug("Mũ Bảo Hiểm Protec MTV 2T"))
        .isEqualTo("mu-bao-hiem-protec-mtv-2t");
  }

  // ------------------------------------------------------------------ //
  //  Helpers                                                             //
  // ------------------------------------------------------------------ //

  private String oneProduct(
      String sku, String brandSlug, String catSlug, String type, long price, int stock) {
    return String.format(
        """
        [{"sku":"%s","name":"Sản phẩm test %s","brandSlug":"%s","categorySlug":"%s",
          "productType":"%s","price":%d,"stockQuantity":%d}]
        """,
        sku, sku, brandSlug, catSlug, type, price, stock);
  }

  private Product existingProduct(long id, String sku, long version) {
    Product p = new Product();
    p.setId(id);
    p.setSku(sku);
    p.setName("Sản phẩm cũ");
    p.setSlug(ProductImporter.toSlug("Sản phẩm cũ") + "-" + id);
    p.setProductType(ProductType.MOTORBIKE);
    p.setStatus(ProductStatus.ACTIVE);
    p.setPrice(BigDecimal.valueOf(30_000_000));
    p.setStockQuantity(5);
    p.setBrand(honda);
    p.setCategory(xeGa);
    try {
      Field f = Product.class.getDeclaredField("version");
      f.setAccessible(true);
      f.set(p, version);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    return p;
  }

  private ProductDto dummyDto(Long id) {
    return new ProductDto(
        id,
        "TEST-SKU",
        "Test",
        "test",
        ProductType.MOTORBIKE,
        new ProductDto.ReferenceDto(1L, "Honda", "honda"),
        new ProductDto.ReferenceDto(2L, "Xe tay ga", "xe-tay-ga"),
        BigDecimal.valueOf(30_000_000),
        5,
        vn.motoshop.entity.ProductStatus.ACTIVE,
        null,
        0L,
        null,
        null,
        false,
        null,
        java.util.Map.of(),
        java.util.List.of(),
        java.util.List.of(),
        java.util.List.of(),
        java.util.List.of(),
        java.util.List.of(),
        null,
        null,
        0,
        0.0);
  }
}
