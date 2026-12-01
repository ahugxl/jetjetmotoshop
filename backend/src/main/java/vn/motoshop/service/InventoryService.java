package vn.motoshop.service;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.motoshop.exception.ApiException;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class InventoryService {
  private final JdbcTemplate jdbc;

  public InventoryService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public record Reserved(Long id, String name, String type, BigDecimal price, int quantity) {}

  public Reserved reserve(Long id, int quantity) {
    // WHERE được PostgreSQL kiểm tra lại sau khi chờ writer khác; giá/tên RETURNING cùng snapshot.
    List<InventoryService.Reserved> rows =
        jdbc.query(
            connection -> {
              PreparedStatement statement =
                  connection.prepareStatement(
                      "UPDATE product SET"
                          + " stock_quantity=stock_quantity-?,version=version+1,updated_at=CURRENT_TIMESTAMP"
                          + " WHERE id=? AND status='ACTIVE' AND stock_quantity>=? RETURNING"
                          + " id,name,product_type,price");
              statement.setInt(1, quantity);
              statement.setLong(2, id);
              statement.setInt(3, quantity);
              return statement;
            },
            (rs, n) ->
                new Reserved(
                    rs.getLong("id"),
                    rs.getString("name"),
                    rs.getString("product_type"),
                    rs.getBigDecimal("price"),
                    quantity));
    if (rows.isEmpty())
      throw ApiException.conflict("Sản phẩm #" + id + " không bán hoặc không đủ hàng");
    return rows.getFirst();
  }

  public void restore(Long id, int quantity) {
    int changed =
        jdbc.update(
            "UPDATE product SET"
                + " stock_quantity=stock_quantity+?,version=version+1,updated_at=CURRENT_TIMESTAMP"
                + " WHERE id=?",
            quantity,
            id);
    if (changed != 1) throw ApiException.conflict("Không thể hoàn kho");
  }
}
