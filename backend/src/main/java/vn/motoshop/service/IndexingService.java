package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.util.*;
import org.slf4j.*;
import org.springframework.boot.*;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.*;
import vn.motoshop.config.VectorProperties;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.repository.ProductRepository;

@Service
public class IndexingService {
  private static final Logger log = LoggerFactory.getLogger(IndexingService.class);
  private final ProductIndexer productIndexer;
  private final ProductRepository products;
  private final JdbcTemplate jdbc;
  private final VectorProperties properties;

  public IndexingService(
      ProductIndexer productIndexer,
      ProductRepository products,
      JdbcTemplate jdbc,
      VectorProperties properties) {
    this.productIndexer = productIndexer;
    this.products = products;
    this.jdbc = jdbc;
    this.properties = properties;
  }

  public record Result(int products) {}

  @PreAuthorize("hasRole('ADMIN')")
  public synchronized Result reindex() {
    return reindex(false);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public synchronized Result reindex(boolean onlyMissing) {
    if (!properties.isEnabled())
      throw new vn.motoshop.exception.ApiException(
          org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Chưa bật VectorStore");
    return rebuild(onlyMissing);
  }

  private Result rebuild(boolean onlyMissing) {
    int count = 0;
    Page<Product> page;
    int n = 0;
    do {
      page = products.findAll(PageRequest.of(n++, 100, Sort.by("id")));
      for (Product p : page) {
        if (onlyMissing
            && p.getStatus() == ProductStatus.ACTIVE
            && Boolean.TRUE.equals(
                jdbc.queryForObject(
                    "select exists(select 1 from vector_store where id=?::uuid)",
                    Boolean.class,
                    DocumentIds.of("product-" + p.getId())))) continue;
        try {
          retry(() -> productIndexer.reindex(p.getId()));
        } catch (RuntimeException ex) {
          String status =
              ex instanceof com.google.genai.errors.ApiException provider
                  ? " (mã nhà cung cấp " + provider.code() + ")"
                  : "";
          throw new vn.motoshop.exception.ApiException(
              org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
              "Chưa cập nhật được tìm kiếm cho sản phẩm #"
                  + p.getId()
                  + status
                  + ". Các mục đã xử lý được giữ lại; chọn bổ sung mục còn thiếu để tiếp tục.");
        }
        if (p.getStatus() == ProductStatus.ACTIVE) count++;
      }
    } while (page.hasNext());
    return new Result(count);
  }

  private void retry(Runnable action) {
    for (int attempt = 0; ; attempt++) {
      try {
        action.run();
        return;
      } catch (com.google.genai.errors.ApiException ex) {
        if (attempt >= 3 || ex.code() != 429 && ex.code() < 500) throw ex;
        log.warn("Nhà cung cấp embedding tạm lỗi {}, thử lại lần {}", ex.code(), attempt + 1);
        try {
          Thread.sleep(2000L << attempt);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
          throw new IllegalStateException("Đã dừng cập nhật tìm kiếm", interrupted);
        }
      }
    }
  }

  @EventListener(ApplicationReadyEvent.class)
  public void initialize() {
    if (properties.isEnabled()
        && properties.isInitializeOnStartup()
        && jdbc.queryForObject("select count(*) from vector_store", Long.class) == 0)
      try {
        rebuild(false);
      } catch (RuntimeException ex) {
        log.warn("Chưa nạp xong vector; dùng admin reindex: {}", ex.getClass().getSimpleName());
      }
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public synchronized void changed(ProductChangedEvent event) {
    if (properties.isEnabled() && !productIndexer.isStarterLoading())
      try {
        productIndexer.index(event.productId());
      } catch (RuntimeException ex) {
        log.warn(
            "Cập nhật vector productId={} thất bại: {}",
            event.productId(),
            ex.getClass().getSimpleName());
      }
  }
}
