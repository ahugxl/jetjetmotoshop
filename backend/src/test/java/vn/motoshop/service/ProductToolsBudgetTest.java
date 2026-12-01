package vn.motoshop.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.ProductType;

class ProductToolsBudgetTest {
  @Test
  void cheapMotorbikeRequestUsesPublicPricesAndIgnoresOutOfStock() {
    ProductFacade catalog = mock(ProductFacade.class);
    ProductDto unavailable = mock(ProductDto.class);
    ProductDto available = mock(ProductDto.class);
    when(available.id()).thenReturn(1L);
    when(available.stockQuantity()).thenReturn(2);
    when(catalog.list(ProductType.MOTORBIKE, null, null, BigDecimal.ONE, null, null,
        0, 10, "priceAsc", false)).thenReturn(
            new PageResponse<>(List.of(unavailable, available), 0, 10, 2, 1));
    ProductTools tools = new ProductTools(mock(SemanticSearchService.class), catalog, mock(StoreBusinessService.class));
    ChatTurn turn = new ChatTurn(null, 5);
    assertThat(tools.searchBudgetProducts("xe máy rẻ á", new ToolContext(Map.of("turn", turn))))
        .containsExactly(available);
    assertThat(turn.productIds).containsExactly(1L);
    assertThat(tools.searchProducts("rẻ", "MOTORBIKE", null, null, null,
        new ToolContext(Map.of("turn", new ChatTurn(null, 5))))).containsExactly(available);
  }

  @Test
  void doesNotGuessAnExplicitNumericBudgetOrUnrelatedQuery() {
    ProductFacade catalog = mock(ProductFacade.class);
    ProductTools tools = new ProductTools(mock(SemanticSearchService.class), catalog, mock(StoreBusinessService.class));
    ToolContext context = new ToolContext(Map.of("turn", new ChatTurn(null, 5)));
    assertThat(tools.searchBudgetProducts("xe máy rẻ dưới 10 triệu", context)).isEmpty();
    assertThat(tools.searchBudgetProducts("món ăn rẻ", context)).isEmpty();
    verifyNoInteractions(catalog);
  }

  @Test
  void exactProductNameDoesNotNeedASecondVectorLookup() {
    SemanticSearchService search = mock(SemanticSearchService.class);
    ProductFacade catalog = mock(ProductFacade.class);
    ProductDto product = mock(ProductDto.class);
    when(product.id()).thenReturn(139L);
    when(product.name()).thenReturn("Honda Vision");
    when(product.stockQuantity()).thenReturn(1);
    when(catalog.list(ProductType.MOTORBIKE, null, null, null, null, "Honda Vision", 0, 10, "name", false))
        .thenReturn(new PageResponse<>(List.of(product), 0, 10, 1, 1));
    ProductTools tools = new ProductTools(search, catalog, mock(StoreBusinessService.class));
    assertThat(tools.searchProducts("Honda Vision", "MOTORBIKE", null, null, null,
        new ToolContext(Map.of("turn", new ChatTurn(null, 5))))).containsExactly(product);
    verifyNoInteractions(search);
  }

  @Test
  void variantToolProvidesTheSqlIdNeededToPrepareAnOrder() {
    StoreBusinessService business = mock(StoreBusinessService.class);
    StoreBusinessService.VariantView variant = new StoreBusinessService.VariantView(
        349L, 139L, "VISION-SILVER", "Thể thao", "silver", "Bạc đen", null,
        new BigDecimal("36808363"), 1, 24, true);
    when(business.variants(139L)).thenReturn(List.of(variant));
    ProductTools tools = new ProductTools(mock(SemanticSearchService.class), mock(ProductFacade.class), business);
    ChatTurn turn = new ChatTurn(null, 5);
    assertThat(tools.getProductVariants(139L, new ToolContext(Map.of("turn", turn))))
        .containsExactly(variant);
    assertThat(turn.tools).containsExactly("getProductVariants");
    assertThat(turn.productIds).containsExactly(139L);
  }
}
