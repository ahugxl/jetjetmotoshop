package vn.motoshop.repository;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.motoshop.entity.Brand;

public interface BrandRepository extends JpaRepository<Brand, Long> {
  Optional<Brand> findBySlug(String slug);
}
