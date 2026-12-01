package vn.motoshop.security;

import com.github.benmanes.caffeine.cache.*;
import java.time.*;
import org.springframework.stereotype.Component;
import vn.motoshop.config.TrackingProperties;

@Component
public class TrackingRateLimiter {
  private static final class Bucket {
    Instant start = Instant.now();
    int count;
  }

  private final Cache<String, Bucket> buckets =
      Caffeine.newBuilder().maximumSize(10000).expireAfterAccess(Duration.ofMinutes(2)).build();
  private final TrackingProperties properties;

  public TrackingRateLimiter(TrackingProperties properties) {
    this.properties = properties;
  }

  public boolean allow(String ip) {
    TrackingRateLimiter.Bucket b = buckets.get(ip, k -> new Bucket());
    synchronized (b) {
      Instant now = Instant.now();
      if (!now.isBefore(b.start.plusSeconds(60))) {
        b.start = now;
        b.count = 0;
      }
      return ++b.count <= properties.getRequestsPerMinute();
    }
  }

  public void clear() {
    buckets.invalidateAll();
  }
}
