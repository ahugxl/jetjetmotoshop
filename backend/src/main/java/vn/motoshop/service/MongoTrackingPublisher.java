package vn.motoshop.service;

import org.slf4j.*;
import org.springframework.stereotype.Component;

@Component
public class MongoTrackingPublisher implements TrackingPublisher {
  private static final Logger log = LoggerFactory.getLogger(MongoTrackingPublisher.class);
  private final TrackingService tracking;

  public MongoTrackingPublisher(TrackingService tracking) {
    this.tracking = tracking;
  }

  @Override
  public void publish(Event event) {
    try {
      tracking.recordServer(event);
    } catch (RuntimeException ex) {
      log.warn("Tracking DB tạm lỗi: {}", ex.getClass().getSimpleName());
    }
  }

}
