package vn.motoshop.service;

import vn.motoshop.entity.*;

import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.*;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;
import vn.motoshop.exception.ApiException;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductRepository;

@Service
public class ProductFacade {
  private final ProductRepository products;
  private final ProductDetailsRepository details;
  private final ProductCoreService core;
  private final ProductDetailsService detailWriter;

  public ProductFacade(
      ProductRepository products,
      ProductDetailsRepository details,
      ProductCoreService core,
      ProductDetailsService detailWriter) {
    this.products = products;
    this.details = details;
    this.core = core;
    this.detailWriter = detailWriter;
  }

  @org.springframework.security.access.prepost.PreAuthorize("!#admin or hasRole('ADMIN')")
  public ProductDto get(String idOrSlug, boolean admin) {
    Product p =
        idOrSlug.matches("[0-9]+")
            ? products.findById(Long.valueOf(idOrSlug)).orElseThrow(ApiException::notFound)
            : products.findBySlug(idOrSlug).orElseThrow(ApiException::notFound);
    if (!admin && p.getStatus() != ProductStatus.ACTIVE) throw ApiException.notFound();
    return ProductDto.from(p, details.findByProductId(p.getId()).orElse(null));
  }

  @org.springframework.security.access.prepost.PreAuthorize("!#admin or hasRole('ADMIN')")
  public PageResponse<ProductDto> list(
      ProductType type,
      Long brand,
      Long category,
      BigDecimal min,
      BigDecimal max,
      String keyword,
      int page,
      int size,
      String sort,
      boolean admin) {
    return list(type, brand, category, min, max, keyword, page, size, sort, admin, null);
  }

  @org.springframework.security.access.prepost.PreAuthorize("!#admin or hasRole('ADMIN')")
  public PageResponse<ProductDto> list(
      ProductType type,
      Long brand,
      Long category,
      BigDecimal min,
      BigDecimal max,
      String keyword,
      int page,
      int size,
      String sort,
      boolean admin,
      Long compatibleModelId) {
    List<Long> compatibleIds =
        compatibleModelId == null
            ? null
            : details.findByCompatibleModels(compatibleModelId).stream()
                .map(d -> d.getProductId())
                .toList();
    if (min != null && max != null && min.compareTo(max) > 0)
      throw new IllegalArgumentException("Khoảng giá không hợp lệ");
    Map<String, Sort> sorts =
        Map.of(
            "newest",
            Sort.by("createdAt").descending().and(Sort.by("id").descending()),
            "priceAsc",
            Sort.by("price", "id"),
            "priceDesc",
            Sort.by("price").descending().and(Sort.by("id")),
            "name",
            Sort.by("name", "id"));
    if (!sorts.containsKey(sort)) throw new IllegalArgumentException("Sắp xếp không hợp lệ");
    Specification<Product> spec =
        (root, query, cb) -> {
          ArrayList<Predicate> ps = new ArrayList<jakarta.persistence.criteria.Predicate>();
          if (!admin) ps.add(cb.equal(root.get("status"), ProductStatus.ACTIVE));
          if (compatibleIds != null)
            ps.add(compatibleIds.isEmpty() ? cb.disjunction() : root.get("id").in(compatibleIds));
          if (type != null) ps.add(cb.equal(root.get("productType"), type));
          if (brand != null) ps.add(cb.equal(root.get("brand").get("id"), brand));
          if (category != null) ps.add(cb.equal(root.get("category").get("id"), category));
          if (min != null || max != null)
            ps.add(cb.greaterThan(root.get("price"), java.math.BigDecimal.ZERO));
          if (min != null) ps.add(cb.greaterThanOrEqualTo(root.get("price"), min));
          if (max != null) ps.add(cb.lessThanOrEqualTo(root.get("price"), max));
          if (keyword != null && !keyword.isBlank()) {
            String k =
                "%"
                    + keyword
                        .strip()
                        .toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_")
                    + "%";
            ps.add(
                cb.or(
                    cb.like(cb.lower(root.get("name")), k, '\\'),
                    cb.like(cb.lower(root.get("sku")), k, '\\')));
          }
          return cb.and(ps.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    Page<Product> result = products.findAll(spec, PageRequest.of(page, size, sorts.get(sort)));
    Map<Long, ProductDetails> byId =
        result.isEmpty()
            ? Map.<Long, ProductDetails>of()
            : details.findByProductIdIn(result.stream().map(Product::getId).toList()).stream()
                .collect(Collectors.toMap(ProductDetails::getProductId, Function.identity()));
    return PageResponse.of(result.map(p -> ProductDto.from(p, byId.get(p.getId()))));
  }

  @org.springframework.transaction.annotation.Transactional(
      propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
  public ProductDto save(Long id, ProductRequest request) {
    ProductColorService.validate(request.colors());
    ProductCoreService.StagedProduct staged = core.stage(id, request);
    try {
      detailWriter.write(staged, request);
      core.activate(staged);
    } catch (DataAccessException ex) {
      throw new ApiException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Đồng bộ chưa hoàn tất; sản phẩm #"
              + staged.id()
              + " đang DRAFT. Tải lại rồi đồng bộ lại.");
    }
    return get(staged.id().toString(), true);
  }

  @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
  public void archive(Long id) {
    core.archive(id);
  }
  @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
  public void restore(Long id) { core.restore(id); }

}
