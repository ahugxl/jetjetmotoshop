package vn.motoshop.service;

import jakarta.servlet.http.*;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import vn.motoshop.document.ChatConversation;
import vn.motoshop.document.ChatGuest;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
public class ChatOwnership {
  public static final String COOKIE = "MOTOSHOP_CHAT";
  private final MongoTemplate mongo;
  private final CurrentUser current;
  private final boolean secure;

  public ChatOwnership(
      MongoTemplate mongo,
      CurrentUser current,
      @Value("${app.security.cookie-secure:false}") boolean secure) {
    this.mongo = mongo;
    this.current = current;
    this.secure = secure;
  }

  public synchronized String owner(
      UUID anonymous, HttpServletRequest request, HttpServletResponse response, boolean create) {
    Long uid = current.optionalId();
    if (uid != null) return "user:" + uid;
    if (anonymous == null) throw new IllegalArgumentException("Guest cần anonymousId UUID");
    String proof = null;
    if (request.getCookies() != null)
      for (Cookie cookie : request.getCookies())
        if (cookie.getName().equals(COOKIE)) proof = cookie.getValue();
    ChatGuest guest = mongo.findById(anonymous.toString(), ChatGuest.class);
    if (guest == null && create) {
      guest = new ChatGuest();
      guest.setId(anonymous.toString());
      byte[] bytes = new byte[32];
      new SecureRandom().nextBytes(bytes);
      proof = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
      guest.setProofHash(hash(proof));
      guest.setExpiresAt(Instant.now().plus(Duration.ofDays(30)));
      mongo.insert(guest);
      response.addHeader(
          HttpHeaders.SET_COOKIE,
          ResponseCookie.from(COOKIE, proof)
              .httpOnly(true)
              .secure(secure)
              .sameSite("Strict")
              .path("/api/chat")
              .maxAge(Duration.ofDays(30))
              .build()
              .toString());
    } else if (guest == null
        || !guest.getExpiresAt().isAfter(Instant.now())
        || proof == null
        || proof.length() != 43
        || !MessageDigest.isEqual(
            guest.getProofHash().getBytes(StandardCharsets.US_ASCII),
            hash(proof).getBytes(StandardCharsets.US_ASCII)))
      throw new ApiException(HttpStatus.FORBIDDEN, "Không có quyền truy cập hội thoại guest");
    return "guest:" + anonymous;
  }

  public String acquire(String owner, UUID id) {
    String key = id == null ? UUID.randomUUID().toString() : id.toString();
    if (id == null) {
      ChatConversation c = new ChatConversation();
      c.setId(key);
      c.setOwner(owner);
      c.setUpdatedAt(Instant.now());
      c.setExpiresAt(Instant.now().plus(Duration.ofDays(30)));
      mongo.insert(c);
    }
    String lease = UUID.randomUUID().toString();
    Criteria condition =
        new Criteria()
            .andOperator(
                Criteria.where("_id").is(key),
                Criteria.where("owner").is(owner),
                Criteria.where("expiresAt").gt(Instant.now()),
                new Criteria()
                    .orOperator(
                        Criteria.where("busyUntil").is(null),
                        Criteria.where("busyUntil").lt(Instant.now())));
    ChatConversation c =
        mongo.findAndModify(
            Query.query(condition),
            new Update().set("lease", lease).set("busyUntil", Instant.now().plusSeconds(150)),
            org.springframework.data.mongodb.core.FindAndModifyOptions.options().returnNew(true),
            ChatConversation.class);
    if (c == null) {
      ChatConversation exists =
          mongo.findOne(
              Query.query(
                  Criteria.where("_id")
                      .is(key)
                      .and("owner")
                      .is(owner)
                      .and("expiresAt")
                      .gt(Instant.now())),
              ChatConversation.class);
      if (exists == null) throw ApiException.notFound();
      throw ApiException.conflict("Hội thoại đang trả lời, vui lòng đợi");
    }
    return key;
  }

  public void release(String id) {
    mongo.updateFirst(
        Query.query(Criteria.where("_id").is(id)),
        new Update().unset("busyUntil").unset("lease"),
        ChatConversation.class);
  }

  public List<ChatConversation> history(String owner, UUID id, int page, int size) {
    Criteria criteria = Criteria.where("owner").is(owner).and("expiresAt").gt(Instant.now());
    if (id != null) criteria = criteria.and("_id").is(id.toString());
    List<ChatConversation> rows =
        mongo.find(
            Query.query(criteria)
                .with(org.springframework.data.domain.Sort.by("updatedAt").descending())
                .skip((long) page * size)
                .limit(size),
            ChatConversation.class);
    if (id != null && rows.isEmpty()) throw ApiException.notFound();
    return rows;
  }

  public void delete(String owner, UUID id) {
    ChatConversation c =
        mongo.findOne(
            Query.query(Criteria.where("_id").is(id.toString()).and("owner").is(owner)),
            ChatConversation.class);
    if (c == null) throw ApiException.notFound();
    ChatConversation removed =
        mongo.findAndRemove(
            Query.query(
                new Criteria()
                    .andOperator(
                        Criteria.where("_id").is(id.toString()),
                        Criteria.where("owner").is(owner),
                        new Criteria()
                            .orOperator(
                                Criteria.where("busyUntil").is(null),
                                Criteria.where("busyUntil").lt(Instant.now())))),
            ChatConversation.class);
    if (removed == null) throw ApiException.conflict("Hội thoại đang trả lời");
  }

  private String hash(String raw) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
