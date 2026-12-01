package vn.motoshop.cart;

import java.util.*;

import java.io.Serializable;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;
import vn.motoshop.dto.CartRequests;

@Component
@SessionScope
public class GuestCart implements Serializable {
  private final List<CartRequests.Item> items = new ArrayList<>();

  public List<CartRequests.Item> getItems() {
    return new ArrayList<>(items);
  }

  public void put(Long id, String color, int quantity) {
    put(id, color, quantity, null);
  }

  public void put(Long id, String color, int quantity, Long variantId) {
    items.removeIf(
        i ->
            i.productId().equals(id)
                && java.util.Objects.equals(i.colorCode(), color)
                && java.util.Objects.equals(i.variantId(), variantId));
    if (quantity > 0 && items.size() >= 100)
      throw new IllegalArgumentException("Giỏ tối đa 100 dòng");
    if (quantity > 0) items.add(new CartRequests.Item(id, quantity, color, variantId));
  }

  public void clear() {
    items.clear();
  }
}
