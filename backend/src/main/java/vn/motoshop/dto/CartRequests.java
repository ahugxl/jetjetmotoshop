package vn.motoshop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;

public final class CartRequests {
  private CartRequests() {}

  public record Item(
      @NotNull @Positive Long productId,
      @Min(1) @Max(99) int quantity,
      @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,39}") String colorCode,
      @Positive Long variantId) {
    public Item(Long productId, int quantity) {
      this(productId, quantity, null, null);
    }

    public Item(Long productId, int quantity, String colorCode) {
      this(productId, quantity, colorCode, null);
    }
  }

  public record Quantity(@Min(1) @Max(99) int quantity) {}

  public record Merge(@NotNull @Size(max = 100) List<@NotNull @Valid Item> items) {}
}
