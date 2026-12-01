package vn.motoshop.service;

import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.motoshop.cart.GuestCart;
import vn.motoshop.dto.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
@RequiredArgsConstructor
public class WebCartService {
  private final GuestCart guest;
  private final CartService carts;
  private final ProductFacade products;
  private final StoreBusinessService store;
  private final CurrentUser current;

  private void merge() {
    if (current.optionalId() != null && !guest.getItems().isEmpty()) {
      carts.merge(new CartRequests.Merge(guest.getItems()));
      guest.clear();
    }
  }

  private StoreBusinessService.VariantView selection(
      Long productId, String colorCode, Long variantId) {
    boolean hasColors = !products.get(productId.toString(), false).colors().isEmpty();
    List<StoreBusinessService.VariantView> matches = new ArrayList<>();
    for (StoreBusinessService.VariantView variant : store.variants(productId)) {
      if (!variant.active()) continue;
      if (hasColors && variant.colorCode() == null) continue;
      if (variantId != null && !variantId.equals(variant.id())) continue;
      if (colorCode != null && !colorCode.equals(variant.colorCode())) continue;
      matches.add(variant);
    }
    if (matches.size() != 1)
      throw new IllegalArgumentException("Vui lòng chọn đúng phiên bản, màu và kích cỡ");
    return matches.getFirst();
  }

  public CartDto get() {
    merge();
    if (current.optionalId() != null) return carts.get();
    List<CartDto.Item> items = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (CartRequests.Item item : guest.getItems()) {
      ProductDto product = null;
      StoreBusinessService.VariantView variant = null;
      try {
        product = products.get(item.productId().toString(), false);
        variant = selection(item.productId(), item.colorCode(), item.variantId());
      } catch (ApiException | IllegalArgumentException exception) {
        // Stale selections remain visible and removable; never silently choose another SKU.
      }
      BigDecimal price =
          variant == null ? product == null ? BigDecimal.ZERO : product.price() : variant.price();
      BigDecimal subtotal = price.multiply(BigDecimal.valueOf(item.quantity()));
      int stock = variant == null ? 0 : variant.stockQuantity();
      items.add(
          new CartDto.Item(
              item.productId(),
              item.colorCode(),
              variant == null ? item.colorCode() : variant.colorName(),
              item.quantity(),
              product == null ? "Sản phẩm đã ngừng bán" : product.name(),
              product == null ? null : product.type(),
              price,
              stock,
              variant != null && price.signum() > 0 && stock >= item.quantity(),
              subtotal,
              item.variantId(),
              variant == null ? null : variant.size()));
      total = total.add(subtotal);
    }
    return new CartDto(items, total);
  }

  public void add(CartRequests.Item item) {
    merge();
    if (current.optionalId() != null) {
      carts.add(item);
      return;
    }
    StoreBusinessService.VariantView variant =
        selection(item.productId(), item.colorCode(), item.variantId());
    int quantity = item.quantity();
    for (CartRequests.Item existing : guest.getItems())
      if (existing.productId().equals(item.productId())
          && Objects.equals(existing.variantId(), variant.id()))
        quantity = Math.addExact(quantity, existing.quantity());
    update(item.productId(), quantity, variant.colorCode(), variant.id());
  }

  public void update(Long id, int quantity, String colorCode) {
    update(id, quantity, colorCode, null);
  }

  public void update(Long id, int quantity, String colorCode, Long variantId) {
    if (quantity < 0 || quantity > 99) throw new IllegalArgumentException("Số lượng từ 0 đến 99");
    merge();
    if (current.optionalId() != null) {
      if (quantity == 0) carts.remove(id, colorCode, variantId);
      else carts.update(id, quantity, colorCode, variantId);
      return;
    }
    if (quantity == 0) {
      guest.put(id, colorCode, 0, variantId);
      return;
    }
    StoreBusinessService.VariantView variant = selection(id, colorCode, variantId);
    if (variant.price().signum() <= 0 || quantity > variant.stockQuantity())
      throw new IllegalArgumentException("Phiên bản chưa có giá hoặc không đủ tồn kho");
    guest.put(id, variant.colorCode(), quantity, variant.id());
  }
}
