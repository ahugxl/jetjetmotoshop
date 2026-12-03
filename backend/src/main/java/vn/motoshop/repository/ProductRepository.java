package vn.motoshop.repository;

import vn.motoshop.entity.*;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import vn.motoshop.entity.ProductStatus;

public interface ProductRepository
    extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
  @Override
  @EntityGraph(
      type = EntityGraph.EntityGraphType.LOAD,
      attributePaths = {"brand", "category"})
  Page<Product> findAll(
      org.springframework.data.jpa.domain.Specification<Product> spec, Pageable pageable);

  @Override
  @EntityGraph(
      type = EntityGraph.EntityGraphType.LOAD,
      attributePaths = {"brand", "category"})
  Page<Product> findAll(Pageable pageable);

  Optional<Product> findBySku(String sku);

  @EntityGraph(
      type = EntityGraph.EntityGraphType.LOAD,
      attributePaths = {"brand", "category"})
  Optional<Product> findBySlug(String slug);

  @Override
  @EntityGraph(
      type = EntityGraph.EntityGraphType.LOAD,
      attributePaths = {"brand", "category"})
  Optional<Product> findById(Long id);

  @Override
  @EntityGraph(
      type = EntityGraph.EntityGraphType.LOAD,
      attributePaths = {"brand", "category"})
  List<Product> findAllById(Iterable<Long> ids);

  @EntityGraph(
      type = EntityGraph.EntityGraphType.LOAD,
      attributePaths = {"brand", "category"})
  List<Product> findByStatusAndStockQuantityGreaterThan(
      ProductStatus status, int stock, Pageable pageable);

  @EntityGraph(
      type = EntityGraph.EntityGraphType.LOAD,
      attributePaths = {"brand", "category"})
  List<Product> findByProductTypeAndCategory_IdAndStatusAndStockQuantityGreaterThan(
      ProductType type, Long categoryId, ProductStatus status, int stock);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Product p where p.id=:id")
  Optional<Product> lockById(@Param("id") Long id);
}
