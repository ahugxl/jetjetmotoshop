package vn.motoshop.dto;

import java.util.*;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockReceiptForm {
  @NotNull private UUID requestKey;
  @NotNull @Positive private Long variantId;
  @Min(1) @Max(9999) private int quantity;
  @NotNull @DecimalMin("0") private BigDecimal unitCost;
  @Size(max = 1000) private String note;
  @Size(max = 30000) private String serials;
}
