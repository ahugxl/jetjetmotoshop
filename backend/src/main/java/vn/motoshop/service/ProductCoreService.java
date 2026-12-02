package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;
import vn.motoshop.exception.ApiException;
import vn.motoshop.repository.BrandRepository;
import vn.motoshop.repository.CategoryRepository;
import vn.motoshop.repository.ProductRepository;

@Service
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
public class ProductCoreService {
  private final ProductRepository products;
  private final BrandRepository brands;
  private final CategoryRepository categories;
  private final org.springframework.context.ApplicationEventPublisher events;
  private final jakarta.persistence.EntityManager db;
  private final StoreBusinessService business;

  public ProductCoreService(
      ProductRepository products,
      BrandRepository brands,
      CategoryRepository categories,
      org.springframework.context.ApplicationEventPublisher events,
      jakarta.persistence.EntityManager db,
      StoreBusinessService business) {
    this.db = db;
    this.business = business;
    this.products = products;
    this.brands = brands;
    this.categories = categories;
    this.events = events;
  }

  public record StagedProduct(Long id, Long version) {}

  @Transactional
  public StagedProduct stage(Long id, ProductRequest r) {
    Product p =
        id == null ? new Product() : products.lockById(id).orElseThrow(ApiException::notFound);
    if (id != null) {
      if (r.version() == null || !r.version().equals(p.getVersion()))
        throw ApiException.conflict("Phiên bản đã thay đổi, vui lòng tải lại");
      if (p.getStatus() == ProductStatus.ARCHIVED)
        throw ApiException.conflict("Sản phẩm đã lưu trữ không thể sửa");
    }
    java.math.BigDecimal displayPrice = r.price();
    if (id != null) {
      long variants =
          db.createQuery("select count(v) from ProductVariant v where v.product=:p", Long.class)
              .setParameter("p", p)
              .getSingleResult();
      if (variants > 0 && r.stockQuantity() != p.getStockQuantity())
        throw ApiException.conflict("Cập nhật tồn qua biến thể và nghiệp vụ kho");
      if (variants > 0 && r.type() != p.getProductType())
        throw ApiException.conflict("Không đổi loại sản phẩm đã có biến thể");
      if (variants == 0 && p.getPrice().compareTo(r.price()) != 0)
        business.priceHistory(p, null, p.getPrice(), r.price());
      if (variants > 0) {
        BigDecimal minimum =
            db.createQuery(
                    "select min(v.price) from ProductVariant v where v.product=:p and"
                        + " v.active=true and v.price>0",
                    java.math.BigDecimal.class)
                .setParameter("p", p)
                .getSingleResult();
        displayPrice = minimum == null ? java.math.BigDecimal.ZERO : minimum;
      }
      if (variants == 0 && r.stockQuantity() != p.getStockQuantity())
        business.movement(
            p, null, r.stockQuantity() - p.getStockQuantity(), "CATALOG_ADJUST", null);
    }
    List<Long> compatible = r.compatibleModels() == null ? List.<Long>of() : r.compatibleModels();
    if (!compatible.isEmpty()) {
      List<Product> matches = products.findAllById(compatible);
      if (matches.size() != new HashSet<>(compatible).size()
          || matches.stream()
              .anyMatch(
                  x ->
                      x.getProductType() != ProductType.MOTORBIKE
                          || x.getStatus() != ProductStatus.ACTIVE))
        throw new IllegalArgumentException("Xe tương thích không hợp lệ");
    }
    // Kể cả chỉ đổi specs, mỗi lần stage cũng cần version mới để chặn writer cũ.
    p.setUpdatedAt(java.time.Instant.now());
    p.setSku(r.sku());
    p.setName(r.name());
    p.setSlug(r.slug());
    p.setProductType(r.type());
    p.setBrand(brands.findById(r.brandId()).orElseThrow(ApiException::notFound));
    p.setCategory(categories.findById(r.categoryId()).orElseThrow(ApiException::notFound));
    p.setPrice(displayPrice);
    p.setStockQuantity(r.stockQuantity());
    p.setThumbnailUrl(r.thumbnailUrl());
    p.setStatus(ProductStatus.DRAFT);
    products.saveAndFlush(p);
    if (id == null) {
      List<vn.motoshop.dto.ProductColor> colors = r.colors() == null ? List.of() : r.colors();
      boolean explicitStock = !colors.isEmpty();
      for (vn.motoshop.dto.ProductColor color : colors)
        if (color.stockQuantity() == null) explicitStock = false;
      if (explicitStock) {
        p.setStockQuantity(ProductColorService.totalStock(colors, r.stockQuantity()));
        for (vn.motoshop.dto.ProductColor color : colors) {
          ProductVariant variant = new ProductVariant();
          variant.setProduct(p);
          variant.setSku(p.getSku() + "-" + color.code());
          variant.setName(color.name());
          variant.setColorCode(color.code());
          variant.setColorName(color.name());
          variant.setPrice(p.getPrice());
          variant.setStockQuantity(color.stockQuantity());
          variant.setActive(true);
          db.persist(variant);
        }
      } else if (colors.isEmpty()) {
        ProductVariant variant = new ProductVariant();
        variant.setProduct(p);
        variant.setSku(p.getSku() + "-DEFAULT");
        variant.setName("Tiêu chuẩn");
        variant.setPrice(p.getPrice());
        variant.setStockQuantity(p.getStockQuantity());
        variant.setActive(true);
        db.persist(variant);
      } else {
        if (r.stockQuantity() != 0)
          throw new IllegalArgumentException(
              "Sản phẩm có màu phải khai báo số lượng theo từng màu hoặc nhập biến thể kho riêng");
        p.setStockQuantity(0);
      }
      products.saveAndFlush(p);
    }
    return new StagedProduct(p.getId(), p.getVersion());
  }

  @Transactional
  public void activate(StagedProduct staged) {
    // Chỉ khóa để kiểm tra version và đổi trạng thái; không gọi Mongo trong transaction.
    Product p = products.lockById(staged.id()).orElseThrow(ApiException::notFound);
    if (p.getStatus() != ProductStatus.DRAFT || !p.getVersion().equals(staged.version()))
      throw ApiException.conflict("Sản phẩm đã đổi trong lúc đồng bộ");
    p.setStatus(ProductStatus.ACTIVE);
    products.saveAndFlush(p);
    events.publishEvent(new ProductChangedEvent(p.getId()));
  }

  @Transactional
  public void archive(Long id) {
    Product p = products.lockById(id).orElseThrow(ApiException::notFound);
    p.setStatus(ProductStatus.ARCHIVED);
    events.publishEvent(new ProductChangedEvent(p.getId()));
  }
  @Transactional
  public void restore(Long id) {
    Product product=products.lockById(id).orElseThrow(ApiException::notFound);
    if(product.getStatus()==ProductStatus.ACTIVE)return;
    if(product.getStatus()!=ProductStatus.ARCHIVED)
      throw ApiException.conflict("Chỉ mở bán lại sản phẩm đã lưu trữ");
    product.setStatus(ProductStatus.ACTIVE);
    events.publishEvent(new ProductChangedEvent(product.getId()));
  }

}
