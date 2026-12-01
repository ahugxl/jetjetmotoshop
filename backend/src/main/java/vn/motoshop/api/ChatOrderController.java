package vn.motoshop.api;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.service.ChatOrderService;

@RestController
@RequestMapping("/api/me/chat-orders")
public class ChatOrderController {
  private final ChatOrderService orders;

  public ChatOrderController(ChatOrderService orders) {
    this.orders = orders;
  }

  @GetMapping
  public List<ChatOrderService.View> pending() {
    return orders.pending();
  }

  @PostMapping
  public ChatOrderService.View prepare(@RequestBody @Valid ChatOrderService.Prepare body) {
    return orders.prepare(body.items());
  }

  @PostMapping("/{id}/confirm")
  public OrderDto confirm(
      @PathVariable UUID id, @RequestBody @Valid ChatOrderService.Confirm body) {
    return orders.confirm(id, body);
  }

  @DeleteMapping("/{id}")
  public void cancel(@PathVariable UUID id) {
    orders.cancel(id);
  }
}
