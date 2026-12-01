package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import vn.motoshop.cart.GuestCart;
import vn.motoshop.dto.*;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.entity.*;
import vn.motoshop.security.CurrentUser;

class WebCartServiceTest {
  private final GuestCart guest = new GuestCart();
  private final CartService carts = mock(CartService.class);
  private final ProductFacade products = mock(ProductFacade.class);
  private final StoreBusinessService store = mock(StoreBusinessService.class);
  private final CurrentUser current = mock(CurrentUser.class);
  private final WebCartService service =
      new WebCartService(guest, carts, products, store, current);

  private void product() {
    ProductDto.ReferenceDto ref = new ProductDto.ReferenceDto(1L, "Hãng", "hang");
    when(products.get("1", false))
        .thenReturn(
            new ProductDto(
                1L,
                "TEST",
                "Xe",
                "xe",
                ProductType.MOTORBIKE,
                ref,
                ref,
                BigDecimal.TEN,
                3,
                ProductStatus.ACTIVE,
                "/image.svg",
                0L,
                null,
                null,
                true,
                "",
                Map.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                0,
                0));
    when(store.variants(1L)).thenReturn(List.of(
        new StoreBusinessService.VariantView(11L, 1L, "RED", "Đỏ", "red", "Đỏ",
            null, BigDecimal.TEN, 1, 0, true),
        new StoreBusinessService.VariantView(12L, 1L, "BLACK", "Đen", "black", "Đen",
            null, BigDecimal.TEN, 2, 0, true)));
  }

  @Test
  void guestColorsStaySeparateAndSelectedColorStockChecked() {
    when(current.optionalId()).thenReturn(null);
    product();
    service.add(new CartRequests.Item(1L, 1, "red"));
    service.add(new CartRequests.Item(1L, 2, "black"));
    assertThat(service.get().items()).hasSize(2);
    assertThat(service.get().totalAmount()).isEqualByComparingTo("30");
    assertThatThrownBy(() -> service.add(new CartRequests.Item(1L, 1, "red")))
        .isInstanceOf(IllegalArgumentException.class);
    service.update(1L, 0, "red", 11L);
    assertThat(guest.getItems()).containsExactly(new CartRequests.Item(1L, 2, "black", 12L));
  }

  @Test
  void loginMergesOnceAndOnlyClearsAfterSuccess() {
    guest.put(1L, "red", 2);
    when(current.optionalId()).thenReturn(5L);
    when(carts.get()).thenReturn(new CartDto(List.of(), BigDecimal.ZERO));
    doThrow(new IllegalStateException("Mongo unavailable")).when(carts).merge(any());
    assertThatThrownBy(service::get).isInstanceOf(IllegalStateException.class);
    assertThat(guest.getItems()).hasSize(1);
    reset(carts);
    when(carts.get()).thenReturn(new CartDto(List.of(), BigDecimal.ZERO));
    service.get();
    service.get();
    verify(carts, times(1))
        .merge(new CartRequests.Merge(List.of(new CartRequests.Item(1L, 2, "red"))));
    assertThat(guest.getItems()).isEmpty();
  }

  @Test
  void productFormKeepsStableColorsAndDynamicSpecs() {
    ProductForm f = new ProductForm();
    f.setSpecs("engineCc=150\ntransmission=Tự động");
    f.setColors("Đỏ|red|#cc2222|/red.svg|/red-detail.svg|5");
    ProductRequest r = f.toRequest();
    assertThat(r.specs()).containsEntry("engineCc", "150");
    assertThat(r.colors().getFirst().code()).isEqualTo("red");
    assertThat(r.colors().getFirst().gallery()).containsExactly("/red-detail.svg");
    assertThat(r.colors().getFirst().stockQuantity()).isEqualTo(5);
    f.setSpecs("invalid");
    assertThatThrownBy(f::toRequest).isInstanceOf(IllegalArgumentException.class);
  }
}
