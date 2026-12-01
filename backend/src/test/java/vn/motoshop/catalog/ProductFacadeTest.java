package vn.motoshop.catalog;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.Brand;
import vn.motoshop.entity.Category;
import vn.motoshop.entity.Product;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;
import vn.motoshop.exception.ApiException;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.service.ProductCoreService;
import vn.motoshop.service.ProductDetailsService;
import vn.motoshop.service.ProductFacade;

class ProductFacadeTest {
  ProductRepository products;
  ProductDetailsRepository details;
  ProductFacade facade;

  @BeforeEach
  void setup() {
    products = mock(ProductRepository.class);
    details = mock(ProductDetailsRepository.class);
    facade =
        new ProductFacade(
            products,
            details,
            mock(ProductCoreService.class),
            mock(ProductDetailsService.class));
  }

  private Product product() {
    Product p = new Product();
    p.setId(1L);
    p.setName("Xe demo");
    p.setSlug("xe-demo");
    p.setSku("DEMO");
    p.setProductType(ProductType.MOTORBIKE);
    p.setPrice(new BigDecimal("35000000"));
    p.setStockQuantity(3);
    p.setStatus(ProductStatus.ACTIVE);
    Brand b = new Brand();
    b.setId(1L);
    b.setName("Honda");
    b.setSlug("honda");
    p.setBrand(b);
    Category c = new Category();
    c.setId(1L);
    c.setName("Xe máy");
    c.setSlug("xe-may");
    p.setCategory(c);
    return p;
  }

  @Test
  void composesSqlMoneyAndMongoSpecs() {
    when(products.findById(1L)).thenReturn(Optional.of(product()));
    ProductDetails d = new ProductDetails();
    d.setProductId(1L);
    d.setSpecs(Map.of("engineCc", "110"));
    when(details.findByProductId(1L)).thenReturn(Optional.of(d));
    ProductDto dto = facade.get("1", false);
    assertThat(dto.price()).isEqualByComparingTo("35000000");
    assertThat(dto.stockQuantity()).isEqualTo(3);
    assertThat(dto.specs()).containsEntry("engineCc", "110");
    assertThat(dto.detailsAvailable()).isTrue();
  }

  @Test
  void missingMongoDoesNotInventSpecs() {
    when(products.findBySlug("xe-demo")).thenReturn(Optional.of(product()));
    when(details.findByProductId(1L)).thenReturn(Optional.empty());
    ProductDto dto = facade.get("xe-demo", false);
    assertThat(dto.detailsAvailable()).isFalse();
    assertThat(dto.specs()).isEmpty();
  }

  @Test
  void hidesDraftAndArchivedFromPublic() {
    for (ProductStatus status : List.of(ProductStatus.DRAFT, ProductStatus.ARCHIVED)) {
      Product p = product();
      p.setStatus(status);
      when(products.findById(1L)).thenReturn(Optional.of(p));
      assertThatThrownBy(() -> facade.get("1", false)).isInstanceOf(ApiException.class);
    }
    verifyNoInteractions(details);
  }

  @Test
  void rejectsInvalidPriceRangeBeforeDatabaseQuery() {
    assertThatThrownBy(
            () ->
                facade.list(
                    null,
                    null,
                    null,
                    new BigDecimal("100"),
                    new BigDecimal("10"),
                    null,
                    0,
                    20,
                    "newest",
                    false))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(products, details);
  }

  @Test
  void sqlStockOverridesAnyMongoQuantityAndMissingAllocationIsZero() {
    when(products.findById(1L)).thenReturn(Optional.of(product()));
    ProductDetails productDetails = new ProductDetails();
    productDetails.setColors(
        List.of(
            new vn.motoshop.dto.ProductColor("Đen", "black", null, null, List.of(), 999),
            new vn.motoshop.dto.ProductColor("Đỏ", "red", null, null, List.of(), 999)));
    when(details.findByProductId(1L)).thenReturn(Optional.of(productDetails));
    vn.motoshop.entity.ProductVariant black = new vn.motoshop.entity.ProductVariant();
    black.setColorCode("black");
    black.setStockQuantity(2);
    black.setActive(true);
    Product catalogProduct = products.findById(1L).orElseThrow();
    catalogProduct.getVariants().add(black);
    assertThat(facade.get("1", false).colors())
        .extracting(vn.motoshop.dto.ProductColor::stockQuantity)
        .containsExactly(2, 0);
  }
}
