package vn.motoshop.repository;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.motoshop.entity.Category;

public interface CategoryRepository extends JpaRepository<Category, Long> {
  Optional<Category> findBySlug(String slug);
}
