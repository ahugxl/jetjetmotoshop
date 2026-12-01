package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PasswordForm {
  @Size(max = 72)
  private String oldPassword;

  @Size(min = 8, max = 72)
  private String newPassword;

}
