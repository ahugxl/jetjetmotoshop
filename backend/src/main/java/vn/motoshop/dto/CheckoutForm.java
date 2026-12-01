package vn.motoshop.dto;

import java.util.*;

import jakarta.validation.constraints.*;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.motoshop.entity.OrderType;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class CheckoutForm {
  @NotNull private UUID requestId;
  @NotNull private OrderType orderType;
  @Pattern(regexp = "CASH") private String paymentMethod = "CASH";

  @NotBlank
  @Size(max = 150)
  private String customerName;

  @NotBlank
  @Pattern(regexp = "[+0-9 .()-]{8,20}")
  private String phone;

  @Size(max = 500)
  private String address;

  @Size(max = 1000)
  private String note;

  @Positive private Long addressId;

  @Pattern(regexp = "DELIVERY|PICKUP")
  private String fulfillmentMethod = "DELIVERY";

  private Instant pickupAt;

  public CheckoutForm(
      UUID requestId,
      OrderType orderType,
      String paymentMethod,
      String customerName,
      String phone,
      String address,
      String note) {
    this(
        requestId,
        orderType,
        paymentMethod,
        customerName,
        phone,
        address,
        note,
        null,
        "DELIVERY",
        null);
  }
}
