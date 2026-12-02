package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class QuoteRequestForm {
  @NotNull @Positive private Long variantId;

  @NotBlank
  @Size(min = 5, max = 1000)
  private String message;
}
