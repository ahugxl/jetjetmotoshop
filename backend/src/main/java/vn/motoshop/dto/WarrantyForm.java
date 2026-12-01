package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class WarrantyForm {
  @Positive private Long vehicleUnitId;

  @NotBlank
  @Size(max = 255)
  private String issue;
}
