package vn.motoshop.controller.admin;

import java.util.*;

import java.time.*;
import java.math.BigDecimal;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.entity.*;
import vn.motoshop.service.*;
import vn.motoshop.service.IndexingService;
import vn.motoshop.service.TrackingAnalyticsService;
import vn.motoshop.repository.ProductRepository;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPageController {
  private final SalesDashboardService salesDashboardService;
  private final OrderService orderService;
  private final UserAdminService userAdminService;
  private final TrackingAnalyticsService trackingAnalyticsService;
  private final ProductRepository productRepository;
  private final IndexingService indexingService;
  private final StoreBusinessService storeBusinessService;

  @GetMapping
  public String dashboard(Model model) {
    Instant to = Instant.now();
    model.addAttribute("stats", salesDashboardService.get(to.minus(Duration.ofDays(7)), to));
    return "admin/dashboard";
  }

  @GetMapping("/orders")
  public String orders(@RequestParam(defaultValue = "0") int page, Model model) {
    model.addAttribute("result", orderService.all(Math.max(0, page), 20));
    return "admin/orders";
  }

  @GetMapping("/orders/{id}")
  public String order(@PathVariable Long id, Model model) {
    OrderDto order = orderService.admin(id);
    BigDecimal received = storeBusinessService.adminOrderCash(id);
    BigDecimal refunded = BigDecimal.ZERO;
    for (StoreBusinessService.Ledger entry : storeBusinessService.ledger(id)) {
      if ("CASH_REFUND".equals(entry.kind())) refunded = refunded.add(entry.amount());
    }
    Map<Long, List<StoreBusinessService.OrderVehicle>> available = new LinkedHashMap<>();
    Map<Long, List<StoreBusinessService.OrderVehicle>> assigned = new LinkedHashMap<>();
    List<StoreBusinessService.OrderVehicle> vehicles = storeBusinessService.vehiclesForOrder(id);
    for (OrderDto.Item item : order.items()) {
      List<StoreBusinessService.OrderVehicle> candidates = new ArrayList<>();
      List<StoreBusinessService.OrderVehicle> selected = new ArrayList<>();
      for (StoreBusinessService.OrderVehicle vehicle : vehicles) {
        if (Objects.equals(item.id(), vehicle.orderItemId())) selected.add(vehicle);
        else if ("AVAILABLE".equals(vehicle.status()) && Objects.equals(item.variantId(), vehicle.variantId())) candidates.add(vehicle);
      }
      available.put(item.id(), candidates);
      assigned.put(item.id(), selected);
    }
    model.addAttribute("order", order);
    model.addAttribute("cashReceived", received);
    model.addAttribute("cashNextMin", received.add(BigDecimal.ONE));
    model.addAttribute("cashRefunded", refunded);
    model.addAttribute("cashOutstanding", order.totalAmount().subtract(received).max(BigDecimal.ZERO));
    model.addAttribute("cashRefundable", received.subtract(refunded).max(BigDecimal.ZERO));
    model.addAttribute("statusLabels", Map.of(
        "NEW", "Chờ xử lý", "CONFIRMED", "Đã xác nhận", "PAID", "Đã thanh toán",
        "SHIPPING", "Đang giao", "READY_FOR_PICKUP", "Sẵn sàng nhận tại cửa hàng",
        "DONE", "Hoàn thành", "CANCELLED", "Đã hủy", "DELIVERY_FAILED", "Giao thất bại",
        "NO_SHOW", "Khách không đến nhận", "RETURN_INSPECTION", "Chờ kiểm tra hàng nhận lại"));
    model.addAttribute("statuses", OrderService.allowedTransitions(order.status(), order.fulfillmentMethod()));
    model.addAttribute("availableVehicles", available);
    model.addAttribute("assignedVehicles", assigned);
    model.addAttribute("canAssign", Set.of("NEW", "CONFIRMED", "SHIPPING", "READY_FOR_PICKUP").contains(order.status()));
    model.addAttribute("canCollect", !"CANCELLED".equals(order.status()) && received.compareTo(order.totalAmount()) < 0);
    model.addAttribute("canRefund", "CANCELLED".equals(order.status()) && received.compareTo(refunded) > 0);
    model.addAttribute("canFail", Set.of("SHIPPING", "READY_FOR_PICKUP").contains(order.status()));
    model.addAttribute("canReceive", Set.of("DELIVERY_FAILED", "NO_SHOW").contains(order.status()));
    model.addAttribute("canInspect", "RETURN_INSPECTION".equals(order.status()));
    model.addAttribute("requestKey", UUID.randomUUID());
    return "admin/order";
  }

  @PostMapping("/orders/{id}/status")
  public String status(@PathVariable Long id, @RequestParam(required = false) OrderStatus status, RedirectAttributes ra) {
    try {
      if (status == null) throw new IllegalArgumentException("Vui lòng chọn trạng thái tiếp theo.");
      orderService.transition(id, status);
      ra.addFlashAttribute("message", "Đã cập nhật trạng thái đơn.");
    } catch (ApiException | IllegalArgumentException exception) {
      ra.addFlashAttribute("error", exception.getMessage());
    }
    return "redirect:/admin/orders/" + id;
  }

  @PostMapping("/orders/{id}/assign-vehicle")
  public String assignVehicle(@PathVariable Long id,
      @RequestParam @jakarta.validation.constraints.Positive Long itemId,
      @RequestParam @jakarta.validation.constraints.Positive Long unitId, RedirectAttributes ra) {
    try {
      storeBusinessService.assignOrderVehicle(id, itemId, unitId);
      ra.addFlashAttribute("message", "Đã gán xe vào dòng đơn.");
    } catch (ApiException | IllegalArgumentException exception) {
      ra.addFlashAttribute("error", exception.getMessage());
    }
    return "redirect:/admin/orders/" + id;
  }

  @GetMapping("/users")
  @PreAuthorize("hasRole('ADMIN')")
  public String users(@RequestParam(defaultValue = "0") int page, Model model) {
    model.addAttribute("result", userAdminService.list(Math.max(0, page), 20));
    model.addAttribute("roles", UserRole.values());
    return "admin/users";
  }

  @PostMapping("/users/{id}/role")
  @PreAuthorize("hasRole('ADMIN')")
  public String role(@PathVariable Long id, @RequestParam UserRole role) {
    userAdminService.role(id, role);
    return "redirect:/admin/users";
  }

  @PostMapping("/users/{id}/enabled")
  @PreAuthorize("hasRole('ADMIN')")
  public String enabled(@PathVariable Long id, @RequestParam boolean enabled) {
    userAdminService.enabled(id, enabled);
    return "redirect:/admin/users";
  }

  @GetMapping("/analytics")
  @PreAuthorize("hasRole('ADMIN')")
  public String analytics(Model model) {
    Instant to = Instant.now(), from = to.minus(Duration.ofDays(7));
    model.addAttribute("funnel", trackingAnalyticsService.funnel(from, to));
    List<TrackingAnalyticsService.Count> topProducts = trackingAnalyticsService.topProducts(from, to, 10);
    Set<Long> productIds = new HashSet<>();
    for (TrackingAnalyticsService.Count count : topProducts) productIds.add(count.productId());
    Map<Long, Product> viewedProducts = new HashMap<>();
    if (!productIds.isEmpty()) {
      for (Product product : productRepository.findAllById(productIds))
        viewedProducts.put(product.getId(), product);
    }
    model.addAttribute("topProducts", topProducts);
    model.addAttribute("viewedProducts", viewedProducts);
    model.addAttribute("from", from);
    model.addAttribute("to", to);
    model.addAttribute("keywords", trackingAnalyticsService.topKeywords(from, to, 10));
    model.addAttribute("ctr", trackingAnalyticsService.ctr(from, to));
    return "admin/analytics";
  }

  @PostMapping("/reindex")
  @PreAuthorize("hasRole('ADMIN')")
  public String reindex(
      @RequestParam(defaultValue = "false") boolean onlyMissing, RedirectAttributes ra) {
    String action = onlyMissing ? "bổ sung chỉ mục còn thiếu" : "chạy lại toàn bộ chỉ mục";
    ra.addFlashAttribute(
        "message", "Kết quả " + action + ": " + indexingService.reindex(onlyMissing));
    return "redirect:/admin";
  }
}
