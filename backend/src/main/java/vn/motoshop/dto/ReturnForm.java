package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReturnForm {
  @Min(1)
  @Max(99)
  private int quantity;

  @NotBlank
  @Size(max = 255)
  private String reason;

  private List<Long> vehicleUnitIds = new ArrayList<>();
}
