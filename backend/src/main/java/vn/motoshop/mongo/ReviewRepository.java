package vn.motoshop.mongo;

import java.util.*;

import org.springframework.data.domain.*;
import org.springframework.data.mongodb.repository.MongoRepository;
import vn.motoshop.document.Review;

public interface ReviewRepository extends MongoRepository<Review, String> {
  Page<Review> findByProductIdAndHiddenNot(Long productId, boolean hidden, Pageable pageable);

  List<Review> findByUserId(Long userId);

  Page<Review> findByProductId(Long productId, Pageable pageable);
}
