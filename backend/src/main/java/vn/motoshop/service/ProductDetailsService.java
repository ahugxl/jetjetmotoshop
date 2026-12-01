package vn.motoshop.service;

import java.util.*;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.exception.ApiException;
import vn.motoshop.mongo.ProductDetailsRepository;

@Service
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
public class ProductDetailsService {
  private final ProductDetailsRepository details;
  private final org.springframework.data.mongodb.core.MongoTemplate mongo;

  public ProductDetailsService(
      ProductDetailsRepository details, org.springframework.data.mongodb.core.MongoTemplate mongo) {
    this.details = details;
    this.mongo = mongo;
  }

  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public void write(ProductCoreService.StagedProduct staged, ProductRequest r) {
    ProductDetails d = details.findByProductId(staged.id()).orElseGet(ProductDetails::new);
    if (d.getId() != null && d.getRevision() == null) {
      // Nâng cấp lười document seed cũ bằng CAS, không quét hoặc ghi đè dữ liệu khác.
      Query query =
          new org.springframework.data.mongodb.core.query.Query(
              org.springframework.data.mongodb.core.query.Criteria.where("_id")
                  .is(d.getId())
                  .and("revision")
                  .exists(false));
      ProductDetails upgraded =
          mongo.findAndModify(
              query,
              new org.springframework.data.mongodb.core.query.Update().set("revision", 0L),
              org.springframework.data.mongodb.core.FindAndModifyOptions.options().returnNew(true),
              ProductDetails.class);
      d =
          upgraded != null
              ? upgraded
              : details.findByProductId(staged.id()).orElseThrow(ApiException::notFound);
    }
    if (d.getSyncVersion() != null && d.getSyncVersion() > staged.version())
      throw ApiException.conflict("Chi tiết đã được cập nhật bởi phiên bản mới hơn");
    if (d.getId() == null) d.setId("product-" + staged.id());
    d.setProductId(staged.id());
    d.setSyncVersion(staged.version());
    d.setDescription(r.description());
    d.setSpecs(r.specs());
    d.setFeatures(orEmpty(r.features()));
    d.setGallery(orEmpty(r.gallery()));
    d.setColors(orEmpty(r.colors()));
    d.setCompatibleModels(orEmpty(r.compatibleModels()));
    d.setTags(orEmpty(r.tags()));
    d.setSeoTitle(r.seoTitle());
    d.setSeoDescription(r.seoDescription());
    // @Version Mongo ngăn writer đã đọc document cũ ghi đè lên bản mới.
    details.save(d);
  }

  private static <T> List<T> orEmpty(List<T> list) {
    return list == null ? List.of() : list;
  }
}
