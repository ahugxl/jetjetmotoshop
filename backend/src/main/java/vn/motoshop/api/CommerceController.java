package vn.motoshop.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.service.*;

@RestController
@RequestMapping("/api")
public class CommerceController {
  private final CommerceOperationsService commerce;

  public CommerceController(CommerceOperationsService commerce) {
    this.commerce = commerce;
  }

  public record Cost(
      @NotNull @DecimalMin("0") BigDecimal cost, @NotBlank @Size(max = 1000) String reason) {}

  @GetMapping("/admin/commerce/{resource}")
  @PreAuthorize("hasRole('ADMIN')")
  public Object list(
      @PathVariable String resource,
      @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page) {
    return commerce.list(resource, page);
  }

  @GetMapping("/me/commerce/{resource}")
  @PreAuthorize("isAuthenticated()")
  public Object mine(@PathVariable String resource) {
    return commerce.mine(resource);
  }

  @PostMapping("/admin/commerce/stock-receipts")
  @PreAuthorize("hasRole('ADMIN')")
  public Long receiveStock(@RequestBody CommerceOperationsService.StockReceipt input) {
    return commerce.receiveStock(input);
  }

  @PutMapping("/admin/commerce/variants/{id}/opening-cost")
  @PreAuthorize("hasRole('ADMIN')")
  public void cost(@PathVariable Long id, @RequestBody @Valid Cost r) {
    commerce.openingCost(id, r.cost(), r.reason());
  }

  @GetMapping("/admin/commerce-profit")
  @PreAuthorize("hasRole('ADMIN')")
  public Object profit(@RequestParam Instant from, @RequestParam Instant to) {
    return commerce.profit(from, to);
  }

  @GetMapping("/admin/commerce-choices")
  @PreAuthorize("hasRole('ADMIN')")
  public Object choices() {
    return commerce.choices();
  }

  @GetMapping("/me/commerce-vehicles")
  @PreAuthorize("hasRole('CUSTOMER')")
  public Object vehicles() {
    return commerce.vehicles();
  }

}
