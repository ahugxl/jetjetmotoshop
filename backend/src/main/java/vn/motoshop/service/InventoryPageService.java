package vn.motoshop.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class InventoryPageService {
  private final JdbcTemplate jdbc;

  public record Listing(List<Map<String, Object>> rows, long total, int page, int pages) {}

  public Listing search(String section, String keyword, boolean all, int page) {
    if (page < 0 || page > 100000) throw new IllegalArgumentException("Trang không hợp lệ");
    String source;
    switch (section) {
      case "variants":
        source =
            "select v.*,p.name as product_name,p.product_type from product_variant v join product p"
                + " on p.id=v.product_id"
                + (all ? "" : " where v.active and p.status='ACTIVE'");
        break;
      case "vehicles":
        source =
            "select u.*,v.sku,v.name as variant_name,p.name as product_name from vehicle_unit u"
                + " join product_variant v on v.id=u.variant_id join product p on p.id=v.product_id"
                + (all ? "" : " where u.status='AVAILABLE'");
        break;
      case "stock":
        source =
            "select m.*,v.sku,v.name as variant_name,p.name as product_name from stock_movement m"
                + " left join product_variant v on v.id=m.variant_id join product p on"
                + " p.id=m.product_id";
        break;
      default:
        throw new IllegalArgumentException("Mục kho không hợp lệ");
    }
    String filter =
        " from (" + source + ") listing where lower(row_to_json(listing)::text) like ? escape '!'";
    String term =
        "%"
            + (keyword == null
                ? ""
                : keyword
                    .strip()
                    .toLowerCase(Locale.ROOT)
                    .replace("!", "!!")
                    .replace("%", "!%")
                    .replace("_", "!_"))
            + "%";
    long total = jdbc.queryForObject("select count(*)" + filter, Long.class, term);
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "select *" + filter + " order by id desc limit 25 offset ?", term, page * 25);
    return new Listing(rows, total, page, (int) ((total + 24) / 25));
  }

  public Map<Long, Map<String, Object>> productNames(Collection<Long> ids) {
    Map<Long, Map<String, Object>> result = new HashMap<>();
    if (ids.isEmpty()) return result;
    for (Map<String, Object> row :
        jdbc.queryForList(
            "select id,name,slug from product where id in ("
                + String.join(",", Collections.nCopies(ids.size(), "?"))
                + ") and status='ACTIVE'",
            ids.toArray())) result.put(((Number) row.get("id")).longValue(), row);
    return result;
  }
}
