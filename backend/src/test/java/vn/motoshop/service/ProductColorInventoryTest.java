package vn.motoshop.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.motoshop.dto.ProductForm;
import vn.motoshop.entity.Brand;
import vn.motoshop.entity.Category;
import vn.motoshop.entity.Product;
import vn.motoshop.entity.ProductVariant;
import vn.motoshop.repository.BrandRepository;
import vn.motoshop.repository.CategoryRepository;
import vn.motoshop.repository.ProductRepository;

class ProductColorInventoryTest {
  private final ProductRepository products = mock(ProductRepository.class);
  private final BrandRepository brands = mock(BrandRepository.class);
  private final CategoryRepository categories = mock(CategoryRepository.class);
  private final EntityManager db = mock(EntityManager.class);
  private final StoreBusinessService business = mock(StoreBusinessService.class);
  private final ProductCoreService service = new ProductCoreService(products, brands, categories,
      mock(ApplicationEventPublisher.class), db, business);
  private final List<ProductVariant> persisted = new ArrayList<>();
  private final ProductForm form = new ProductForm();

  @BeforeEach
  void setup() {
    when(brands.findById(1L)).thenReturn(java.util.Optional.of(new Brand()));
    when(categories.findById(1L)).thenReturn(java.util.Optional.of(new Category()));
    when(products.saveAndFlush(any())).thenAnswer(invocation -> {
      Product product = invocation.getArgument(0);
      product.setId(1L);
      product.setVersion(2L);
      return product;
    });
    doAnswer(invocation -> {
      persisted.add(invocation.getArgument(0));
      return null;
    }).when(db).persist(any(ProductVariant.class));
    form.setSku("TEST-COLOR");
    form.setName("Sản phẩm thử");
    form.setSlug("san-pham-thu");
    form.setBrandId(1L);
    form.setCategoryId(1L);
    form.setPrice(BigDecimal.TEN);
    form.setStockQuantity(999);
  }

  @Test
  void createsOneVariantPerColorAndComputesTotalFromVariantStock() {
    form.setColors("Đen|black||||2\nĐỏ|red||||5");
    service.stage(null, form.toRequest());
    assertThat(persisted).hasSize(2);
    assertThat(persisted).extracting(ProductVariant::getColorCode).containsExactly("black", "red");
    assertThat(persisted).extracting(ProductVariant::getStockQuantity).containsExactly(2, 5);
    assertThat(persisted.getFirst().getProduct().getStockQuantity()).isEqualTo(7);
  }

  @Test
  void uncoloredProductCreatesOneNeutralVariant() {
    form.setStockQuantity(4);
    service.stage(null, form.toRequest());
    assertThat(persisted).singleElement().satisfies(variant -> {
      assertThat(variant.getColorCode()).isNull();
      assertThat(variant.getStockQuantity()).isEqualTo(4);
      assertThat(variant.getSku()).isEqualTo("TEST-COLOR-DEFAULT");
    });
  }
}
