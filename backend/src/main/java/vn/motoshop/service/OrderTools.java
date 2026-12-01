package vn.motoshop.service;

import java.util.*;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import vn.motoshop.dto.OrderSummaryDto;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.security.CustomUserDetailsService;
import vn.motoshop.security.ShopPrincipal;

@Component
public class OrderTools {
  private final OrderService orders;
  private final CustomUserDetailsService users;
  private final ChatOrderService drafts;

  public OrderTools(
      OrderService orders,
      CustomUserDetailsService users,
      ChatOrderService drafts) {
    this.orders = orders;
    this.users = users;
    this.drafts = drafts;
  }

  @Tool(
      description =
          "Xem tối đa 10 đơn hàng của chính người đang đăng nhập. Không nhận username hoặc userId"
              + " từ model.")
  public PageResponse<OrderSummaryDto> getMyOrders(ToolContext context) {
    return authenticated(context, "getMyOrders", () -> orders.mine(0, 10));
  }

  @Tool(
      returnDirect = true,
      description =
          "Chuẩn bị báo giá đặt hàng từ các productId, variantId và số lượng khách đã chọn rõ. Nếu"
              + " chưa rõ phiên bản/màu/kích cỡ, hỏi lại. Không tạo đơn, không thu tiền. Khách phải"
              + " xác nhận trên mẫu riêng. Đơn xe hoặc từ 20 triệu phải nhận tại cửa hàng, chỉ một"
              + " xe mỗi báo giá.")
  public ChatOrderService.View prepareOrder(
      List<ChatOrderService.Input> items, ToolContext context) {
    return authenticated(
        context,
        "prepareOrder",
        () -> {
          ChatOrderService.View view =
              drafts.prepare(items, (String) context.getContext().get("conversationId"));
          ((ChatTurn) context.getContext().get("turn")).orderDraft = view;
          return view;
        });
  }

  private <T> T authenticated(
      ToolContext context, String tool, java.util.function.Supplier<T> action) {
    ChatTurn turn = (ChatTurn) context.getContext().get("turn");
    turn.tool(tool);
    if (!(context.getContext().get("username") instanceof String username)
        || turn.authentication == null
        || !(turn.authentication.getPrincipal() instanceof ShopPrincipal original))
      throw new org.springframework.security.access.AccessDeniedException("Cần đăng nhập CUSTOMER");
    ShopPrincipal fresh = users.loadById(original.getId());
    if (!fresh.isEnabled()
        || !fresh.getUsername().equals(username)
        || fresh.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER")))
      throw new org.springframework.security.access.AccessDeniedException(
          "Chỉ CUSTOMER xem đơn của mình");
    SecurityContext old = SecurityContextHolder.getContext();
    SecurityContext ctx = SecurityContextHolder.createEmptyContext();
    ctx.setAuthentication(
        new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
            fresh, null, fresh.getAuthorities()));
    try {
      SecurityContextHolder.setContext(ctx);
      return action.get();
    } finally {
      SecurityContextHolder.setContext(old);
    }
  }
}
