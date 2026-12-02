package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VariantForm {
  @Positive private Long id;
  @NotNull @Positive private Long productId;

  @NotBlank
  @Size(max = 64)
  private String sku;

  @NotBlank
  @Size(max = 150)
  private String name;

  @Pattern(regexp = "(|[a-z0-9][a-z0-9_-]{0,39})")
  private String colorCode;

  @Size(max = 80)
  private String colorName;

  @Size(max = 50)
  private String size;

  @NotNull
  @DecimalMin("0")
  private BigDecimal price;

  @Min(0)
  private int stockQuantity;

  @Min(0)
  @Max(120)
  private int warrantyMonths;

  private boolean active;
}
