package vn.motoshop.service;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.Promotion;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PromotionDisplayService {
  private final EntityManager db;

  public record Display(BigDecimal original, BigDecimal price, String gift, String name) {
    public boolean discounted() {
      return price.compareTo(original) < 0;
    }
  }

  public Map<Long, Display> products(List<ProductDto> products) {
    Map<Long, BigDecimal> prices = new LinkedHashMap<>();
    for (ProductDto product : products) prices.put(product.id(), product.price());
    return displays(prices);
  }

  public Display one(Long productId, BigDecimal price) {
    return displays(Map.of(productId, price)).get(productId);
  }

  private Map<Long, Display> displays(Map<Long, BigDecimal> prices) {
    Map<Long, Display> result = new HashMap<>();
    if (prices.isEmpty()) return result;
    List<Promotion> programs =
        db.createQuery(
                "select p from Promotion p left join fetch p.giftVariant g left join fetch"
                    + " g.product where p.product.id in :ids and p.active=true and p.startAt<=:now"
                    + " and p.endAt>:now order by p.id",
                Promotion.class)
            .setParameter("ids", prices.keySet())
            .setParameter("now", Instant.now())
            .getResultList();
    for (Map.Entry<Long, BigDecimal> entry : prices.entrySet()) {
      if (entry.getValue() == null || entry.getValue().signum() <= 0) continue;
      List<Promotion> matching = new ArrayList<>();
      for (Promotion promotion : programs)
        if (promotion.getProduct().getId().equals(entry.getKey())) matching.add(promotion);
      PromotionPricing.Offer offer = PromotionPricing.select(entry.getValue(), matching);
      String gift = "";
      if (offer.gift() != null) {
        Promotion program = offer.gift();
        gift =
            "Tặng "
                + program.getGiftQuantity()
                + " × "
                + program.getGiftVariant().getProduct().getName()
                + " · "
                + program.getGiftVariant().getName();
      }
      result.put(
          entry.getKey(),
          new Display(
              entry.getValue(),
              entry.getValue().subtract(offer.discount()),
              gift,
              offer.bestDiscount() == null ? "" : offer.bestDiscount().getName()));
    }
    return result;
  }
}
