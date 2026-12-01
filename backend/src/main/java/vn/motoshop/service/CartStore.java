package vn.motoshop.service;

import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import org.springframework.dao.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.motoshop.document.Cart;
import vn.motoshop.exception.ApiException;
import vn.motoshop.mongo.CartRepository;

@Service
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class CartStore {
  private final CartRepository carts;

  public CartStore(CartRepository carts) {
    this.carts = carts;
  }

  public record Snapshot(Long userId, Long revision, List<Cart.Line> items) {}

  public Snapshot snapshot(Long userId) {
    Cart cart =
        carts
            .findById("user-" + userId)
            .filter(
                c ->
                    c.getUpdatedAt() != null
                        && c.getUpdatedAt()
                            .isAfter(Instant.now().minus(java.time.Duration.ofDays(30))))
            .orElse(null);
    return cart == null
        ? new Snapshot(userId, null, List.of())
        : new Snapshot(userId, cart.getRevision(), List.copyOf(cart.getItems()));
  }

  public Snapshot mutate(Long userId, Consumer<Map<Cart.Key, Integer>> mutation) {
    for (int attempt = 0; attempt < 4; attempt++) {
      Cart cart = carts.findById("user-" + userId).orElseGet(Cart::new);
      Map<Cart.Key, Integer> items = new TreeMap<>();
      if (cart.getUpdatedAt() != null
          && cart.getUpdatedAt().isAfter(Instant.now().minus(java.time.Duration.ofDays(30))))
        cart.getItems().forEach(i -> items.merge(i.key(), i.quantity(), Integer::sum));
      mutation.accept(items);
      if (items.size() > 100 || items.values().stream().anyMatch(q -> q < 1 || q > 99))
        throw ApiException.conflict("Giỏ tối đa 100 sản phẩm, mỗi sản phẩm 1–99 đơn vị");
      cart.setId("user-" + userId);
      cart.setUserId(userId);
      cart.setUpdatedAt(Instant.now());
      cart.setItems(
          items.entrySet().stream()
              .map(
                  e ->
                      new Cart.Line(
                          e.getKey().productId(),
                          e.getKey().colorCode(),
                          e.getValue(),
                          e.getKey().variantId()))
              .toList());
      try {
        Cart saved = carts.save(cart);
        return new Snapshot(userId, saved.getRevision(), List.copyOf(saved.getItems()));
      } catch (OptimisticLockingFailureException | DuplicateKeyException ex) {
        if (attempt == 3) throw ApiException.conflict("Giỏ đã thay đổi, vui lòng tải lại");
      }
    }
    throw new IllegalStateException();
  }

  public boolean removePurchased(Snapshot purchased) {
    Cart cart = carts.findById("user-" + purchased.userId()).orElse(null);
    if (cart == null) return true;
    // Nếu có chỉnh giỏ mới, không xóa nhầm phần người dùng vừa thay đổi.
    if (!Objects.equals(cart.getRevision(), purchased.revision())) return false;
    Set<Cart.Key> ids =
        purchased.items().stream().map(Cart.Line::key).collect(java.util.stream.Collectors.toSet());
    cart.setItems(cart.getItems().stream().filter(i -> !ids.contains(i.key())).toList());
    cart.setUpdatedAt(Instant.now());
    try {
      carts.save(cart);
      return true;
    } catch (OptimisticLockingFailureException ex) {
      return false;
    }
  }
}
