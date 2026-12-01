package vn.motoshop.service;

import org.slf4j.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(
    name = "app.tracking.scheduling-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class ProfileScheduler {
  private static final Logger log = LoggerFactory.getLogger(ProfileScheduler.class);
  private final ProfileBuilder builder;

  public ProfileScheduler(ProfileBuilder builder) {
    this.builder = builder;
  }

  @Scheduled(
      fixedDelayString = "${app.tracking.profile-interval:PT5M}",
      initialDelayString = "${app.tracking.profile-interval:PT5M}")
  public void refresh() {
    try {
      builder.buildDirty();
    } catch (RuntimeException ex) {
      log.warn("Tổng hợp tracking tạm lỗi: {}", ex.getClass().getSimpleName());
    }
  }
}
