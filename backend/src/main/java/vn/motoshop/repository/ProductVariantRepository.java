package vn.motoshop.repository;

import vn.motoshop.entity.*;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {
  List<ProductVariant> findByProduct_IdAndActiveTrue(Long productId);

  List<ProductVariant> findByProduct_IdAndColorCodeAndActiveTrue(Long productId, String colorCode);
}
