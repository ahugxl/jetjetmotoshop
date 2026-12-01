package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AddressForm {
  @NotBlank
  @Size(max = 150)
  private String receiverName;

  @NotBlank
  @Pattern(regexp = "[+0-9 .()-]{8,20}")
  private String receiverPhone;

  @NotBlank
  @Size(max = 255)
  private String fullAddress;

  private boolean defaultAddress;
}
