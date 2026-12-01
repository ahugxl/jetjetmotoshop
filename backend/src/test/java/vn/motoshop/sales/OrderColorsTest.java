package vn.motoshop.sales;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.entity.Order;
import vn.motoshop.entity.OrderItem;
import vn.motoshop.entity.Product;
import vn.motoshop.entity.ProductType;
import vn.motoshop.entity.ProductVariant;
import vn.motoshop.entity.User;

class OrderColorsTest {
  @Test
  void orderDtoKeepsColorAndVariantSnapshotAfterCatalogChanges() {
    User user = new User();
    user.setId(7L);
    Product product = new Product();
    product.setId(1L);
    product.setProductType(ProductType.ACCESSORY);
    ProductVariant black = variant(11L, product, "black", "Đen mới");
    ProductVariant red = variant(12L, product, "red", "Đỏ mới");
    Order order = new Order();
    order.setId(19L);
    order.setUser(user);
    order.setStatus("DONE");
    order.setTotalAmount(new BigDecimal("300"));
    order.setCreatedAt(Instant.now());
    OrderItem blackLine = line(order, product, black, "black", "Đen lúc mua", 2);
    OrderItem redLine = line(order, product, red, "red", "Đỏ lúc mua", 1);

    OrderDto result = OrderDto.from(order, List.of(blackLine, redLine));

    assertThat(result.items()).extracting(OrderDto.Item::variantId).containsExactly(11L, 12L);
    assertThat(result.items()).extracting(OrderDto.Item::colorName)
        .containsExactly("Đen lúc mua", "Đỏ lúc mua");
    assertThat(result.totalAmount()).isEqualByComparingTo("300");
  }

  private ProductVariant variant(Long id, Product product, String code, String name) {
    ProductVariant variant = new ProductVariant();
    variant.setId(id);
    variant.setProduct(product);
    variant.setColorCode(code);
    variant.setColorName(name);
    return variant;
  }

  private OrderItem line(Order order, Product product, ProductVariant variant, String color,
      String snapshot, int quantity) {
    OrderItem item = new OrderItem();
    item.setOrder(order);
    item.setProduct(product);
    item.setVariant(variant);
    item.setProductNameSnapshot("Mũ demo");
    item.setColorCode(color);
    item.setColorName(snapshot);
    item.setSkuSnapshot("SKU-" + color);
    item.setVariantNameSnapshot(snapshot);
    item.setUnitPrice(new BigDecimal("100"));
    item.setQuantity(quantity);
    return item;
  }
}
