package vn.motoshop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import vn.motoshop.entity.EventType;
import vn.motoshop.entity.ProductType;

public final class TrackingRequest {
  private TrackingRequest() {}

  public record Consent(
      @NotNull UUID anonymousId, @NotNull UUID sessionId, @NotNull Boolean consent) {}

  public record Batch(@NotNull @Size(min = 1, max = 50) List<@NotNull @Valid Event> events) {}

  public record Event(
      UUID eventId,
      @NotNull EventType eventType,
      Instant ts,
      @NotNull UUID anonymousId,
      @NotNull UUID sessionId,
      @Positive Long productId,
      @Positive Long categoryId,
      @Positive Long brandId,
      ProductType productType,
      @Size(max = 200) String keyword,
      @DecimalMin("0") BigDecimal price,
      @Min(1) @Max(99) Integer quantity,
      @Min(0) @Max(86400000) Long dwellMs,
      @Pattern(regexp = "home|search|reco:home|reco:product|chat") String source,
      @Size(max = 1000) String page,
      @Size(max = 1000) String referrer,
      @Pattern(regexp = "mobile|desktop") String device,
      @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,39}") String colorCode) {}

  public record Result(int accepted, int ignored) {}
}
