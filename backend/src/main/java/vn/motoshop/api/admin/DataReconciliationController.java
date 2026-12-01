package vn.motoshop.api.admin;

import java.util.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.document.ProductDetails;

@RestController
@RequestMapping("/api/admin/commerce-reconciliation")
@PreAuthorize("hasRole('ADMIN')")
public class DataReconciliationController {
  private final JdbcTemplate db;
  private final MongoTemplate mongo;

  public DataReconciliationController(JdbcTemplate db, MongoTemplate mongo) {
    this.db = db;
    this.mongo = mongo;
  }

  @org.springframework.beans.factory.annotation.Autowired
  private vn.motoshop.service.ProductIndexer indexer;

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.beans.factory.ObjectProvider<
          org.springframework.ai.vectorstore.VectorStore>
      stores;

  @PostMapping("/products/{id}/reindex")
  public void reindex(@PathVariable Long id) {
    if (stores.getIfAvailable() == null)
      throw vn.motoshop.exception.ApiException.conflict(
          "Chưa kết nối chỉ mục AI; dữ liệu sản phẩm vẫn dùng được");
    indexer.index(id);
  }

  @GetMapping
  public Object get() {
    HashSet<Long> sql = new HashSet<>(db.queryForList("select id from product", Long.class));
    List<ProductDetails> docs = mongo.findAll(ProductDetails.class);
    HashSet<Long> ids = new HashSet<Long>();
    ArrayList<Long> orphan = new ArrayList<Long>();
    for (ProductDetails d : docs) {
      ids.add(d.getProductId());
      if (!sql.contains(d.getProductId())) orphan.add(d.getProductId());
    }
    HashSet<Long> missing = new HashSet<>(sql);
    missing.removeAll(ids);
    LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
    result.put("missingDetails", missing);
    result.put("orphanDetails", orphan);
    result.put(
        "draftProducts",
        db.queryForList("select id,name,updated_at from product where status='DRAFT'"));
    result.put(
        "stockDrifts",
        db.queryForList(
            "select p.id,p.name,p.stock_quantity,coalesce(sum(v.stock_quantity),0)as variant_total"
                + " from product p left join product_variant v on v.product_id=p.id group by p.id"
                + " having p.stock_quantity<>coalesce(sum(v.stock_quantity),0)"));
    if (Boolean.TRUE.equals(
        db.queryForObject("select to_regclass('public.vector_store') is not null", Boolean.class)))
      result.put(
          "missingVectors",
          db.queryForList(
              "select p.id,p.name from product p where p.status='ACTIVE' and not exists(select 1"
                  + " from vector_store v where v.metadata->>'type'='PRODUCT'and"
                  + " v.metadata->>'productId'=p.id::text)"));
    return result;
  }
}
