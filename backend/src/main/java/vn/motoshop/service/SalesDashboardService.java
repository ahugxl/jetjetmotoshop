package vn.motoshop.service;

import java.util.*;

import java.sql.Timestamp;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.dto.SalesDashboard;

@Service
public class SalesDashboardService {
  private final JdbcTemplate jdbc;

  public SalesDashboardService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public SalesDashboard get(Instant from, Instant to) {
    validate(from, to);
    List<vn.motoshop.dto.SalesDashboard.Daily> daily =
        jdbc.query(
            """
            select to_char(ts AT TIME ZONE 'Asia/Ho_Chi_Minh','YYYY-MM-DD') as day,
              sum(amount) as amount
            from (
              select delivered_at as ts, total_amount as amount from orders where status='DONE'
              union all
              select r.refunded_at as ts, -r.amount from refund r join orders o on o.id=r.order_id where r.voided=false and o.status='DONE'
            ) cash where ts>=? and ts<?
            group by day order by day
            """,
            (rs, n) -> new SalesDashboard.Daily(rs.getString("day"), rs.getBigDecimal("amount")),
            Timestamp.from(from),
            Timestamp.from(to));
    List<vn.motoshop.dto.SalesDashboard.Status> statuses =
        jdbc.query(
            "select status,count(*) as count from orders where created_at>=? and created_at<? group"
                + " by status order by status",
            (rs, n) -> new SalesDashboard.Status(rs.getString("status"), rs.getLong("count")),
            Timestamp.from(from),
            Timestamp.from(to));
    return new SalesDashboard(from, to, daily, statuses);
  }

  public static void validate(Instant from, Instant to) {
    if (from == null
        || to == null
        || !from.isBefore(to)
        || Duration.between(from, to).compareTo(Duration.ofDays(180)) > 0)
      throw new IllegalArgumentException("Khoảng thời gian hợp lệ tối đa 180 ngày");
  }
}
