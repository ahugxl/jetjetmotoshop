package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import java.time.*;
import java.util.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.bson.Document;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;
import vn.motoshop.api.TrackingController;
import vn.motoshop.config.TrackingProperties;
import vn.motoshop.document.TrackingState;
import vn.motoshop.document.UserEvent;
import vn.motoshop.document.UserProfile;
import vn.motoshop.dto.CartRequests;
import vn.motoshop.dto.CheckoutForm;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.entity.EventType;
import vn.motoshop.entity.OrderStatus;
import vn.motoshop.entity.OrderType;
import vn.motoshop.entity.ProductVariant;
import vn.motoshop.entity.User;
import vn.motoshop.repository.ProductVariantRepository;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.security.JwtService;
import vn.motoshop.security.ShopPrincipal;
import vn.motoshop.security.TrackingRateLimiter;

@org.springframework.test.annotation.DirtiesContext(
    classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@vn.motoshop.config.CloudDatabaseTest
class TrackingIntegrationTest {
  static final String PASSWORD = UUID.randomUUID() + "-test";

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    vn.motoshop.config.ExternalTestDatabases.configure(r, TrackingIntegrationTest.class);
    r.add("spring.ai.model.embedding", () -> "none");
    r.add("app.vector.enabled", () -> false);
    r.add(
        "app.security.jwt-secret",
        () ->
            Base64.getEncoder()
                .encodeToString(
                    UUID.randomUUID()
                        .toString()
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    r.add("app.security.seed-demo-users", () -> true);
    r.add("app.security.demo-users-password", () -> PASSWORD);
    r.add("app.tracking.seed-demo-events", () -> true);
    r.add("app.tracking.scheduling-enabled", () -> false);
    r.add("app.tracking.requests-per-minute", () -> 10);
  }

  @Autowired MockMvc mvc;
  @Autowired MongoTemplate db;
  @Autowired UserRepository users;
  @Autowired PasswordEncoder encoder;
  @Autowired JwtService jwt;
  @Autowired TrackingService tracking;
  @Autowired TrackingRateLimiter limiter;
  @Autowired ProfileBuilder profiles;
  @Autowired TrackingProperties properties;
  @Autowired TrackingAnalyticsService analytics;
  @Autowired CartService carts;
  @Autowired CheckoutService checkout;
  @Autowired OrderService orders;
  @Autowired StoreBusinessService store;
  @Autowired OutboxWorker outbox;
  @Autowired ProductVariantRepository variants;
  @Autowired TrackingPublisher publisher;
  final JsonMapper json = JsonMapper.builder().build();

  @BeforeEach
  void resetLimiter() {
    limiter.clear();
  }

  record Browser(UUID anonymous, UUID session, Cookie cookie) {}

  private String bearer(User u) {
    return "Bearer " + jwt.issue(u.getId());
  }

  private User user() {
    return user("ROLE_CUSTOMER");
  }

  private User user(String role) {
    User u = new User();
    String name = "tracking_" + UUID.randomUUID().toString().replace("-", "");
    u.setUsername(name);
    u.setEmail(name + "@example.test");
    u.setPasswordHash(encoder.encode(PASSWORD));
    u.setFullName("Demo");
    u.setRole(role);
    u.setEnabled(true);
    u.setCreatedAt(Instant.now());
    return users.save(u);
  }

  private <T> T as(User u, Supplier<T> task) {
    SecurityContext old = SecurityContextHolder.getContext();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    ShopPrincipal p = new ShopPrincipal(u);
    context.setAuthentication(new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
    SecurityContextHolder.setContext(context);
    try {
      return task.get();
    } finally {
      SecurityContextHolder.setContext(old);
    }
  }

  private Browser consent(User user, boolean value) throws Exception {
    UUID anonymous = UUID.randomUUID(), session = UUID.randomUUID();
    MockHttpServletRequestBuilder request =
        post("/api/track/consent")
            .header("X-Requested-With", "MotoShop")
            .contentType("application/json")
            .content(
                json.writeValueAsString(
                    Map.of("anonymousId", anonymous, "sessionId", session, "consent", value)));
    if (user != null) request.header("Authorization", bearer(user));
    MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
    String cookie = result.getResponse().getHeader("Set-Cookie");
    assertThat(cookie).contains("HttpOnly", "SameSite=Strict");
    return new Browser(
        anonymous,
        session,
        new Cookie(TrackingController.COOKIE, cookie.split(";", 2)[0].split("=", 2)[1]));
  }

  private Map<String, Object> event(Browser browser, String type) {
    HashMap<String, Object> e = new HashMap<String, Object>();
    e.put("eventId", UUID.randomUUID());
    e.put("eventType", type);
    e.put("anonymousId", browser.anonymous());
    e.put("sessionId", browser.session());
    e.put("productId", 1);
    e.put("page", "/san-pham/1?email=private@example.test");
    return e;
  }

  private long count(Browser b) {
    return db.count(
        Query.query(Criteria.where("anonymousId").is(b.anonymous().toString())), UserEvent.class);
  }

  @Test
  void anonymousProfileRequiresConsentAndBrowserProof() throws Exception {
    TrackingIntegrationTest.Browser browser = consent(null, true);
    mvc.perform(
            post("/api/track/events")
                .cookie(browser.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of("events", List.of(event(browser, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk());
    assertThat(
            profiles
                .readAnonymous(browser.anonymous(), browser.cookie().getValue())
                .orElseThrow()
                .getBrandScores())
        .containsKey("1");
    assertThat(profiles.readAnonymous(browser.anonymous(), "x".repeat(43))).isEmpty();
    assertThat(profiles.readAnonymous(browser.anonymous(), null)).isEmpty();
    TrackingIntegrationTest.Browser denied = consent(null, false);
    assertThat(profiles.readAnonymous(denied.anonymous(), denied.cookie().getValue())).isEmpty();
  }

  @Test
  void guestPersistsThenLoginMergesAndBodyUserIdCannotSpoofIdentity() throws Exception {
    TrackingIntegrationTest.Browser browser = consent(null, true);
    Map<String, Object> event = event(browser, "PRODUCT_VIEW");
    event.put("userId", 99999);
    event.put("price", 1);
    event.put("brandId", 999);
    event.put("keyword", "private@example.test 0901234567");
    mvc.perform(
            post("/api/track/events")
                .cookie(browser.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("events", List.of(event), "userId", 99999))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(1));
    UserEvent stored =
        db.findOne(
            Query.query(Criteria.where("anonymousId").is(browser.anonymous().toString())),
            UserEvent.class);
    assertThat(stored.getUserId()).isNull();
    assertThat(stored.getAnonymousId()).isEqualTo(browser.anonymous().toString());
    assertThat(stored.getPrice()).isEqualByComparingTo("29000000");
    assertThat(stored.getBrandId()).isEqualTo(1L);
    assertThat(stored.getPage()).isEqualTo("/san-pham/1");
    assertThat(stored.getKeyword()).doesNotContain("private@example.test", "0901234567");
    User customer = users.findByUsernameIgnoreCase("customer1").orElseThrow();
    mvc.perform(
            post("/api/auth/login")
                .cookie(browser.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "username",
                            "customer1",
                            "password",
                            PASSWORD,
                            "anonymousId",
                            browser.anonymous()))))
        .andExpect(status().isOk());
    stored =
        db.findOne(
            Query.query(Criteria.where("anonymousId").is(browser.anonymous().toString())),
            UserEvent.class);
    assertThat(stored.getUserId()).isEqualTo(customer.getId());
    Map<String, Object> second = event(browser, "RECO_CLICK");
    second.put("userId", 99999);
    mvc.perform(
            post("/api/track/events")
                .header("Authorization", bearer(customer))
                .cookie(browser.cookie())
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("events", List.of(second)))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(1));
    assertThat(
            db.find(
                Query.query(Criteria.where("anonymousId").is(browser.anonymous().toString())),
                UserEvent.class))
        .allSatisfy(e -> assertThat(e.getUserId()).isEqualTo(customer.getId()));
  }

  @Test
  void noConsentOrDeclinedConsentDoesNotWriteEvents() throws Exception {
    TrackingIntegrationTest.Browser b =
        new Browser(
            UUID.randomUUID(), UUID.randomUUID(), new Cookie(TrackingController.COOKIE, "unknown"));
    mvc.perform(
            post("/api/track/events")
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("events", List.of(event(b, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ignored").value(1));
    assertThat(count(b)).isZero();
    TrackingIntegrationTest.Browser declined = consent(null, false);
    mvc.perform(
            post("/api/track/events")
                .cookie(declined.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of("events", List.of(event(declined, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(0));
    assertThat(count(declined)).isZero();
    User user = user();
    publisher.publish(new TrackingPublisher.Event("ADD_TO_CART", user.getId(), 1L, 1));
    assertThat(db.count(Query.query(Criteria.where("userId").is(user.getId())), UserEvent.class))
        .isZero();
  }

  @Test
  void forgedAnonymousIdCannotClaimAnotherBrowsersHistory() throws Exception {
    TrackingIntegrationTest.Browser a = consent(null, true);
    TrackingIntegrationTest.Browser b = consent(null, true);
    User user = user();
    mvc.perform(
            post("/api/track/events")
                .cookie(a.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("events", List.of(event(a, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/auth/login")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "username",
                            user.getUsername(),
                            "password",
                            PASSWORD,
                            "anonymousId",
                            a.anonymous()))))
        .andExpect(status().isOk());
    assertThat(
            db.findOne(
                    Query.query(Criteria.where("anonymousId").is(a.anonymous().toString())),
                    UserEvent.class)
                .getUserId())
        .isNull();
    mvc.perform(
            post("/api/track/consent")
                .header("X-Requested-With", "MotoShop")
                .header("Authorization", bearer(user))
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "anonymousId",
                            a.anonymous(),
                            "sessionId",
                            a.session(),
                            "consent",
                            true))))
        .andExpect(status().isForbidden());
  }

  @Test
  void validatesBatchWhitelistUuidBodySizeAndDeduplicatesRetries() throws Exception {
    TrackingIntegrationTest.Browser b = consent(null, true);
    Map<String, Object> e = event(b, "PRODUCT_VIEW");
    String body = json.writeValueAsString(Map.of("events", List.of(e)));
    mvc.perform(
            post("/api/track/events")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(1));
    mvc.perform(
            post("/api/track/events")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ignored").value(1));
    assertThat(count(b)).isEqualTo(1);
    mvc.perform(
            post("/api/track/events")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("events", Collections.nCopies(51, e)))))
        .andExpect(status().isBadRequest());
    for (String type : List.of("INVALID_TYPE", "PURCHASE")) {
      Map<String, Object> invalid = event(b, type);
      mvc.perform(
              post("/api/track/events")
                  .cookie(b.cookie())
                  .contentType("application/json")
                  .content(json.writeValueAsString(Map.of("events", List.of(invalid)))))
          .andExpect(status().isBadRequest());
    }
    Map<String, Object> invalid = event(b, "PRODUCT_VIEW");
    invalid.put("anonymousId", "not-a-uuid");
    mvc.perform(
            post("/api/track/events")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("events", List.of(invalid)))))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/track/events").contentType("application/json").content(" ".repeat(65537)))
        .andExpect(status().isPayloadTooLarge());
  }

  @Test
  void spamIsRateLimitedByServerIp() throws Exception {
    TrackingIntegrationTest.Browser b = consent(null, true);
    String body = json.writeValueAsString(Map.of("events", List.of(event(b, "PRODUCT_VIEW"))));
    for (int i = 0; i < 10; i++)
      mvc.perform(
              post("/api/track/events")
                  .with(
                      r -> {
                        r.setRemoteAddr("192.0.2.44");
                        return r;
                      })
                  .cookie(b.cookie())
                  .contentType("application/json")
                  .content(body))
          .andExpect(status().isOk());
    mvc.perform(
            post("/api/track/events")
                .with(
                    r -> {
                      r.setRemoteAddr("192.0.2.44");
                      return r;
                    })
                .cookie(b.cookie())
                .contentType("application/json")
                .content(body))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.fieldErrors").isArray());
  }

  @Test
  void completedOrderPersistsServerEventsAndBuildsPurchaseProfile() throws Exception {
    User user = user();
    User seller = user("ROLE_ADMIN");
    consent(user, true);
    ProductVariant variant =
        variants.findByProduct_IdAndActiveTrue(21L).stream()
            .filter(item -> item.getStockQuantity() > 0)
            .findFirst()
            .orElseThrow();
    as(
        user,
        () ->
            carts.add(
                new CartRequests.Item(
                    21L, 1, variant.getColorCode(), variant.getId())));
    OrderDto result =
        as(
            user,
            () ->
                checkout.place(
                    new CheckoutForm(
                        UUID.randomUUID(),
                        OrderType.RETAIL,
                        "CASH",
                        "Khách demo",
                        "0900000000",
                        "Demo",
                        null)));
    assertThat(result.status()).isEqualTo("NEW");
    outbox.process();
    as(
        seller,
        () -> {
          store.confirmCash(result.id(), result.totalAmount(), java.math.BigDecimal.ZERO);
          orders.transition(result.id(), OrderStatus.CONFIRMED);
          orders.transition(result.id(), OrderStatus.SHIPPING);
          orders.transition(result.id(), OrderStatus.DONE);
          return null;
        });
    outbox.process();
    profiles.build(user.getId());
    List<UserEvent> events =
        db.find(Query.query(Criteria.where("userId").is(user.getId())), UserEvent.class);
    assertThat(events.stream().map(UserEvent::getEventType).toList())
        .contains(
            EventType.ADD_TO_CART,
            EventType.CHECKOUT_START,
            EventType.ORDER_PLACED,
            EventType.CASH_COLLECTED,
            EventType.PURCHASE);
    UserProfile profile = db.findById(user.getId().toString(), UserProfile.class);
    assertThat(profile).isNotNull();
    assertThat(profile.getTypeScores().get("ACCESSORY")).isGreaterThan(9.9);
    assertThat(profile.getRecentProductIds()).contains(21L);
    assertThat(db.findById(user.getId().toString(), TrackingState.class).isDirty()).isFalse();
  }

  @Test
  void deleteMineRemovesHistoryAndProfileAndCannotBeResurrectedByBuilder() throws Exception {
    User user = user();
    TrackingIntegrationTest.Browser b = consent(user, true);
    mvc.perform(
            post("/api/track/events")
                .header("Authorization", bearer(user))
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("events", List.of(event(b, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk());
    profiles.build(user.getId());
    assertThat(db.findById(user.getId().toString(), UserProfile.class)).isNotNull();
    mvc.perform(delete("/api/me/tracking").header("Authorization", bearer(user)))
        .andExpect(status().isNoContent());
    profiles.build(user.getId());
    assertThat(db.count(Query.query(Criteria.where("userId").is(user.getId())), UserEvent.class))
        .isZero();
    assertThat(db.findById(user.getId().toString(), UserProfile.class)).isNull();
    assertThat(db.findById(user.getId().toString(), TrackingState.class).isConsent()).isFalse();
    mvc.perform(
            post("/api/track/events")
                .header("Authorization", bearer(user))
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("events", List.of(event(b, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(0));
    mvc.perform(delete("/api/me/tracking")).andExpect(status().isUnauthorized());
  }

  @Test
  void seededCustomerProfileMatchesDecayAndUserTimeQueryUsesIndex() throws Exception {
    Long uid = users.findByUsernameIgnoreCase("customer1").orElseThrow().getId();
    assertThat(db.findById(uid.toString(), UserProfile.class)).isNotNull();
    profiles.build(uid);
    UserProfile profile = db.findById(uid.toString(), UserProfile.class);
    List<UserEvent> events =
        db.find(
            Query.query(Criteria.where("userId").is(uid).and("brandId").is(1L)), UserEvent.class);
    double expected = 0;
    for (UserEvent e : events) {
      double days =
          Math.max(0, Duration.between(e.getTs(), profile.getComputedAt()).toMillis() / 86400000.0);
      expected +=
          properties.getWeights().getOrDefault(e.getEventType(), 0.0)
              * Math.exp(-Math.log(2) * days / 14);
    }
    assertThat(profile.getBrandScores().get("1")).isCloseTo(expected, within(1e-8));
    assertThat(profile.getTopKeywords()).contains("xe tay ga honda");
    assertThat(profile.getPriceRange()).isNotNull();
    Document explain =
        db.getCollection("user_events")
            .find(
                new Document("userId", uid)
                    .append(
                        "ts",
                        new Document("$gte", Date.from(Instant.now().minus(Duration.ofDays(180))))))
            .sort(new Document("ts", 1))
            .explain(com.mongodb.ExplainVerbosity.QUERY_PLANNER);
    String winning =
        explain.get("queryPlanner", Document.class).get("winningPlan", Document.class).toJson();
    assertThat(winning).contains("IXSCAN", "userId_1_ts_1");
    assertThat(db.getCollection("user_events").listIndexes().into(new ArrayList<>()))
        .filteredOn(index -> index.containsKey("expireAfterSeconds"))
        .anySatisfy(
            index -> {
              assertThat(index.get("key", Document.class)).containsKey("ts");
              assertThat(((Number) index.get("expireAfterSeconds")).longValue())
                  .isEqualTo(15552000L);
            });
  }

  @Test
  void adminAggregationsUseOrderedSessionsAndTimezone() throws Exception {
    Instant base = Instant.now().minus(Duration.ofDays(20));
    String session = UUID.randomUUID().toString();
    String other = UUID.randomUUID().toString();
    int i = 0;
    for (EventType type :
        List.of(
            EventType.PRODUCT_VIEW,
            EventType.ADD_TO_CART,
            EventType.CHECKOUT_START,
            EventType.PURCHASE,
            EventType.SEARCH,
            EventType.RECO_IMPRESSION,
            EventType.RECO_IMPRESSION,
            EventType.RECO_CLICK)) {
      fixture(type, base.plusSeconds(i++), session);
    }
    fixture(EventType.ADD_TO_CART, base.plusSeconds(20), other);
    fixture(EventType.PRODUCT_VIEW, base.plusSeconds(21), other);
    User admin = users.findByUsernameIgnoreCase("admin1").orElseThrow();
    Instant from = base.minusSeconds(60), to = base.plusSeconds(120);
    TrackingAnalyticsService.Funnel funnel = as(admin, () -> analytics.funnel(from, to));
    assertThat(funnel.view()).isEqualTo(2);
    assertThat(funnel.addToCart()).isEqualTo(1);
    assertThat(funnel.checkout()).isEqualTo(1);
    assertThat(funnel.purchase()).isEqualTo(1);
    TrackingAnalyticsService.Ctr ctr = as(admin, () -> analytics.ctr(from, to));
    assertThat(ctr.impressions()).isEqualTo(2);
    assertThat(ctr.clicks()).isEqualTo(1);
    assertThat(ctr.ctr()).isEqualTo(0.5);
    assertThat(as(admin, () -> analytics.topProducts(from, to, 10)).getFirst().views())
        .isEqualTo(2);
    assertThat(as(admin, () -> analytics.topKeywords(from, to, 10)).getFirst().keyword())
        .isEqualTo("demo keyword");
    assertThat(
            as(admin, () -> analytics.sessions(from, to)).stream()
                .mapToLong(TrackingAnalyticsService.Sessions::sessions)
                .sum())
        .isEqualTo(2);
    mvc.perform(get("/admin/analytics")).andExpect(status().is3xxRedirection());
    mvc.perform(
            get("/admin/analytics")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.user(
                        new vn.motoshop.security.ShopPrincipal(admin))))
        .andExpect(status().isOk());
    mvc.perform(
            get("/admin/analytics")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.user(
                        new vn.motoshop.security.ShopPrincipal(
                            users.findByUsernameIgnoreCase("customer1").orElseThrow()))))
        .andExpect(status().isForbidden());
  }

  private void fixture(EventType type, Instant ts, String session) {
    UserEvent e = new UserEvent();
    e.setId(UUID.randomUUID().toString());
    e.setUserId(999L);
    e.setAnonymousId("demo-fixture");
    e.setSessionId(session);
    e.setTs(ts);
    e.setEventType(type);
    e.setProductId(1L);
    e.setKeyword(type == EventType.SEARCH ? "demo keyword" : null);
    db.insert(e);
  }

  @Test
  void optingOutStopsServerAndClientEventsAndLoginCannotSilentlyReenableIt() throws Exception {
    User u = user();
    TrackingIntegrationTest.Browser b = consent(u, true);
    publisher.publish(new TrackingPublisher.Event("ADD_TO_CART", u.getId(), 1L, 1));
    long before = count(b);
    mvc.perform(
            post("/api/track/consent")
                .header("X-Requested-With", "MotoShop")
                .header("Authorization", bearer(u))
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "anonymousId",
                            b.anonymous(),
                            "sessionId",
                            b.session(),
                            "consent",
                            false))))
        .andExpect(status().isOk());
    publisher.publish(new TrackingPublisher.Event("REMOVE_FROM_CART", u.getId(), 1L, 1));
    assertThat(count(b)).isEqualTo(before);
    // Consent guest của một trình duyệt không được đảo opt-out của tài khoản.
    mvc.perform(
            post("/api/track/consent")
                .header("X-Requested-With", "MotoShop")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "anonymousId",
                            b.anonymous(),
                            "sessionId",
                            b.session(),
                            "consent",
                            true))))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/auth/login")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of(
                            "username",
                            u.getUsername(),
                            "password",
                            PASSWORD,
                            "anonymousId",
                            b.anonymous()))))
        .andExpect(status().isOk());
    assertThat(db.findById(u.getId().toString(), TrackingState.class).isConsent()).isFalse();
    mvc.perform(
            post("/api/track/events")
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("events", List.of(event(b, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(0));
    assertThat(count(b)).isEqualTo(before);
  }

  @Test
  void dirtyProfilesAreBuiltOnceAndScoresDecayWhenRead() throws Exception {
    User u = user();
    TrackingIntegrationTest.Browser b = consent(u, true);
    mvc.perform(
            post("/api/track/events")
                .header("Authorization", bearer(u))
                .cookie(b.cookie())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("events", List.of(event(b, "PRODUCT_VIEW"))))))
        .andExpect(status().isOk());
    assertThat(db.findById(u.getId().toString(), TrackingState.class).isDirty()).isTrue();
    profiles.buildDirty();
    UserProfile p = db.findById(u.getId().toString(), UserProfile.class);
    assertThat(p).isNotNull();
    profiles.buildDirty();
    assertThat(db.findById(u.getId().toString(), UserProfile.class).getComputedAt())
        .isEqualTo(p.getComputedAt());
    db.updateFirst(
        Query.query(Criteria.where("_id").is(u.getId().toString())),
        new Update().set("computedAt", Instant.now().minus(Duration.ofDays(14))),
        UserProfile.class);
    assertThat(profiles.readDecayed(u.getId()).orElseThrow().getBrandScores().get("1"))
        .isCloseTo(p.getBrandScores().get("1") / 2, within(1e-5));
  }

  @Test
  void deleteRacingWithBuilderDoesNotRecreateProfile() throws Exception {
    User u = user();
    consent(u, true);
    publisher.publish(new TrackingPublisher.Event("ADD_TO_CART", u.getId(), 1L, 1));
    profiles.build(u.getId());
    CyclicBarrier barrier = new CyclicBarrier(2);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Future<Boolean> first =
          pool.submit(
              () -> {
                barrier.await();
                profiles.build(u.getId());
                return true;
              });
      Future<Boolean> second =
          pool.submit(
              () -> {
                barrier.await();
                return as(
                    u,
                    () -> {
                      tracking.deleteMine();
                      return true;
                    });
              });
      first.get(20, TimeUnit.SECONDS);
      second.get(20, TimeUnit.SECONDS);
    }
    assertThat(db.findById(u.getId().toString(), UserProfile.class)).isNull();
    assertThat(db.count(Query.query(Criteria.where("userId").is(u.getId())), UserEvent.class))
        .isZero();
  }

  @Test
  void retiredConsultationRouteDoesNotProduceTrackingEvents() throws Exception {
    TrackingIntegrationTest.Browser b = consent(null, true);
    mvc.perform(
            post("/consultations")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .cookie(b.cookie())
                .param("productId", "1")
                .param("requestType", "TEST_RIDE")
                .param("customerName", "Khách demo")
                .param("phone", "0900000000"))
        .andExpect(status().isNotFound());
    UserEvent e =
        db.findOne(
            Query.query(
                Criteria.where("anonymousId")
                    .is(b.anonymous().toString())
                    .and("eventType")
                    .is(EventType.CONSULTATION_SUBMIT)),
            UserEvent.class);
    assertThat(e).isNull();
  }

  @Test
  void analyticsUseVietnamDayBoundariesAndZeroCtrIsSafe() {
    User admin = users.findByUsernameIgnoreCase("admin1").orElseThrow();
    Instant start =
        java.time.LocalDate.now(java.time.ZoneOffset.UTC)
            .minusDays(30)
            .atTime(16, 30)
            .toInstant(java.time.ZoneOffset.UTC);
    String sid = UUID.randomUUID().toString();
    fixture(EventType.PAGE_VIEW, start, sid);
    fixture(EventType.PAGE_VIEW, start.plusSeconds(3600), sid);
    List<TrackingAnalyticsService.Sessions> days =
        as(admin, () -> analytics.sessions(start.minusSeconds(1), start.plusSeconds(3601)));
    assertThat(days).hasSize(2);
    assertThat(days.getFirst().day())
        .isEqualTo(start.atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate().toString());
    assertThat(days.getLast().day())
        .isEqualTo(
            start
                .atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .toLocalDate()
                .plusDays(1)
                .toString());
    assertThat(as(admin, () -> analytics.ctr(start.minusSeconds(1), start.plusSeconds(3601))).ctr())
        .isZero();
  }

  @Test
  void logoutExpiresBrowserTrackingProof() throws Exception {
    User u = user();
    TrackingIntegrationTest.Browser b = consent(u, true);
    MvcResult result =
        mvc.perform(
                post("/api/auth/logout").header("X-Requested-With", "MotoShop").cookie(b.cookie()))
            .andExpect(status().isNoContent())
            .andReturn();
    assertThat(result.getResponse().getHeaders("Set-Cookie"))
        .anySatisfy(
            cookie -> {
              assertThat(cookie).contains("MOTOSHOP_TRACKING=", "Max-Age=0", "Path=/;");
            });
  }

  @Test
  void primaryMongoQueriesUseIndexesWithoutForcedHints() {
    Date now = new Date();
    for (int i = 0; i < 25; i++) {
      long key = 990000L + i;
      db.getCollection("product_details").insertOne(new Document("productId", key));
      db.getCollection("carts").insertOne(new Document("userId", key).append("updatedAt", now));
      db.getCollection("reviews")
          .insertOne(
              new Document("userId", key).append("productId", 990000L).append("createdAt", now));
      db.getCollection("chat_conversations")
          .insertOne(
              new Document("owner", "phase10-plan")
                  .append("updatedAt", now)
                  .append("expiresAt", Date.from(Instant.now().plusSeconds(3600))));
      db.getCollection("articles")
          .insertOne(
              new Document("slug", "phase10-plan-" + i)
                  .append("status", "ACTIVE")
                  .append("type", "ARTICLE")
                  .append("createdAt", now));
    }
    explain(
        "product_details",
        new Document("productId", new Document("$in", List.of(990000L, 990001L))),
        new Document(),
        "productId_1");
    explain("carts", new Document("userId", 990000L), new Document(), "userId_1");
    explain(
        "reviews",
        new Document("productId", 990000L),
        new Document("createdAt", -1),
        "productId_1_createdAt_-1");
    explain(
        "chat_conversations",
        new Document("owner", "phase10-plan"),
        new Document("updatedAt", -1),
        "owner_1_updatedAt_-1");
  }

  private void explain(String collection, Document filter, Document sort, String index) {
    Document result =
        db.getCollection(collection)
            .find(filter)
            .sort(sort)
            .limit(20)
            .explain(com.mongodb.ExplainVerbosity.EXECUTION_STATS);
    String plan =
        result.get("queryPlanner", Document.class).get("winningPlan", Document.class).toJson();
    assertThat(plan).contains("IXSCAN", index);
    Document stats = result.get("executionStats", Document.class);
    System.out.println(
        "PHASE10 EXPLAIN "
            + collection
            + " index="
            + index
            + " returned="
            + stats.get("nReturned")
            + " keys="
            + stats.get("totalKeysExamined")
            + " docs="
            + stats.get("totalDocsExamined"));
  }
}
