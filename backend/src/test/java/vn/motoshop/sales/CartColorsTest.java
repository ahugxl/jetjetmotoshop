package vn.motoshop.sales;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import vn.motoshop.document.*;
import vn.motoshop.document.Cart;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.dto.*;
import vn.motoshop.dto.CartDto;
import vn.motoshop.entity.*;
import vn.motoshop.entity.Product;
import vn.motoshop.mongo.*;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.security.CurrentUser;
import vn.motoshop.service.*;
import vn.motoshop.service.CartStore;
import vn.motoshop.service.TrackingPublisher;

class CartColorsTest {
  final CartRepository repository = mock(CartRepository.class);
  final SelectionService selections = mock(SelectionService.class);
  final ProductDetailsRepository details = mock(ProductDetailsRepository.class);
  final ProductRepository products = mock(ProductRepository.class);
  final CurrentUser current = mock(CurrentUser.class);
  final TrackingPublisher tracking = mock(TrackingPublisher.class);
  final AtomicReference<Cart> saved = new AtomicReference<>();
  CartService service;

  @BeforeEach
  void setup() {
    when(current.id()).thenReturn(9L);
    Product p = new Product();
    p.setId(1L);
    p.setName("Demo");
    p.setStatus(ProductStatus.ACTIVE);
    p.setProductType(ProductType.ACCESSORY);
    p.setStockQuantity(5);
    p.setPrice(new BigDecimal("100"));
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(products.findAllById(any())).thenReturn(List.of(p));
    ProductDetails d = new ProductDetails();
    d.setColors(
        List.of(
            new ProductColor("Đen", "black", null, null, List.of()),
            new ProductColor("Đỏ", "red", null, null, List.of())));
    when(details.findByProductId(1L)).thenReturn(Optional.of(d));
    for (String code : List.of("black", "red")) {
      long variantId = code.equals("black") ? 11L : 12L;
      int stock = code.equals("black") ? 3 : 2;
      SelectionService.Selection selection = new SelectionService.Selection(
          variantId, code, code.equals("black") ? "Đen" : "Đỏ", null,
          new BigDecimal("100"), stock, 0);
      when(selections.resolve(eq(p), isNull(), eq(code))).thenReturn(selection);
      when(selections.resolve(eq(p), eq(variantId), eq(code))).thenReturn(selection);
    }
    when(selections.resolve(eq(p), isNull(), isNull()))
        .thenReturn(new SelectionService.Selection(11L, "black", "Đen", null,
            new BigDecimal("100"), 3, 0));
    when(selections.resolve(eq(p), isNull(), eq("pink")))
        .thenThrow(new IllegalArgumentException("Màu không hợp lệ"));
    when(repository.findById(anyString())).thenAnswer(i -> Optional.ofNullable(copy(saved.get())));
    when(repository.save(any()))
        .thenAnswer(
            i -> {
              Cart c = i.getArgument(0);
              c.setRevision(c.getRevision() == null ? 0 : c.getRevision() + 1);
              saved.set(copy(c));
              return c;
            });
    service =
        new CartService(
            new CartStore(repository),
            products,
            current,
            tracking,
            selections);
  }

  Cart copy(Cart c) {
    if (c == null) return null;
    Cart result = new Cart();
    result.setId(c.getId());
    result.setUserId(c.getUserId());
    result.setRevision(c.getRevision());
    result.setUpdatedAt(c.getUpdatedAt());
    result.setItems(new ArrayList<>(c.getItems()));
    return result;
  }

  @Test
  void twoColorsAreTwoLinesAndMergeUpdateRemoveUseCompositeKey() {
    service.add(new CartRequests.Item(1L, 1, "black"));
    service.add(new CartRequests.Item(1L, 1, "red"));
    CartDto cart =
        service.merge(new CartRequests.Merge(List.of(new CartRequests.Item(1L, 2, "black"))));
    assertThat(cart.items()).hasSize(2);
    assertThat(cart.items())
        .filteredOn(i -> "black".equals(i.colorCode()))
        .singleElement()
        .satisfies(i -> assertThat(i.quantity()).isEqualTo(3));
    service.update(1L, 2, "red", 12L);
    service.remove(1L, "black", 11L);
    assertThat(service.get().items())
        .singleElement()
        .satisfies(
            i -> {
              assertThat(i.colorCode()).isEqualTo("red");
              assertThat(i.quantity()).isEqualTo(2);
            });
    verify(tracking, times(2))
        .publish(new TrackingPublisher.Event("ADD_TO_CART", 9L, 1L, 1, "red"));
  }

  @Test
  void rejectsUnknownColorAndChecksSelectedColorOnly() {
    assertThatThrownBy(() -> service.add(new CartRequests.Item(1L, 1, "pink")))
        .isInstanceOf(IllegalArgumentException.class);
    service.add(new CartRequests.Item(1L, 3, "black"));
    assertThatThrownBy(() -> service.add(new CartRequests.Item(1L, 3, "red")))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    assertThat(service.get().items()).hasSize(1);
  }

  @Test
  void separateColorLimitsAndCartAvailability() {
    service.add(new CartRequests.Item(1L, 3, "black"));
    service.add(new CartRequests.Item(1L, 2, "red"));
    assertThat(service.get().items()).allSatisfy(item -> assertThat(item.available()).isTrue());
    assertThat(service.get().items()).extracting(CartDto.Item::stockQuantity).containsExactly(3, 2);
    assertThatThrownBy(() -> service.update(1L, 3, "red", 12L))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    assertThat(service.get().items())
        .filteredOn(item -> "red".equals(item.colorCode()))
        .singleElement()
        .satisfies(item -> assertThat(item.quantity()).isEqualTo(2));
  }

  @Test
  void oldCartLineDefaultsOnceAndCoalescesWithExplicitColor() {
    Cart c = new Cart();
    c.setId("user-9");
    c.setUserId(9L);
    c.setRevision(0L);
    c.setUpdatedAt(Instant.now());
    c.setItems(List.of(new Cart.Line(1L, 1)));
    saved.set(c);
    CartDto result = service.add(new CartRequests.Item(1L, 1, "black"));
    assertThat(result.items())
        .singleElement()
        .satisfies(
            i -> {
              assertThat(i.colorCode()).isEqualTo("black");
              assertThat(i.quantity()).isEqualTo(2);
            });
  }

  @Test
  void postPurchaseCleanupDoesNotRemoveAnotherColorOfTheSameProduct() {
    service.add(new CartRequests.Item(1L, 1, "black"));
    service.add(new CartRequests.Item(1L, 1, "red"));
    CartStore store = new CartStore(repository);
    CartStore.Snapshot snapshot = store.snapshot(9L);
    CartStore.Snapshot purchased =
        new CartStore.Snapshot(
            9L,
            snapshot.revision(),
            snapshot.items().stream().filter(line -> "red".equals(line.colorCode())).toList());
    assertThat(store.removePurchased(purchased)).isTrue();
    assertThat(service.get().items()).extracting(CartDto.Item::colorCode).containsExactly("black");
  }

  @Test
  void productWithoutColorsStoresNullAndRejectsExplicitCode() {
    Product product = products.findById(1L).orElseThrow();
    when(selections.resolve(eq(product), isNull(), isNull()))
        .thenReturn(new SelectionService.Selection(13L, null, null, null,
            new BigDecimal("100"), 5, 0));
    when(selections.resolve(eq(product), eq(13L), isNull()))
        .thenReturn(new SelectionService.Selection(13L, null, null, null,
            new BigDecimal("100"), 5, 0));
    when(selections.resolve(eq(product), isNull(), eq("red")))
        .thenThrow(new IllegalArgumentException("Sản phẩm không có màu"));
    assertThat(service.add(new CartRequests.Item(1L, 1)).items())
        .singleElement()
        .satisfies(i -> assertThat(i.colorCode()).isNull());
    assertThatThrownBy(() -> service.add(new CartRequests.Item(1L, 1, "red")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
