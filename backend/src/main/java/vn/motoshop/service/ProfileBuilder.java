package vn.motoshop.service;

import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import vn.motoshop.config.TrackingProperties;
import vn.motoshop.document.TrackingIdentity;
import vn.motoshop.document.TrackingState;
import vn.motoshop.document.UserEvent;
import vn.motoshop.document.UserProfile;

@Service
public class ProfileBuilder {
  private final MongoTemplate mongo;
  private final ProfileCalculator calculator;
  private final TrackingLock lock;
  private final TrackingProperties properties;

  public ProfileBuilder(
      MongoTemplate mongo,
      ProfileCalculator calculator,
      TrackingLock lock,
      TrackingProperties properties) {
    this.mongo = mongo;
    this.calculator = calculator;
    this.lock = lock;
    this.properties = properties;
  }

  public void build(Long userId) {
    synchronized (lock) {
      TrackingState state = mongo.findById(userId.toString(), TrackingState.class);
      if (state == null || !state.isConsent()) return;
      Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
      Query query =
          Query.query(
                  Criteria.where("userId")
                      .is(userId)
                      .and("ts")
                      .gte(now.minus(Duration.ofDays(180))))
              .with(Sort.by("ts"))
              .cursorBatchSize(500);
      try (Stream<UserEvent> events = mongo.stream(query, UserEvent.class)) {
        mongo.save(calculator.calculate(userId, events, now));
      }
      mongo.updateFirst(
          Query.query(Criteria.where("_id").is(state.getId())),
          new Update().set("dirty", false),
          TrackingState.class);
    }
  }

  public void buildDirty() {
    List<TrackingState> states =
        mongo.find(
            Query.query(Criteria.where("consent").is(true).and("dirty").is(true)).limit(100),
            TrackingState.class);
    for (TrackingState state : states) {
      try {
        build(state.getUserId());
      } catch (RuntimeException ex) {
        org.slf4j.LoggerFactory.getLogger(ProfileBuilder.class)
            .warn("Profile còn dirty, chờ thử lại: {}", ex.getClass().getSimpleName());
      }
    }
  }

  public Optional<UserProfile> readAnonymous(UUID anonymousId, String proof) {
    if (anonymousId == null || proof == null || proof.length() != 43) return Optional.empty();
    synchronized (lock) {
      TrackingIdentity identity = mongo.findById(anonymousId.toString(), TrackingIdentity.class);
      if (identity == null || !identity.isConsent() || identity.getUserId() != null)
        return Optional.empty();
      try {
        String hash =
            HexFormat.of()
                .formatHex(
                    java.security.MessageDigest.getInstance("SHA-256")
                        .digest(proof.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        if (!java.security.MessageDigest.isEqual(
            hash.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
            identity.getProofHash().getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
          return Optional.empty();
      } catch (java.security.NoSuchAlgorithmException ex) {
        throw new IllegalStateException(ex);
      }
      // UUID không phải bằng chứng sở hữu; chỉ tính hồ sơ tạm khi cookie và consent đều hợp lệ.
      Query query =
          Query.query(
                  Criteria.where("anonymousId")
                      .is(anonymousId.toString())
                      .and("userId")
                      .is(null)
                      .and("ts")
                      .gte(Instant.now().minus(Duration.ofDays(180))))
              .with(Sort.by("ts").descending())
              .limit(1000);
      List<UserEvent> events = mongo.find(query, UserEvent.class);
      if (events.isEmpty()) return Optional.empty();
      return Optional.of(calculator.calculate(0L, events.stream(), Instant.now()));
    }
  }

  public Optional<UserProfile> readDecayed(Long userId) {
    synchronized (lock) {
      TrackingState state = mongo.findById(userId.toString(), TrackingState.class);
      if (state == null || !state.isConsent()) return Optional.empty();
      if (state.isDirty()) build(userId);
      UserProfile p = mongo.findById(userId.toString(), UserProfile.class);
      if (p == null || p.getComputedAt().isBefore(Instant.now().minus(Duration.ofDays(180))))
        return Optional.empty();
      double days =
          Math.max(0, Duration.between(p.getComputedAt(), Instant.now()).toMillis() / 86400000.0);
      double factor = Math.exp(-Math.log(2) * days / properties.getHalfLifeDays());
      p.getCategoryScores().replaceAll((k, v) -> v * factor);
      p.getBrandScores().replaceAll((k, v) -> v * factor);
      p.getTypeScores().replaceAll((k, v) -> v * factor);
      return Optional.of(p);
    }
  }
}
