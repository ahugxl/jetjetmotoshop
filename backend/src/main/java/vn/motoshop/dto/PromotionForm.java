package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

@Getter
@Setter
public class PromotionForm {
  @Positive private Long id;
  @NotNull @Positive private Long productId;

  @NotBlank
  @Size(max = 150)
  private String name;

  @NotBlank
  @Pattern(regexp = "PERCENTAGE|FIXED_AMOUNT|GIFT")
  private String type;

  @NotNull
  @DecimalMin("0")
  private BigDecimal discount;

  @NotNull
  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private LocalDateTime startAt;

  @NotNull
  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private LocalDateTime endAt;

  @Positive private Long giftVariantId;

  @Min(1)
  private Integer giftQuantity;

  private boolean active;
}
