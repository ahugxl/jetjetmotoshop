package vn.motoshop.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.motoshop.entity.Product;
import vn.motoshop.entity.ProductVariant;
import vn.motoshop.exception.ApiException;
import vn.motoshop.dto.ProductColor;

class SelectionServiceTest {
  private final EntityManager db = mock(EntityManager.class);
  private final ProductColorService colors = mock(ProductColorService.class);
  private final SelectionService service = new SelectionService(db, colors);
  private final Product product = new Product();
  private final TypedQuery<ProductVariant> query = mock(TypedQuery.class);

  @BeforeEach
  void setup() {
    product.setId(1L);
    ProductVariant black = variant(11L, "black", 3);
    ProductVariant red = variant(12L, "red", 2);
    when(db.createQuery(org.mockito.ArgumentMatchers.anyString(),
        org.mockito.ArgumentMatchers.eq(ProductVariant.class))).thenReturn(query);
    when(query.setParameter("product", product)).thenReturn(query);
    when(query.getResultList()).thenReturn(List.of(black, red));
  }

  @Test
  void resolvesExactVariantAndItsOwnStock() {
    SelectionService.Selection selected = service.resolve(product, 12L, "red");
    assertThat(selected.variantId()).isEqualTo(12L);
    assertThat(selected.stock()).isEqualTo(2);
    assertThat(selected.price()).isEqualByComparingTo("120");
  }

  @Test
  void rejectsColorThatDoesNotBelongToSelectedVariant() {
    assertThatThrownBy(() -> service.resolve(product, 11L, "red"))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("Màu không thuộc");
    assertThatThrownBy(() -> service.resolve(product, null, "pink"))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void uncoloredVariantCannotBeOrderedAsRed() {
    when(query.getResultList()).thenReturn(List.of(variant(13L, null, 5)));
    assertThatThrownBy(() -> service.resolve(product, null, "red"))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void legacyNeutralStockCannotSellColoredProductBeforeAllocation() {
    when(query.getResultList()).thenReturn(List.of(variant(13L, null, 5)));
    when(colors.colors(1L)).thenReturn(List.of(
        new ProductColor("Đen", "black", null, null, List.of())));
    assertThatThrownBy(() -> service.resolve(product, 13L, null))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("phân bổ tồn kho");
  }

  private ProductVariant variant(Long id, String color, int stock) {
    ProductVariant variant = new ProductVariant();
    variant.setId(id);
    variant.setProduct(product);
    variant.setColorCode(color);
    variant.setColorName(color);
    variant.setPrice(new BigDecimal("120"));
    variant.setStockQuantity(stock);
    variant.setActive(true);
    return variant;
  }
}
