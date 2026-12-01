package vn.motoshop.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;
import vn.motoshop.document.Cart;

public interface CartRepository extends MongoRepository<Cart, String> {}
