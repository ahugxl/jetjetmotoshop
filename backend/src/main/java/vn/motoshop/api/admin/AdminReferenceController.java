package vn.motoshop.api.admin;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.entity.*;
import vn.motoshop.entity.Brand;
import vn.motoshop.entity.Category;
import vn.motoshop.exception.ApiException;

@RestController
@RequestMapping("/api/admin/references")
@PreAuthorize("hasRole('ADMIN')")
@Transactional
public class AdminReferenceController {
  private final EntityManager db;

  public AdminReferenceController(EntityManager db) {
    this.db = db;
  }

  public record Input(
      @NotBlank @Size(max = 150) String name,
      @NotBlank @Size(max = 150) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*") String slug) {}

  public record View(Long id, String name, String slug) {}

  private boolean brand(String kind) {
    if (!Set.of("brands", "categories").contains(kind)) throw ApiException.notFound();
    return kind.equals("brands");
  }

  @GetMapping("/{kind}")
  @Transactional(readOnly = true)
  public List<View> list(@PathVariable String kind) {
    return brand(kind)
        ? db.createQuery("from Brand order by name", Brand.class).getResultList().stream()
            .map(b -> new View(b.getId(), b.getName(), b.getSlug()))
            .toList()
        : db.createQuery("from Category order by name", Category.class).getResultList().stream()
            .map(b -> new View(b.getId(), b.getName(), b.getSlug()))
            .toList();
  }

  @PostMapping("/{kind}")
  public View create(@PathVariable String kind, @RequestBody @Valid Input input) {
    return save(kind, null, input);
  }

  @PutMapping("/{kind}/{id}")
  public View update(
      @PathVariable String kind, @PathVariable Long id, @RequestBody @Valid Input input) {
    return save(kind, id, input);
  }

  private View save(String kind, Long id, Input input) {
    boolean b = brand(kind);
    String entity = b ? "Brand" : "Category";
    if (db.createQuery(
                "select count(r) from "
                    + entity
                    + " r where (r.slug=:slug or lower(r.name)=:name) and (:id is null or"
                    + " r.id<>:id)",
                Long.class)
            .setParameter("slug", input.slug())
            .setParameter("name", input.name().trim().toLowerCase(Locale.ROOT))
            .setParameter("id", id)
            .getSingleResult()
        > 0) throw ApiException.conflict("Tên hoặc mã đường dẫn đã tồn tại");
    if (b) {
      Brand v = id == null ? new Brand() : db.find(Brand.class, id, LockModeType.PESSIMISTIC_WRITE);
      if (v == null) throw ApiException.notFound();
      v.setName(input.name().trim());
      v.setSlug(input.slug());
      if (id == null) db.persist(v);
      db.flush();
      return new View(v.getId(), v.getName(), v.getSlug());
    }
    Category v =
        id == null ? new Category() : db.find(Category.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (v == null) throw ApiException.notFound();
    v.setName(input.name().trim());
    v.setSlug(input.slug());
    if (id == null) db.persist(v);
    db.flush();
    return new View(v.getId(), v.getName(), v.getSlug());
  }

  @DeleteMapping("/{kind}/{id}")
  public void delete(@PathVariable String kind, @PathVariable Long id) {
    boolean b = brand(kind);
    Object value =
        b
            ? db.find(Brand.class, id, LockModeType.PESSIMISTIC_WRITE)
            : db.find(Category.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (value == null) throw ApiException.notFound();
    if (db.createQuery(
                "select count(p) from Product p where p." + (b ? "brand" : "category") + ".id=:id",
                Long.class)
            .setParameter("id", id)
            .getSingleResult()
        > 0)
      throw ApiException.conflict("Đang có sản phẩm sử dụng, hãy chuyển sản phẩm trước khi xóa");
    db.remove(value);
  }
}
