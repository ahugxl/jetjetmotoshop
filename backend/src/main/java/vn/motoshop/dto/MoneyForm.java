package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import jakarta.validation.groups.Default;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MoneyForm {
  public interface Cash {}

  @NotNull(groups = {Default.class, Cash.class})
  @DecimalMin(value = "0.01", groups = {Default.class, Cash.class})
  @Digits(integer = 13, fraction = 2, groups = {Default.class, Cash.class})
  private BigDecimal amount;

  @NotBlank @Size(max = 1000)
  private String reason;

  @NotBlank @Size(max = 100)
  private String requestKey;

  @NotNull(groups = Cash.class)
  @DecimalMin(value = "0", groups = Cash.class)
  @Digits(integer = 13, fraction = 2, groups = Cash.class)
  private BigDecimal expectedReceived;
}
