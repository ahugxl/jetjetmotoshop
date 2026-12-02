package vn.motoshop.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
@Transactional
public class NegotiatedQuoteService {
  private final EntityManager db;
  private final CurrentUser current;
  private final ObjectMapper json;

  @org.springframework.beans.factory.annotation.Value("${app.orders.delivery-fee:0}")
  private BigDecimal deliveryFee;

  public NegotiatedQuoteService(
      EntityManager db,
      CurrentUser current,
      @Qualifier("importObjectMapper") ObjectMapper json) {
    this.db = db;
    this.current = current;
    this.json = json;
  }

  public record Offer(
      Long customerId,
      Long variantId,
      int quantity,
      BigDecimal unitPrice,
      Instant expiresAt,
      String note) {}

  @PreAuthorize("hasRole('ADMIN')")
  public Long offer(Offer r) {
    User u = db.find(User.class, r.customerId());
    ProductVariant v = db.find(ProductVariant.class, r.variantId());
    if (u == null
        || !u.isEnabled()
        || !"ROLE_CUSTOMER".equals(u.getRole())
        || v == null
        || !v.isActive()
        || v.getProduct().getStatus() != ProductStatus.ACTIVE
        || r.quantity() < 1
        || r.quantity() > 99
        || r.unitPrice() == null
        || r.unitPrice().signum() <= 0
        || r.unitPrice().scale() > 2
        || r.unitPrice().precision() - r.unitPrice().scale() > 13
        || r.note() != null && r.note().length() > 1000
        || r.expiresAt() == null
        || !r.expiresAt().isAfter(Instant.now())
        || r.expiresAt().isAfter(Instant.now().plus(Duration.ofDays(30))))
      throw ApiException.conflict("Báo giá không hợp lệ");
    if (v.getProduct().getProductType() == ProductType.MOTORBIKE && r.quantity() != 1)
      throw ApiException.conflict("Báo giá một xe mỗi lần");
    AdminQuote q = new AdminQuote();
    q.setCustomer(u);
    q.setVariant(v);
    q.setQuantity(r.quantity());
    q.setUnitPrice(r.unitPrice());
    q.setExpiresAt(r.expiresAt());
    q.setIssuedBy(db.getReference(User.class, current.id()));
    q.setNote(r.note());
    db.persist(q);
    return q.getId();
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public UUID prepare(Long id) {
    AdminQuote q = db.find(AdminQuote.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (q == null || !q.getCustomer().getId().equals(current.id())) throw ApiException.notFound();
    if (!"OFFERED".equals(q.getStatus()) || !q.getExpiresAt().isAfter(Instant.now()))
      throw ApiException.conflict("Báo giá không còn hiệu lực");
    ProductVariant v = q.getVariant();
    Product p = v.getProduct();
    if (!v.isActive()
        || p.getStatus() != ProductStatus.ACTIVE
        || v.getStockQuantity() < q.getQuantity())
      throw ApiException.conflict("Chưa đủ hàng để nhận báo giá");
    ChatOrderDraft d = new ChatOrderDraft();
    d.setId(UUID.randomUUID());
    d.setUser(q.getCustomer());
    d.setCreatedAt(Instant.now());
    d.setExpiresAt(
        q.getExpiresAt().isBefore(Instant.now().plusSeconds(900))
            ? q.getExpiresAt()
            : Instant.now().plusSeconds(900));
    d.setAdminQuoteId(q.getId());
    ChatOrderService.QuotedLine line =
        new ChatOrderService.QuotedLine(
            p.getId(),
            v.getId(),
            p.getName(),
            v.getColorName(),
            v.getSize(),
            q.getQuantity(),
            q.getUnitPrice(),
            false,
            v.getName());
    java.math.BigDecimal total = q.getUnitPrice().multiply(BigDecimal.valueOf(q.getQuantity()));
    try {
      d.setLinesJson(
          json.writeValueAsString(
              List.of(new ChatOrderService.Input(p.getId(), v.getId(), q.getQuantity()))));
      d.setQuoteJson(
          json.writeValueAsString(
              new ChatOrderService.Quote(
                  List.of(line),
                  total,
                  deliveryFee,
                  p.getProductType() == ProductType.MOTORBIKE
                      || total.compareTo(new BigDecimal("20000000")) >= 0)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    db.persist(d);
    return d.getId();
  }

  @PreAuthorize("isAuthenticated()")
  public void cancel(Long id) {
    AdminQuote q = db.find(AdminQuote.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (q == null) throw ApiException.notFound();
    boolean admin =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication()
            .getAuthorities()
            .stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    if (!admin && !q.getCustomer().getId().equals(current.id())) throw ApiException.notFound();
    if (!"OFFERED".equals(q.getStatus())) throw ApiException.conflict("Báo giá không thể hủy");
    q.setStatus(admin ? "WITHDRAWN" : "DECLINED");
  }
}
