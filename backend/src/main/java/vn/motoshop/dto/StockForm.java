package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockForm {
  @Positive private Long variantId;
  @Positive private Long targetId;
  private int quantity;

  @NotBlank
  @Size(max = 1000)
  private String reason;

  @Size(max = 100)
  private String chassisNumber;

  @Size(max = 100)
  private String engineNumber;

  private boolean addStock;
  @Positive private Long itemId;
  private List<Long> unitIds = new ArrayList<>();
}
