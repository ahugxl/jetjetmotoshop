package vn.motoshop.security;

import com.github.benmanes.caffeine.cache.*;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.motoshop.exception.ApiException;

@Component
public class ChatLimits {
  private static class Bucket {
    Instant since = Instant.now();
    int count;
  }

  private final Cache<String, Bucket> buckets =
      Caffeine.newBuilder().maximumSize(10000).expireAfterAccess(Duration.ofMinutes(2)).build();
  private final int max;

  public ChatLimits(@Value("${app.chat.requests-per-minute:10}") int max) {
    this.max = max;
  }

  public void check(String key) {
    ChatLimits.Bucket b = buckets.get(key, k -> new Bucket());
    synchronized (b) {
      if (!Instant.now().isBefore(b.since.plusSeconds(60))) {
        b.since = Instant.now();
        b.count = 0;
      }
      if (++b.count > max)
        throw new ApiException(
            HttpStatus.TOO_MANY_REQUESTS,
            "Bạn đã đạt giới hạn chat, vui lòng thử lại sau một phút");
    }
  }
}
