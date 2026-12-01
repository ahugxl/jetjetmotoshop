package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CounterLineForm {
  @Positive private Long productId;
  @Positive private Long variantId;

  @Min(0)
  @Max(99)
  private int quantity;

  private List<Long> vehicleIds = new ArrayList<>();
}
