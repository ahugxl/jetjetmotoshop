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
    ProductTools tools = new ProductTools(mock(SemanticSearchService.class), catalog);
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
    ProductTools tools = new ProductTools(mock(SemanticSearchService.class), catalog);
    ToolContext context = new ToolContext(Map.of("turn", new ChatTurn(null, 5)));
    assertThat(tools.searchBudgetProducts("xe máy rẻ dưới 10 triệu", context)).isEmpty();
    assertThat(tools.searchBudgetProducts("món ăn rẻ", context)).isEmpty();
    verifyNoInteractions(catalog);
  }
}
