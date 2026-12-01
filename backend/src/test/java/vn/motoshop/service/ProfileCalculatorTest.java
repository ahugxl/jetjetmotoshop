package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;

import java.time.*;
import java.util.*;
import java.util.ArrayList;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import vn.motoshop.config.TrackingProperties;
import vn.motoshop.document.UserEvent;
import vn.motoshop.document.UserProfile;
import vn.motoshop.entity.EventType;

class ProfileCalculatorTest {
  final Instant now = Instant.parse("2026-11-22T00:00:00Z");
  ProfileCalculator calculator;

  @BeforeEach
  void setup() {
    TrackingProperties p = new TrackingProperties();
    p.setWeights(
        Map.of(
            EventType.PRODUCT_VIEW,
            1.0,
            EventType.SEARCH,
            1.5,
            EventType.RECO_CLICK,
            2.0,
            EventType.ADD_TO_CART,
            4.0,
            EventType.PURCHASE,
            6.0,
            EventType.REMOVE_FROM_CART,
            -1.0));
    calculator = new ProfileCalculator(p);
  }

  @Test
  void newerEventHasHigherScoreAndFourteenDaysHalvesIt() {
    assertThat(calculator.contribution(EventType.PRODUCT_VIEW, now, now)).isEqualTo(1);
    assertThat(calculator.contribution(EventType.PRODUCT_VIEW, now.minus(Duration.ofDays(14)), now))
        .isCloseTo(0.5, within(1e-12));
    assertThat(calculator.contribution(EventType.PRODUCT_VIEW, now.minus(Duration.ofDays(28)), now))
        .isCloseTo(0.25, within(1e-12));
  }

  @Test
  void addToCartOutweighsView() {
    assertThat(calculator.contribution(EventType.ADD_TO_CART, now, now))
        .isGreaterThan(calculator.contribution(EventType.PRODUCT_VIEW, now, now));
  }

  @Test
  void removeSubtractsFromCategoryBrandAndType() {
    UserEvent e = event(1L, EventType.REMOVE_FROM_CART, now);
    UserProfile p = calculator.calculate(9L, Stream.of(e), now);
    assertThat(p.getCategoryScores()).containsEntry("2", -1.0);
    assertThat(p.getBrandScores()).containsEntry("1", -1.0);
    assertThat(p.getTypeScores()).containsEntry("MOTORBIKE", -1.0);
  }

  @Test
  void onlyTwentyDistinctRecentProductsAndExpiredEventsAreIgnored() {
    ArrayList<UserEvent> events = new ArrayList<UserEvent>();
    for (long id = 1; id <= 25; id++)
      events.add(event(id, EventType.PRODUCT_VIEW, now.minusSeconds(id)));
    events.add(event(100L, EventType.PURCHASE, now.minus(Duration.ofDays(181))));
    UserProfile p = calculator.calculate(9L, events.stream(), now);
    assertThat(p.getRecentProductIds()).hasSize(20).doesNotContain(100L, 25L);
  }

  private UserEvent event(Long id, EventType type, Instant time) {
    UserEvent e = new UserEvent();
    e.setEventType(type);
    e.setTs(time);
    e.setProductId(id);
    e.setCategoryId(2L);
    e.setBrandId(1L);
    e.setProductType("MOTORBIKE");
    return e;
  }
}
