package vn.motoshop.dto;

import vn.motoshop.entity.*;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderSummaryDto(
    Long id,
    Long userId,
    String orderType,
    String status,
    String paymentMethod,
    BigDecimal totalAmount,
    BigDecimal depositAmount,
    Instant createdAt,
    String customerName) {
  public static OrderSummaryDto from(Order o) {
    return new OrderSummaryDto(
        o.getId(),
        o.getUser().getId(),
        o.getOrderType(),
        o.getStatus(),
        "CASH",
        o.getTotalAmount(),
        o.getDepositAmount(),
        o.getCreatedAt(),
        o.getCustomerName());
  }
}
