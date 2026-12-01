package vn.motoshop.config;

import java.util.*;
import lombok.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import vn.motoshop.entity.EventType;

@Component
@org.springframework.validation.annotation.Validated
@ConfigurationProperties("app.tracking")
@Getter
@Setter
public class TrackingProperties {
  private Map<EventType, Double> weights = new EnumMap<>(EventType.class);
  @jakarta.validation.constraints.Positive private double halfLifeDays = 14;

  @jakarta.validation.constraints.Min(1)
  @jakarta.validation.constraints.Max(600)
  private int requestsPerMinute = 60;
}
