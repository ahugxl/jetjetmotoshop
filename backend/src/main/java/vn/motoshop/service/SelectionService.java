package vn.motoshop.service;

import java.util.*;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.dto.ProductColor;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;

@Service
@Transactional(readOnly = true)
public class SelectionService {
  private final EntityManager db;
  private final ProductColorService colors;

  public SelectionService(EntityManager db, ProductColorService colors) {
    this.db = db;
    this.colors = colors;
  }

  public record Selection(
      Long variantId,
      String colorCode,
      String colorName,
      String size,
      BigDecimal price,
      int stock,
      int warrantyMonths) {}

  public Selection resolve(Product product, Long variantId, String colorCode) {
    List<ProductVariant> variants =
        db.createQuery(
                "select v from ProductVariant v where v.product = :product and v.active = true"
                    + " order by v.id",
                ProductVariant.class)
            .setParameter("product", product)
            .getResultList();
    if (variants.isEmpty() && variantId == null) {
      long configured =
          db.createQuery("select count(v) from ProductVariant v where v.product=:p", Long.class)
              .setParameter("p", product)
              .getSingleResult();
      if (configured > 0) throw ApiException.conflict("Sản phẩm chưa có biến thể đang bán");
      ProductColor color = colors.resolve(product.getId(), colorCode);
      return new Selection(
          null,
          color == null ? null : color.code(),
          color == null ? null : color.name(),
          null,
          product.getPrice(),
          product.getStockQuantity(),
          0);
    }
    List<ProductVariant> matches = new ArrayList<ProductVariant>();
    for (ProductVariant variant : variants) {
      if (variantId != null) {
        if (variantId.equals(variant.getId())) matches.add(variant);
      } else if (colorCode == null || colorCode.equals(variant.getColorCode())) {
        matches.add(variant);
      }
    }
    if (matches.size() != 1)
      throw ApiException.conflict("Vui lòng chọn đúng phiên bản, màu và kích cỡ");
    ProductVariant v = matches.getFirst();
    if (v.getColorCode() == null && !colors.colors(product.getId()).isEmpty())
      throw ApiException.conflict("Cần phân bổ tồn kho theo màu trước khi bán");
    if (colorCode != null && !colorCode.equals(v.getColorCode()))
      throw ApiException.conflict("Màu không thuộc biến thể đã chọn");
    return new Selection(
        v.getId(),
        v.getColorCode(),
        v.getColorName(),
        v.getSize(),
        v.getPrice(),
        v.getStockQuantity(),
        v.getWarrantyMonths());
  }
}
