package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CartItemForm {
  @jakarta.validation.constraints.Positive private Long variantId;
  @NotNull @Positive private Long productId;

  @Min(1)
  @Max(99)
  private int quantity;

  @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,39}")
  private String colorCode;

  public CartRequests.Item toRequest() {
    return new CartRequests.Item(productId, quantity, colorCode, variantId);
  }
}
