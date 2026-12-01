package vn.motoshop.config;

import lombok.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@org.springframework.validation.annotation.Validated
@ConfigurationProperties("app.vector")
@Getter
@Setter
public class VectorProperties {
  private boolean enabled;
  private boolean initializeOnStartup = true;
  private double semanticThreshold = 0.6,
      recommendationThreshold = 0.5,
      vectorWeight = 0.6,
      profileWeight = 0.3,
      popularityWeight = 0.1;

  @jakarta.validation.constraints.Min(1)
  @jakarta.validation.constraints.Max(100)
  private int topK = 30;
}
