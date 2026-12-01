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
public class QuoteForm {
  @NotNull @Positive private Long customerId;
  @NotNull @Positive private Long variantId;

  @Min(1)
  @Max(99)
  private int quantity;

  @NotNull
  @DecimalMin("0")
  private BigDecimal unitPrice;

  @NotNull
  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private LocalDateTime expiresAt;

  @Size(max = 1000)
  private String note;
}
