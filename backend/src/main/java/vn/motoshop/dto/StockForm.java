package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockForm {
  public interface Vehicle {}

  public interface Transfer {}

  @NotNull(groups = Vehicle.class)
  @Positive(groups = {jakarta.validation.groups.Default.class, Vehicle.class})
  private Long variantId;

  @NotNull(groups = Transfer.class)
  @Positive(groups = {jakarta.validation.groups.Default.class, Transfer.class})
  private Long targetId;

  @Min(value = 1, groups = Transfer.class)
  private int quantity;

  @NotBlank
  @Size(max = 1000)
  private String reason;

  @NotBlank(groups = Vehicle.class)
  @Size(
      max = 100,
      groups = {jakarta.validation.groups.Default.class, Vehicle.class})
  private String chassisNumber;

  @NotBlank(groups = Vehicle.class)
  @Size(
      max = 100,
      groups = {jakarta.validation.groups.Default.class, Vehicle.class})
  private String engineNumber;

  private boolean addStock;
  @Positive private Long itemId;
  private List<Long> unitIds = new ArrayList<>();
}
