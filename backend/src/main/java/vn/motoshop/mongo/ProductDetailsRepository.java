package vn.motoshop.mongo;

import java.util.*;
import org.springframework.data.mongodb.repository.MongoRepository;
import vn.motoshop.document.ProductDetails;

public interface ProductDetailsRepository extends MongoRepository<ProductDetails, String> {
  List<ProductDetails> findByCompatibleModels(Long productId);

  Optional<ProductDetails> findByProductId(Long productId);

  List<ProductDetails> findByProductIdIn(Collection<Long> ids);
}
