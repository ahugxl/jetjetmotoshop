package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ProfileForm {
  @NotBlank
  @Size(max = 150)
  private String fullName;

  @Size(max = 20)
  @Pattern(regexp = "^$|[+0-9 .()-]{8,20}")
  private String phone;

  @Size(max = 500)
  private String address;
}
