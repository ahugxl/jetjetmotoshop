package vn.motoshop.service;

import vn.motoshop.entity.*;

import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import vn.motoshop.document.TrackingIdentity;
import vn.motoshop.document.TrackingState;
import vn.motoshop.document.UserEvent;
import vn.motoshop.document.UserProfile;
import vn.motoshop.dto.TrackingRequest;
import vn.motoshop.entity.EventType;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.exception.ApiException;
import vn.motoshop.repository.BrandRepository;
import vn.motoshop.repository.CategoryRepository;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.security.CurrentUser;

@Service
public class TrackingService {
  private final MongoTemplate mongo;
  private final ProductRepository products;
  private final CategoryRepository categories;
  private final BrandRepository brands;
  private final CurrentUser current;
  private final TrackingLock lock;
  private final ProfileBuilder profiles;
  private final ProductColorService colors;

  public TrackingService(
      MongoTemplate mongo,
      ProductRepository products,
      CategoryRepository categories,
      BrandRepository brands,
      CurrentUser current,
      TrackingLock lock,
      ProfileBuilder profiles,
      ProductColorService colors) {
    this.mongo = mongo;
    this.products = products;
    this.categories = categories;
    this.brands = brands;
    this.current = current;
    this.lock = lock;
    this.profiles = profiles;
    this.colors = colors;
  }

  public record ConsentResult(String anonymousId, boolean consent, String proof) {}

  public ConsentResult consent(TrackingRequest.Consent request, String proof) {
    synchronized (lock) {
      String id = request.anonymousId().toString();
      Long uid = current.optionalId();
      TrackingIdentity identity = mongo.findById(id, TrackingIdentity.class);
      if (identity != null
          && (!validProof(identity, proof)
              || (uid != null
                  && identity.getUserId() != null
                  && !uid.equals(identity.getUserId()))))
        throw new ApiException(
            HttpStatus.FORBIDDEN,
            "Không thể xác minh anonymousId; hãy tạo danh tính trình duyệt mới");
      if (identity == null) {
        identity = new TrackingIdentity();
        identity.setId(id);
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        proof = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        identity.setProofHash(hash(proof));
      }
      identity.setConsent(request.consent());
      identity.setSessionId(request.sessionId().toString());
      identity.setUpdatedAt(Instant.now());
      if (uid != null) identity.setUserId(uid);
      mongo.save(identity);
      if (uid != null) setState(uid, request.consent(), id, request.sessionId().toString(), false);
      return new ConsentResult(id, request.consent(), proof);
    }
  }

  public boolean link(Long userId, UUID anonymousId, String proof) {
    if (anonymousId == null) return false;
    synchronized (lock) {
      TrackingIdentity identity = mongo.findById(anonymousId.toString(), TrackingIdentity.class);
      if (identity == null
          || !identity.isConsent()
          || !validProof(identity, proof)
          || (identity.getUserId() != null && !userId.equals(identity.getUserId()))) return false;
      TrackingState preference = mongo.findById(userId.toString(), TrackingState.class);
      if (preference != null && !preference.isConsent()) return false;
      identity.setUserId(userId);
      identity.setUpdatedAt(Instant.now());
      mongo.save(identity);
      mongo.updateMulti(
          Query.query(
              Criteria.where("anonymousId").is(anonymousId.toString()).and("userId").is(null)),
          new Update().set("userId", userId),
          UserEvent.class);
      setState(userId, true, identity.getId(), identity.getSessionId(), true);
      profiles.build(userId);
      return true;
    }
  }

  public TrackingRequest.Result accept(
      TrackingRequest.Batch batch, String proof, String userAgent) {
    synchronized (lock) {
      for (TrackingRequest.Event r : batch.events())
        if (r.eventType().serverOnly())
          throw new IllegalArgumentException("Loại sự kiện chỉ được ghi bởi server");
      String anonymous = batch.events().getFirst().anonymousId().toString();
      if (batch.events().stream().anyMatch(e -> !e.anonymousId().toString().equals(anonymous)))
        throw new IllegalArgumentException("Một lô chỉ thuộc một anonymousId");
      TrackingIdentity identity = mongo.findById(anonymous, TrackingIdentity.class);
      Long uid = current.optionalId();
      if (identity == null
          || !identity.isConsent()
          || !validProof(identity, proof)
          || (uid != null && identity.getUserId() != null && !uid.equals(identity.getUserId())))
        return new TrackingRequest.Result(0, batch.events().size());
      if (identity.getUserId() != null) {
        TrackingState ownerPreference =
            mongo.findById(identity.getUserId().toString(), TrackingState.class);
        if (ownerPreference != null && !ownerPreference.isConsent())
          return new TrackingRequest.Result(0, batch.events().size());
      }
      if (uid != null) {
        TrackingState state = mongo.findById(uid.toString(), TrackingState.class);
        if (state == null || !state.isConsent())
          return new TrackingRequest.Result(0, batch.events().size());
      }
      Map<Long, Product> byId = new HashMap<>();
      products
          .findAllById(
              batch.events().stream()
                  .map(TrackingRequest.Event::productId)
                  .filter(Objects::nonNull)
                  .distinct()
                  .toList())
          .forEach(p -> byId.put(p.getId(), p));
      Instant now = Instant.now();
      ArrayList<UserEvent> docs = new ArrayList<UserEvent>();
      for (TrackingRequest.Event r : batch.events()) {
        if ((r.eventType() == EventType.GUEST_ADD_TO_CART
                || r.eventType() == EventType.GUEST_REMOVE_FROM_CART)
            && uid != null) continue;
        Instant ts = r.ts() == null ? now : r.ts();
        if (ts.isBefore(now.minus(Duration.ofDays(180))) || ts.isAfter(now.plusSeconds(300)))
          throw new IllegalArgumentException("Thời gian sự kiện ngoài giới hạn");
        Product product = r.productId() == null ? null : byId.get(r.productId());
        if (r.productId() != null
            && (product == null || product.getStatus() != ProductStatus.ACTIVE))
          throw new IllegalArgumentException("Sản phẩm không hợp lệ");
        if (product == null) {
          if (r.categoryId() != null && !categories.existsById(r.categoryId()))
            throw new IllegalArgumentException("Danh mục không hợp lệ");
          if (r.brandId() != null && !brands.existsById(r.brandId()))
            throw new IllegalArgumentException("Hãng không hợp lệ");
        }
        UserEvent e = new UserEvent();
        e.setId(anonymous + ":" + (r.eventId() == null ? UUID.randomUUID() : r.eventId()));
        e.setAnonymousId(anonymous);
        e.setSessionId(r.sessionId().toString());
        e.setUserId(uid);
        e.setEventType(r.eventType());
        e.setTs(ts);
        if (product != null) enrich(e, product);
        else {
          e.setCategoryId(r.categoryId());
          e.setBrandId(r.brandId());
          e.setProductType(r.productType() == null ? null : r.productType().name());
        }
        if (r.colorCode() != null) {
          if (product == null) throw new IllegalArgumentException("Màu cần productId");
          e.setColorCode(colors.resolve(product.getId(), r.colorCode()).code());
        }
        e.setKeyword(clean(r.keyword(), 200));
        e.setQuantity(r.quantity());
        e.setDwellMs(r.dwellMs());
        e.setSource(r.source());
        e.setPage(path(r.page()));
        e.setReferrer(path(r.referrer()));
        e.setDevice(r.device());
        e.setUserAgent(clean(userAgent, 500));
        docs.add(e);
      }
      int accepted = 0;
      for (UserEvent e : docs) {
        try {
          mongo.insert(e);
          accepted++;
        } catch (DuplicateKeyException ex) {
          /* Retry cùng eventId không tăng số đếm. */
        }
      }
      if (accepted > 0) {
        identity.setSessionId(batch.events().getLast().sessionId().toString());
        identity.setUpdatedAt(now);
        if (uid != null) identity.setUserId(uid);
        mongo.save(identity);
      }
      if (uid != null && accepted > 0)
        setState(uid, true, anonymous, batch.events().getLast().sessionId().toString(), true);
      return new TrackingRequest.Result(accepted, batch.events().size() - accepted);
    }
  }

  public void recordServer(TrackingPublisher.Event event) {
    recordServer(event, null);
  }

  public void recordServer(TrackingPublisher.Event event, String eventId) {
    synchronized (lock) {
      TrackingState state = null;
      String anonymous = null, session = null;
      if (event.userId() != null) {
        state = mongo.findById(event.userId().toString(), TrackingState.class);
        if (state == null || !state.isConsent()) return;
        anonymous = state.getAnonymousId();
        session = state.getSessionId();
      } else {
        RequestAttributes attributes =
            org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (!(attributes
            instanceof org.springframework.web.context.request.ServletRequestAttributes web))
          return;
        String proof = null;
        if (web.getRequest().getCookies() != null)
          for (Cookie cookie : web.getRequest().getCookies())
            if (cookie.getName().equals(vn.motoshop.api.TrackingController.COOKIE))
              proof = cookie.getValue();
        if (proof == null || proof.length() != 43) return;
        TrackingIdentity identity =
            mongo.findOne(
                Query.query(Criteria.where("proofHash").is(hash(proof)).and("consent").is(true)),
                TrackingIdentity.class);
        if (identity == null) return;
        anonymous = identity.getId();
        session = identity.getSessionId();
      }
      UserEvent e = new UserEvent();
      e.setId(eventId == null ? UUID.randomUUID().toString() : eventId);
      e.setEventType(EventType.valueOf(event.eventType()));
      e.setTs(Instant.now());
      e.setUserId(event.userId());
      e.setAnonymousId(anonymous);
      e.setSessionId(session);
      e.setQuantity(event.quantity());
      e.setColorCode(event.colorCode());
      e.setPage("/server");
      e.setDevice("desktop");
      e.setUserAgent("server");
      if (org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()
          instanceof org.springframework.web.context.request.ServletRequestAttributes web) {
        e.setPage(path(web.getRequest().getRequestURI()));
        e.setReferrer(path(web.getRequest().getHeader("Referer")));
        String agent = clean(web.getRequest().getHeader("User-Agent"), 500);
        e.setUserAgent(agent);
        e.setDevice(
            agent != null && agent.toLowerCase(java.util.Locale.ROOT).contains("mobile")
                ? "mobile"
                : "desktop");
      }
      if (event.productId() != null) {
        Product product = products.findById(event.productId()).orElseThrow(ApiException::notFound);
        enrich(e, product);
      }
      try {
        mongo.insert(e);
      } catch (org.springframework.dao.DuplicateKeyException duplicate) {
        if (eventId == null) throw duplicate;
      }
      if (event.userId() != null) setState(event.userId(), true, anonymous, session, true);
      if (e.getEventType() == EventType.PURCHASE) profiles.build(event.userId());
    }
  }

  private void enrich(UserEvent event, Product product) {
    event.setProductId(product.getId());
    event.setCategoryId(product.getCategory().getId());
    event.setBrandId(product.getBrand().getId());
    event.setProductType(product.getProductType().name());
    event.setPrice(product.getPrice());
  }

  private void setState(
      Long uid, boolean consent, String anonymous, String session, boolean dirty) {
    TrackingState state = mongo.findById(uid.toString(), TrackingState.class);
    if (state == null) {
      state = new TrackingState();
      state.setId(uid.toString());
      state.setUserId(uid);
    }
    state.setConsent(consent);
    state.setAnonymousId(anonymous);
    state.setSessionId(session);
    state.setUpdatedAt(Instant.now());
    state.setDirty(state.isDirty() || dirty);
    mongo.save(state);
  }

  @PreAuthorize("isAuthenticated()")
  public void deleteMine() {
    Long uid = current.id();
    synchronized (lock) {
      List<TrackingIdentity> identities =
          mongo.find(Query.query(Criteria.where("userId").is(uid)), TrackingIdentity.class);
      List<String> ids = identities.stream().map(TrackingIdentity::getId).toList();
      Criteria criteria =
          new Criteria()
              .orOperator(
                  Criteria.where("userId").is(uid),
                  new Criteria()
                      .andOperator(
                          Criteria.where("anonymousId").in(ids),
                          Criteria.where("userId").is(null)));
      // Tombstone opt-out được ghi trước; mọi writer/builder trong instance dùng cùng khóa.
      setState(uid, false, null, null, false);
      mongo.updateFirst(
          Query.query(Criteria.where("_id").is(uid.toString())),
          new Update().set("dirty", false),
          TrackingState.class);
      mongo.remove(Query.query(criteria), UserEvent.class);
      mongo.remove(Query.query(Criteria.where("userId").is(uid)), UserProfile.class);
      mongo.remove(Query.query(Criteria.where("userId").is(uid)), TrackingIdentity.class);
    }
  }

  private boolean validProof(TrackingIdentity identity, String proof) {
    return proof != null
        && proof.length() == 43
        && identity.getProofHash() != null
        && MessageDigest.isEqual(
            identity.getProofHash().getBytes(StandardCharsets.US_ASCII),
            hash(proof).getBytes(StandardCharsets.US_ASCII));
  }

  private String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private String path(String value) {
    if (value == null) return null;
    String stripped = value.split("[?#]", 2)[0];
    try {
      URI uri = java.net.URI.create(stripped);
      stripped = uri.getPath();
    } catch (IllegalArgumentException ex) {
      stripped = "/";
    }
    return clean(stripped, 500);
  }

  private String clean(String value, int limit) {
    if (value == null) return null;
    String cleaned =
        value
            .replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[đã ẩn]")
            .replaceAll("(?<![0-9])(?:\\+?84|0)(?:[ .()-]*[0-9]){8,10}(?![0-9])", "[đã ẩn]");
    return cleaned.substring(0, Math.min(limit, cleaned.length())).strip();
  }
}
