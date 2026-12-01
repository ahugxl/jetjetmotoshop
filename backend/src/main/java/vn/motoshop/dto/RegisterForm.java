package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterForm {
  @NotBlank
  @Pattern(regexp = "[A-Za-z0-9_]{3,50}")
  private String username;

  @NotBlank
  @Email
  @Size(max = 254)
  private String email;

  @NotBlank
  @Size(min = 8, max = 72)
  private String password;

  @NotBlank
  @Size(max = 150)
  private String fullName;

  @Size(max = 20)
  private String phone;

  @Size(max = 500)
  private String address;

  public RegisterRequest toRequest() {
    return new RegisterRequest(username, email, password, fullName, phone, address);
  }
}
