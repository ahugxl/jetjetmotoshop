package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReferenceForm {
  @NotBlank
  @Size(max = 100)
  private String name;

  @NotBlank
  @Size(max = 120)
  @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*")
  private String slug;
}
