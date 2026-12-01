package vn.motoshop.config;

import vn.motoshop.entity.*;

import java.time.*;
import java.util.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;
import vn.motoshop.document.TrackingState;
import vn.motoshop.document.UserEvent;
import vn.motoshop.entity.EventType;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.service.ProfileBuilder;

@Component
@Profile("dev")
@Order(100)
@ConditionalOnProperty(name = "app.tracking.seed-demo-events", havingValue = "true")
public class TrackingDemoSeeder implements ApplicationRunner {
  private final MongoTemplate mongo;
  private final UserRepository users;
  private final ProductRepository products;
  private final ProfileBuilder profiles;

  public TrackingDemoSeeder(
      MongoTemplate mongo,
      UserRepository users,
      ProductRepository products,
      ProfileBuilder profiles) {
    this.mongo = mongo;
    this.users = users;
    this.products = products;
    this.profiles = profiles;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (mongo.getCollection("user_events").countDocuments() != 0) return;
    Long uid = users.findByUsernameIgnoreCase("customer1").map(User::getId).orElse(null);
    Instant now = Instant.now();
    int number = 0;
    for (int day = 0; day < 7; day++)
      for (int session = 0; session < 8; session++) {
        String sid =
            UUID.nameUUIDFromBytes(
                    ("demo-session-" + day + "-" + session)
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
        String anon =
            UUID.nameUUIDFromBytes(
                    ("demo-browser-" + session).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
        ArrayList<EventType> types =
            new ArrayList<EventType>(
                List.of(
                    EventType.PAGE_VIEW,
                    EventType.PRODUCT_VIEW,
                    EventType.SEARCH,
                    EventType.RECO_IMPRESSION));
        if (session < 5) types.add(EventType.RECO_CLICK);
        if (session < 4) types.add(EventType.ADD_TO_CART);
        if (session < 3) types.add(EventType.CHECKOUT_START);
        if (session < 2) types.add(EventType.PURCHASE);
        Product product = products.findById(session % 2 == 0 ? 1L : 21L).orElse(null);
        if (product == null) continue;
        for (int step = 0; step < types.size(); step++) {
          UserEvent e = new UserEvent();
          e.setId("demo-event-" + (number++));
          e.setEventType(types.get(step));
          e.setTs(
              now.minus(Duration.ofDays(day))
                  .minusSeconds(3600 + session * 300L)
                  .plusSeconds(step * 10L));
          e.setUserId(session < 4 ? uid : null);
          e.setAnonymousId(anon);
          e.setSessionId(sid);
          e.setProductId(product.getId());
          e.setCategoryId(product.getCategory().getId());
          e.setBrandId(product.getBrand().getId());
          e.setProductType(product.getProductType().name());
          e.setPrice(product.getPrice());
          e.setKeyword(
              types.get(step) == EventType.SEARCH
                  ? (session % 2 == 0 ? "xe tay ga honda" : "mũ bảo hiểm")
                  : null);
          e.setQuantity(1);
          e.setSource("reco:home");
          e.setPage("/demo");
          e.setDevice("desktop");
          mongo.insert(e);
        }
      }
    if (uid != null) {
      TrackingState state = new TrackingState();
      state.setId(uid.toString());
      state.setUserId(uid);
      state.setConsent(true);
      state.setDirty(true);
      state.setUpdatedAt(now);
      mongo.save(state);
      profiles.build(uid);
    }
  }
}
