package vn.motoshop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CounterSaleForm {
  @NotNull private UUID requestId;
  @Positive private Long customerId;

  @NotBlank
  @Size(max = 150)
  private String customerName;

  @NotBlank
  @Size(max = 30)
  private String phone;

  @Valid
  @NotEmpty
  @Size(max = 50)
  private List<CounterLineForm> lines = new ArrayList<>();

  @NotNull
  @DecimalMin("0")
  private BigDecimal cashReceived;

  @Size(max = 1000)
  private String note;
}
