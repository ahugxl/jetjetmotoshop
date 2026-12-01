package vn.motoshop.dto;

import java.util.*;


import com.fasterxml.jackson.annotation.JsonProperty;

/** Kết quả của một lần chạy ProductImporter. */
public class ImportReport {

  public record RowError(int line, String sku, String reason) {}

  private int created = 0;
  private int updated = 0;
  private int skipped = 0;
  private final List<RowError> errors = new ArrayList<>();
  private final List<Long> affectedProductIds = new ArrayList<>();
  private String reindexStatus = "Chưa thực hiện";

  public void recordCreated(Long id) {
    created++;
    if (id != null) affectedProductIds.add(id);
  }

  public void recordUpdated(Long id) {
    updated++;
    if (id != null) affectedProductIds.add(id);
  }

  public void recordSkipped() {
    skipped++;
  }

  public void recordError(int line, String sku, String reason) {
    errors.add(new RowError(line, sku, reason));
  }

  public void setReindexStatus(String reindexStatus) {
    this.reindexStatus = reindexStatus;
  }

  @JsonProperty
  public int created() {
    return created;
  }

  @JsonProperty
  public int updated() {
    return updated;
  }

  @JsonProperty
  public int skipped() {
    return skipped;
  }

  @JsonProperty
  public List<RowError> errors() {
    return List.copyOf(errors);
  }

  @JsonProperty
  public List<Long> affectedProductIds() {
    return List.copyOf(affectedProductIds);
  }

  @JsonProperty
  public String reindexStatus() {
    return reindexStatus;
  }

  @JsonProperty
  public int total() {
    return created + updated + skipped + errors.size();
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("=== Báo cáo nhập sản phẩm ===\n");
    sb.append(String.format("Tổng bản ghi : %d%n", total()));
    sb.append(String.format("  Thêm mới   : %d%n", created));
    sb.append(String.format("  Cập nhật   : %d%n", updated));
    sb.append(String.format("  Bỏ qua     : %d%n", skipped));
    sb.append(String.format("  Lỗi        : %d%n", errors.size()));
    sb.append(String.format("Reindex vector : %s%n", reindexStatus));
    if (!errors.isEmpty()) {
      sb.append("\nChi tiết lỗi:\n");
      for (ImportReport.RowError e : errors) {
        sb.append(String.format("  Dòng %3d | SKU=%-40s | %s%n", e.line(), e.sku(), e.reason()));
      }
    }
    return sb.toString();
  }
}
