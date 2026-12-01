package vn.motoshop.service;

import java.math.BigDecimal;
import java.util.*;
import java.util.AbstractMap;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import vn.motoshop.document.Cart;
import vn.motoshop.dto.*;
import vn.motoshop.dto.CartDto;
import vn.motoshop.dto.CartRequests;
import vn.motoshop.entity.*;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.exception.ApiException;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.security.CurrentUser;

@Service
@PreAuthorize("hasRole('CUSTOMER')")
public class CartService {
  private final CartStore store;
  private final ProductRepository products;
  private final CurrentUser current;
  private final TrackingPublisher tracking;
  private final SelectionService selections;

  public CartService(
      CartStore store,
      ProductRepository products,
      CurrentUser current,
      TrackingPublisher tracking,
      SelectionService selections) {
    this.store = store;
    this.products = products;
    this.current = current;
    this.tracking = tracking;
    this.selections = selections;
  }

  private Product product(Long id) {
    return products.findById(id).orElseThrow(ApiException::notFound);
  }

  private Cart.Key key(Long id, String color, Long variant) {
    SelectionService.Selection selection = selections.resolve(product(id), variant, color);
    return new Cart.Key(id, selection.colorCode(), selection.variantId());
  }

  private void normalize(Map<Cart.Key, Integer> items) {
    TreeMap<Cart.Key, Integer> normalized = new TreeMap<Cart.Key, Integer>();
    items.forEach(
        (k, q) -> {
          Cart.Key resolved = k;
          if (k.variantId() == null)
            try {
              resolved = key(k.productId(), k.colorCode(), null);
            } catch (IllegalArgumentException | ApiException ignored) {
            }
          normalized.merge(resolved, q, Integer::sum);
        });
    items.clear();
    items.putAll(normalized);
  }

  private void validate(Map<Cart.Key, Integer> items) {
    HashMap<String, Integer> totals = new HashMap<String, Integer>();
    for (Map.Entry<Cart.Key, Integer> entry : items.entrySet()) {
      Product p = product(entry.getKey().productId());
      SelectionService.Selection s =
          selections.resolve(p, entry.getKey().variantId(), entry.getKey().colorCode());
      String stockKey = p.getId() + ":" + s.variantId();
      int total = totals.merge(stockKey, entry.getValue(), Integer::sum);
      if (s.price().signum() <= 0)
        throw ApiException.conflict("Phiên bản chưa có giá bán, vui lòng gửi yêu cầu báo giá");
      if (p.getStatus() != ProductStatus.ACTIVE || total > s.stock())
        throw ApiException.conflict("Không đủ tồn kho cho lựa chọn trong giỏ");
    }
  }

  public CartDto get() {
    return dto(store.snapshot(current.id()));
  }

  public CartDto add(CartRequests.Item request) {
    Cart.Key key = key(request.productId(), request.colorCode(), request.variantId());
    CartStore.Snapshot result =
        store.mutate(
            current.id(),
            items -> {
              normalize(items);
              items.merge(key, request.quantity(), Integer::sum);
              validate(items);
            });
    tracking.publish(
        new TrackingPublisher.Event(
            "ADD_TO_CART", current.id(), request.productId(), request.quantity(), key.colorCode()));
    return dto(result);
  }

  public CartDto update(Long id, int quantity) {
    return update(id, quantity, null, null);
  }

  public CartDto update(Long id, int quantity, String color) {
    return update(id, quantity, color, null);
  }

  public CartDto update(Long id, int quantity, String color, Long variant) {
    Cart.Key key = key(id, color, variant);
    AtomicInteger delta = new java.util.concurrent.atomic.AtomicInteger();
    CartStore.Snapshot result =
        store.mutate(
            current.id(),
            items -> {
              normalize(items);
              if (!items.containsKey(key)) throw ApiException.notFound();
              delta.set(quantity - items.get(key));
              items.put(key, quantity);
              validate(items);
            });
    if (delta.get() != 0)
      tracking.publish(
          new TrackingPublisher.Event(
              delta.get() > 0 ? "ADD_TO_CART" : "REMOVE_FROM_CART",
              current.id(),
              id,
              Math.abs(delta.get()),
              key.colorCode()));
    return dto(result);
  }

  public CartDto remove(Long id) {
    return remove(id, null, null);
  }

  public CartDto remove(Long id, String color) {
    return remove(id, color, null);
  }

  public CartDto remove(Long id, String color, Long variant) {
    AtomicReference<Cart.Key> removed = new java.util.concurrent.atomic.AtomicReference<Cart.Key>();
    AtomicInteger quantity = new java.util.concurrent.atomic.AtomicInteger();
    CartStore.Snapshot result =
        store.mutate(
            current.id(),
            items -> {
              List<Cart.Key> found =
                  items.keySet().stream()
                      .filter(
                          k ->
                              k.productId().equals(id)
                                  && Objects.equals(k.variantId(), variant)
                                  && (color == null || color.equals(k.colorCode())))
                      .toList();
              if (found.size() != 1) throw ApiException.conflict("Cần chọn đúng dòng cần xóa");
              removed.set(found.getFirst());
              quantity.set(items.remove(found.getFirst()));
            });
    tracking.publish(
        new TrackingPublisher.Event(
            "REMOVE_FROM_CART", current.id(), id, quantity.get(), removed.get().colorCode()));
    return dto(result);
  }

  public CartDto merge(CartRequests.Merge request) {
    List<AbstractMap.SimpleEntry<Cart.Key, Integer>> lines =
        request.items().stream()
            .map(
                i ->
                    new AbstractMap.SimpleEntry<>(
                        key(i.productId(), i.colorCode(), i.variantId()), i.quantity()))
            .toList();
    CartStore.Snapshot merged =
        store.mutate(
            current.id(),
            items -> {
              normalize(items);
              lines.forEach(i -> items.merge(i.getKey(), i.getValue(), Integer::sum));
              validate(items);
            });
    lines.forEach(
        i ->
            tracking.publish(
                new TrackingPublisher.Event(
                    "ADD_TO_CART",
                    current.id(),
                    i.getKey().productId(),
                    i.getValue(),
                    i.getKey().colorCode())));
    return dto(merged);
  }

  private CartDto dto(CartStore.Snapshot snapshot) {
    ArrayList<CartDto.Item> result = new ArrayList<CartDto.Item>();
    BigDecimal total = BigDecimal.ZERO;
    for (Cart.Line line : snapshot.items()) {
      Product p = products.findById(line.productId()).orElse(null);
      SelectionService.Selection s = null;
      if (p != null)
        try {
          s = selections.resolve(p, line.variantId(), line.colorCode());
        } catch (IllegalArgumentException | ApiException ignored) {
        }
      BigDecimal price = s == null ? (p == null ? BigDecimal.ZERO : p.getPrice()) : s.price();
      BigDecimal subtotal = price.multiply(BigDecimal.valueOf(line.quantity()));
      boolean available =
          p != null
              && p.getStatus() == ProductStatus.ACTIVE
              && s != null
              && s.stock()
                  >= snapshot.items().stream()
                      .filter(
                          other ->
                              other.productId().equals(line.productId())
                                  && Objects.equals(other.variantId(), line.variantId()))
                      .mapToInt(Cart.Line::quantity)
                      .sum();
      result.add(
          new CartDto.Item(
              line.productId(),
              line.colorCode(),
              s == null ? null : s.colorName(),
              line.quantity(),
              p == null ? "Sản phẩm đã ngừng bán" : p.getName(),
              p == null ? null : p.getProductType(),
              price,
              s == null ? 0 : s.stock(),
              available,
              subtotal,
              line.variantId(),
              s == null ? null : s.size()));
      total = total.add(subtotal);
    }
    return new CartDto(List.copyOf(result), total);
  }
}
