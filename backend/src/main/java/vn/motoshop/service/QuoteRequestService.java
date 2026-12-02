package vn.motoshop.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.dto.QuoteRequestForm;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
@Transactional
@RequiredArgsConstructor
public class QuoteRequestService {
  private final JdbcTemplate jdbc;
  private final CurrentUser current;
  private final NegotiatedQuoteService quotes;

  @PreAuthorize("hasRole('CUSTOMER')")
  public void request(QuoteRequestForm form) {
    String message = form.getMessage() == null ? "" : form.getMessage().strip();
    if (form.getVariantId() == null || message.length() < 5 || message.length() > 1000)
      throw ApiException.conflict(
          "Nội dung yêu cầu cần từ 5 đến 1000 ký tự và phải chọn phiên bản.");
    jdbc.queryForObject("select id from users where id=? for update", Long.class, current.id());
    Integer valid =
        jdbc.queryForObject(
            "select count(*) from product_variant v join product p on p.id=v.product_id where"
                + " v.id=? and v.active and p.status='ACTIVE' and v.price=0",
            Integer.class,
            form.getVariantId());
    if (valid == null || valid != 1)
      throw ApiException.conflict("Phiên bản này không thuộc diện liên hệ báo giá.");
    if (jdbc.queryForObject(
            "select count(*) from quote_request where customer_id=? and variant_id=? and"
                + " status='REQUESTED'",
            Integer.class,
            current.id(),
            form.getVariantId())
        > 0)
      throw ApiException.conflict(
          "Bạn đã gửi yêu cầu cho phiên bản này. Vui lòng chờ cửa hàng phản hồi.");
    jdbc.update(
        "insert into quote_request(customer_id,variant_id,message) values(?,?,?)",
        current.id(),
        form.getVariantId(),
        message);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public Long respond(Long id, NegotiatedQuoteService.Offer offer) {
    List<Map<String, Object>> rows =
        jdbc.queryForList("select * from quote_request where id=? for update", id);
    if (rows.isEmpty()) throw ApiException.notFound();
    Map<String, Object> request = rows.getFirst();
    if (!"REQUESTED".equals(request.get("status")))
      throw ApiException.conflict("Yêu cầu này đã được xử lý.");
    Long quoteId =
        quotes.offer(
            new NegotiatedQuoteService.Offer(
                ((Number) request.get("customer_id")).longValue(),
                ((Number) request.get("variant_id")).longValue(),
                1,
                offer.unitPrice(),
                offer.expiresAt(),
                offer.note()));
    jdbc.update(
        "update quote_request set status='QUOTED',quote_id=?,responded_at=now() where id=?",
        quoteId,
        id);
    return quoteId;
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<Map<String, Object>> inbox() {
    return jdbc.queryForList(
        "select r.*,u.full_name as customer_name,u.phone,p.name as product_name,v.name as"
            + " variant_name,v.color_name from quote_request r join users u on u.id=r.customer_id"
            + " join product_variant v on v.id=r.variant_id join product p on p.id=v.product_id"
            + " order by (r.status='REQUESTED') desc,r.id desc limit 100");
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public List<Map<String, Object>> mine() {
    return jdbc.queryForList(
        "select r.*,p.name as product_name,v.name as variant_name from quote_request r join"
            + " product_variant v on v.id=r.variant_id join product p on p.id=v.product_id where"
            + " r.customer_id=? order by r.id desc limit 100",
        current.id());
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public List<Map<String, Object>> offers() {
    return jdbc.queryForList(
        "select q.*,p.name as product_name,v.name as variant_name,v.color_name,(q.status='OFFERED'"
            + " and q.expires_at>now() and v.active and p.status='ACTIVE' and"
            + " v.stock_quantity>=q.quantity) as can_accept,case when q.status='OFFERED' and"
            + " q.expires_at<=now() then 'EXPIRED' else q.status end as display_status from"
            + " admin_quote q join product_variant v on v.id=q.variant_id join product p on"
            + " p.id=v.product_id where q.customer_id=? order by q.id desc limit 100",
        current.id());
  }
}
