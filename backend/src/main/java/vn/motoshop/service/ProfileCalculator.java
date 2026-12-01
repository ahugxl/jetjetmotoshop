package vn.motoshop.service;

import java.math.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import vn.motoshop.config.TrackingProperties;
import vn.motoshop.document.UserEvent;
import vn.motoshop.document.UserProfile;
import vn.motoshop.entity.EventType;

@Component
public class ProfileCalculator {
  private final TrackingProperties properties;

  public ProfileCalculator(TrackingProperties properties) {
    this.properties = properties;
  }

  public double contribution(EventType type, Instant ts, Instant now) {
    if (properties.getHalfLifeDays() <= 0)
      throw new IllegalArgumentException("half-life phải lớn hơn 0");
    double age = Math.max(0, Duration.between(ts, now).toMillis() / 86400000.0);
    return properties.getWeights().getOrDefault(type, 0.0)
        * Math.exp(-Math.log(2) * age / properties.getHalfLifeDays());
  }

  public UserProfile calculate(Long userId, Stream<UserEvent> events, Instant now) {
    UserProfile profile = new UserProfile();
    profile.setId(userId.toString());
    profile.setUserId(userId);
    profile.setComputedAt(now);
    Map<String, Double> keywords = new HashMap<>();
    Map<Long, Instant> recent = new HashMap<>();
    double[] prices = {0, 0};
    events
        .filter(e -> e.getTs() != null && e.getTs().isAfter(now.minus(Duration.ofDays(180))))
        .forEach(
            e -> {
              double value = contribution(e.getEventType(), e.getTs(), now);
              if (e.getCategoryId() != null)
                profile.getCategoryScores().merge(e.getCategoryId().toString(), value, Double::sum);
              if (e.getBrandId() != null)
                profile.getBrandScores().merge(e.getBrandId().toString(), value, Double::sum);
              if (e.getProductType() != null)
                profile.getTypeScores().merge(e.getProductType(), value, Double::sum);
              if (e.getEventType() == EventType.SEARCH
                  && e.getKeyword() != null
                  && !e.getKeyword().isBlank())
                keywords.merge(e.getKeyword().toLowerCase(Locale.ROOT), value, Double::sum);
              if (e.getProductId() != null && value > 0)
                recent.merge(e.getProductId(), e.getTs(), (a, b) -> a.isAfter(b) ? a : b);
              if ((e.getEventType() == EventType.PRODUCT_VIEW
                      || e.getEventType() == EventType.PURCHASE)
                  && e.getPrice() != null
                  && value > 0) {
                prices[0] += e.getPrice().doubleValue() * value;
                prices[1] += value;
              }
            });
    profile.getCategoryScores().values().removeIf(v -> v == 0);
    profile.getBrandScores().values().removeIf(v -> v == 0);
    profile.getTypeScores().values().removeIf(v -> v == 0);
    profile.setTopKeywords(
        keywords.entrySet().stream()
            .sorted(
                Map.Entry.<String, Double>comparingByValue()
                    .reversed()
                    .thenComparing(Map.Entry.comparingByKey()))
            .limit(20)
            .map(Map.Entry::getKey)
            .toList());
    profile.setRecentProductIds(
        recent.entrySet().stream()
            .sorted(
                Map.Entry.<Long, Instant>comparingByValue()
                    .reversed()
                    .thenComparing(Map.Entry.comparingByKey()))
            .limit(20)
            .map(Map.Entry::getKey)
            .toList());
    if (prices[1] > 0) {
      BigDecimal mean = BigDecimal.valueOf(prices[0] / prices[1]).setScale(2, RoundingMode.HALF_UP);
      profile.setPriceRange(
          new UserProfile.PriceRange(
              mean.multiply(new BigDecimal("0.8")).setScale(2, RoundingMode.HALF_UP),
              mean.multiply(new BigDecimal("1.2")).setScale(2, RoundingMode.HALF_UP),
              mean));
    }
    return profile;
  }
}
