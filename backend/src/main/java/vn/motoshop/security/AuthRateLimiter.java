package vn.motoshop.security;

import com.github.benmanes.caffeine.cache.*;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.motoshop.exception.ApiException;

@Component
public class AuthRateLimiter {
  private final Cache<String, Counter> counters =
      Caffeine.newBuilder().maximumSize(10000).expireAfterAccess(Duration.ofMinutes(15)).build();
  private final int requests;
  private final int failures;
  private static final Duration WINDOW = Duration.ofMinutes(5);

  private static final class Counter {
    Instant start = Instant.now();
    int count;
    Instant blockedUntil = Instant.MIN;
  }

  public AuthRateLimiter(
      @Value("${app.security.auth-requests-per-minute:60}") int requests,
      @Value("${app.security.login-max-failures:5}") int failures) {
    this.requests = requests;
    this.failures = failures;
  }

  public boolean allowRequest(String ip) {
    Counter c = counters.get("rate:" + ip, k -> new Counter());
    synchronized (c) {
      Instant now = Instant.now();
      if (!now.isBefore(c.start.plusSeconds(60))) {
        c.start = now;
        c.count = 0;
      }
      return ++c.count <= requests;
    }
  }

  public void checkLogin(String username, String ip) {
    if (blocked("user:" + username) || blocked("ip:" + ip))
      throw new ApiException(
          HttpStatus.TOO_MANY_REQUESTS, "Đăng nhập tạm khóa, vui lòng thử lại sau vài phút");
  }

  private boolean blocked(String key) {
    Counter c = counters.getIfPresent(key);
    if (c == null) return false;
    synchronized (c) {
      return Instant.now().isBefore(c.blockedUntil);
    }
  }

  public void failed(String username, String ip) {
    failure("user:" + username);
    failure("ip:" + ip);
  }

  private void failure(String key) {
    Counter c = counters.get(key, k -> new Counter());
    synchronized (c) {
      Instant now = Instant.now();
      if (!now.isBefore(c.start.plus(WINDOW))) {
        c.start = now;
        c.count = 0;
      }
      if (++c.count >= failures) c.blockedUntil = now.plus(WINDOW);
    }
  }

  public void succeeded(String username) {
    counters.invalidate("user:" + username);
  }

  // Chỉ dùng trong kiểm thử package, không có endpoint reset giới hạn.
  void clear() {
    counters.invalidateAll();
  }
}
