package vn.motoshop.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.document.Cart;
import vn.motoshop.dto.*;
import vn.motoshop.dto.CheckoutForm;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.entity.*;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
@PreAuthorize("hasRole('CUSTOMER')")
@Transactional
public class ChatOrderService {
  private final EntityManager db;
  private final CurrentUser current;
  private final SelectionService selections;
  private final OrderService orders;
  private final ObjectMapper json;
  private final BigDecimal deliveryFee;
  @Autowired private CartStore carts;

  public ChatOrderService(
      EntityManager db,
      CurrentUser current,
      SelectionService selections,
      OrderService orders,
      @Qualifier("importObjectMapper") ObjectMapper json,
      @Value("${app.orders.delivery-fee:0}") BigDecimal fee) {
    this.db = db;
    this.current = current;
    this.selections = selections;
    this.orders = orders;
    this.json = json;
    this.deliveryFee = fee;
  }

  public record Input(
      @Positive @NotNull Long productId, @Positive Long variantId, @Min(1) @Max(99) int quantity) {}

  public record Prepare(@NotEmpty @Size(max = 20) List<@Valid Input> items) {}

  public record QuotedLine(
      Long productId,
      Long variantId,
      String name,
      String color,
      String size,
      int quantity,
      BigDecimal unitPrice,
      boolean gift,
      String variantName) {}

  public record Quote(
      List<QuotedLine> items, BigDecimal subtotal, BigDecimal deliveryFee, boolean highValue) {}

  public record View(UUID id, Instant expiresAt, Quote quote, Long orderId, String policy) {}

  public record Confirm(
      @NotNull @Valid CheckoutForm checkout,
      @AssertTrue boolean accepted,
      @AssertTrue boolean highValueAcknowledged) {}

  private String encode(Object v) {
    try {
      return json.writeValueAsString(v);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private <T> T decode(String v, Class<T> type) {
    try {
      return json.readValue(v, type);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private ChatOrderDraft owned(UUID id, boolean lock) {
    ChatOrderDraft d =
        db.find(
            ChatOrderDraft.class, id, lock ? LockModeType.PESSIMISTIC_WRITE : LockModeType.NONE);
    if (d == null || !d.getUser().getId().equals(current.id())) throw ApiException.notFound();
    return d;
  }

  private View view(ChatOrderDraft d) {
    return new View(
        d.getId(),
        d.getExpiresAt(),
        decode(d.getQuoteJson(), Quote.class),
        d.getConfirmedOrder() == null ? null : d.getConfirmedOrder().getId(),
        "Chỉ nhận tiền mặt. Báo giá có hiệu lực 15 phút, chưa giữ tồn. Đơn có xe hoặc từ 20 triệu"
            + " đồng chỉ nhận tại cửa hàng; admin xác nhận và gán số khung trước khi bàn giao. Giá,"
            + " khuyến mãi và tồn sẽ được kiểm tra lại khi xác nhận.");
  }

  public View prepare(List<Input> input) {
    return prepare(input, null);
  }

  public View prepare(List<Input> input, String conversationId) {
    return prepareInternal(input, conversationId, null);
  }

  public View prepareCheckout(CartStore.Snapshot cart) {
    if (!current.id().equals(cart.userId())) throw ApiException.notFound();
    List<ChatOrderService.Input> input =
        cart.items().stream()
            .map(l -> new Input(l.productId(), l.variantId(), l.quantity()))
            .toList();
    return prepareInternal(input, null, cart);
  }

  private View prepareInternal(List<Input> input, String conversationId, CartStore.Snapshot cart) {
    if (input == null || input.isEmpty() || input.size() > (cart == null ? 20 : 100))
      throw ApiException.conflict("Chọn 1–20 dòng sản phẩm");
    User u = db.find(User.class, current.id(), LockModeType.PESSIMISTIC_WRITE);
    if (db.createQuery(
                "select count(d) from ChatOrderDraft d where d.user=:u and d.createdAt>:at",
                Long.class)
            .setParameter("u", u)
            .setParameter("at", Instant.now().minusSeconds(60))
            .getSingleResult()
        >= 10) throw ApiException.conflict("Bạn tạo quá nhiều báo giá, vui lòng chờ một phút");
    TreeMap<Cart.Key, Integer> normalized = new TreeMap<Cart.Key, Integer>();
    for (ChatOrderService.Input i : input) {
      if (i.productId() == null || i.quantity() < 1 || i.quantity() > 99)
        throw ApiException.conflict("Sản phẩm hoặc số lượng không hợp lệ");
      Product p = db.find(Product.class, i.productId());
      if (p == null || p.getStatus() != ProductStatus.ACTIVE) throw ApiException.notFound();
      SelectionService.Selection s = selections.resolve(p, i.variantId(), null);
      normalized.merge(
          new Cart.Key(p.getId(), s.colorCode(), s.variantId()), i.quantity(), Math::addExact);
    }
    List<ChatOrderService.Input> canonical =
        normalized.entrySet().stream()
            .map(e -> new Input(e.getKey().productId(), e.getKey().variantId(), e.getValue()))
            .toList();
    ChatOrderService.Quote quote = quote(canonical, cart == null);
    ChatOrderDraft d = new ChatOrderDraft();
    d.setId(UUID.randomUUID());
    d.setUser(u);
    d.setCreatedAt(Instant.now());
    d.setExpiresAt(d.getCreatedAt().plusSeconds(900));
    d.setLinesJson(encode(canonical));
    d.setQuoteJson(encode(quote));
    d.setConversationId(conversationId);
    if (cart != null) d.setCartSnapshotJson(encode(cart));
    db.persist(d);
    return view(d);
  }

  private Quote quote(List<Input> lines, boolean chat) {
    ArrayList<ChatOrderService.QuotedLine> result = new ArrayList<QuotedLine>();
    boolean bike = false;
    for (ChatOrderService.Input i : lines) {
      Product p = db.find(Product.class, i.productId());
      if (p == null || p.getStatus() != ProductStatus.ACTIVE)
        throw ApiException.conflict("Sản phẩm đã ngừng bán");
      SelectionService.Selection s = selections.resolve(p, i.variantId(), null);
      if (s.price().signum() <= 0)
        throw ApiException.conflict("Phiên bản cần liên hệ báo giá, chưa thể đặt qua chat");
      if (i.quantity() < 1 || i.quantity() > 99 || s.stock() < i.quantity())
        throw ApiException.conflict("Không đủ hàng cho " + p.getName());
      if (p.getProductType() == ProductType.MOTORBIKE) {
        bike = true;
        if (chat && i.quantity() != 1)
          throw ApiException.conflict(
              "Mỗi báo giá chỉ mua một xe; liên hệ cửa hàng khi cần nhiều xe");
      }
      List<Promotion> offers =
          db.createQuery(
                  "select p from Promotion p where p.product.id=:id and p.active=true and"
                      + " p.startAt<=:now and p.endAt>:now order by p.id",
                  Promotion.class)
              .setParameter("id", p.getId())
              .setParameter("now", Instant.now())
              .getResultList();
      PromotionPricing.Offer offer = PromotionPricing.select(s.price(), offers);
      result.add(
          new QuotedLine(
              p.getId(),
              s.variantId(),
              p.getName(),
              s.colorName(),
              s.size(),
              i.quantity(),
              s.price().subtract(offer.discount()),
              false,
              s.variantId() == null
                  ? null
                  : db.find(ProductVariant.class, s.variantId()).getName()));
      if (offer.gift() != null) {
        ProductVariant g = offer.gift().getGiftVariant();
        int q = Math.multiplyExact(i.quantity(), offer.gift().getGiftQuantity());
        SelectionService.Selection gs = selections.resolve(g.getProduct(), g.getId(), null);
        if (!g.isActive() || g.getProduct().getStatus() != ProductStatus.ACTIVE || q > gs.stock())
          throw ApiException.conflict("Quà tặng không đủ tồn");
        result.add(
            new QuotedLine(
                g.getProduct().getId(),
                g.getId(),
                g.getProduct().getName(),
                g.getColorName(),
                g.getSize(),
                q,
                BigDecimal.ZERO,
                true,
                g.getName()));
      }
    }
    if (chat
        && result.stream()
                .filter(
                    l ->
                        !l.gift()
                            && db.find(Product.class, l.productId()).getProductType()
                                == ProductType.MOTORBIKE)
                .count()
            > 1) throw ApiException.conflict("Mỗi đơn chat chỉ đặt một xe");
    BigDecimal total =
        result.stream()
            .map(l -> l.unitPrice().multiply(BigDecimal.valueOf(l.quantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new Quote(
        result, total, deliveryFee, bike || total.compareTo(new BigDecimal("20000000")) >= 0);
  }

  @Transactional(readOnly = true)
  public List<View> pending() {
    return db
        .createQuery(
            "select d from ChatOrderDraft d where d.user.id=:uid and d.cartSnapshotJson is null and"
                + " d.cancelledAt is null and d.confirmedOrder is null and d.expiresAt>:now order"
                + " by d.createdAt desc",
            ChatOrderDraft.class)
        .setParameter("uid", current.id())
        .setParameter("now", Instant.now())
        .setMaxResults(10)
        .getResultList()
        .stream()
        .map(this::view)
        .toList();
  }

  public void cancel(UUID id) {
    ChatOrderDraft d = owned(id, true);
    if (d.getConfirmedOrder() != null)
      throw ApiException.conflict("Đơn đã được tạo, hãy xử lý tại trang đơn hàng");
    d.setCancelledAt(Instant.now());
  }

  public OrderDto confirm(UUID id, Confirm body) {
    // Khóa user trước draft và sản phẩm: đồng bộ thứ tự khóa với checkout.
    db.find(User.class, current.id(), LockModeType.PESSIMISTIC_WRITE);
    ChatOrderDraft d = owned(id, true);
    if (d.getConfirmedOrder() != null) return orders.mine(d.getConfirmedOrder().getId());
    if (!body.accepted() || !body.highValueAcknowledged())
      throw ApiException.conflict("Cần xác nhận thông tin và điều kiện mua hàng");
    if (d.getCancelledAt() != null || !d.getExpiresAt().isAfter(Instant.now()))
      throw ApiException.conflict("Báo giá đã hủy hoặc hết hạn, hãy tạo báo giá mới");
    ChatOrderService.Quote q = decode(d.getQuoteJson(), Quote.class);
    CheckoutForm request = body.checkout();
    if (!id.equals(request.getRequestId()))
      throw ApiException.conflict("Mã xác nhận không khớp báo giá");
    if (q.highValue() && !"PICKUP".equals(request.getFulfillmentMethod()))
      throw ApiException.conflict("Đơn giá trị cao cần nhận và kiểm tra tại cửa hàng");
    List<ChatOrderService.Input> lines = Arrays.asList(decode(d.getLinesJson(), Input[].class));
    CartStore.Snapshot snapshot =
        new CartStore.Snapshot(
            current.id(),
            null,
            lines.stream()
                .map(l -> new Cart.Line(l.productId(), null, l.quantity(), l.variantId()))
                .toList());
    if (d.getCartSnapshotJson() != null)
      snapshot = decode(d.getCartSnapshotJson(), CartStore.Snapshot.class);
    OrderDto order =
        d.getAdminQuoteId() == null
            ? orders.place(snapshot, request)
            : orders.placeQuoted(snapshot, request, d.getAdminQuoteId());
    BigDecimal expected =
        q.subtotal()
            .add(
                "PICKUP".equals(request.getFulfillmentMethod())
                    ? BigDecimal.ZERO
                    : q.deliveryFee());
    List<ChatOrderService.QuotedLine> actual =
        order.items().stream()
            .map(
                l ->
                    new QuotedLine(
                        l.productId(),
                        l.variantId(),
                        l.productNameSnapshot(),
                        l.colorName(),
                        l.size(),
                        l.quantity(),
                        l.unitPrice(),
                        l.gift(),
                        l.variantName()))
            .toList();
    if (expected.compareTo(order.totalAmount()) != 0
        || !signature(q.items()).equals(signature(actual)))
      throw ApiException.conflict(
          "Giá, phiên bản hoặc quà tặng đã thay đổi. Chưa tạo đơn; hãy yêu cầu báo giá mới");
    d.setConfirmedOrder(db.getReference(Order.class, order.id()));
    if (d.getCartSnapshotJson() != null) {
      CartStore.Snapshot purchased = snapshot;
      org.springframework.transaction.support.TransactionSynchronizationManager
          .registerSynchronization(
              new org.springframework.transaction.support.TransactionSynchronization() {
                public void afterCommit() {
                  try {
                    carts.removePurchased(purchased);
                  } catch (RuntimeException ex) {
                    org.slf4j.LoggerFactory.getLogger(ChatOrderService.class)
                        .warn("Đơn đã tạo; outbox sẽ thử dọn giỏ lại");
                  }
                }
              });
    }
    return order;
  }

  private List<String> signature(List<QuotedLine> lines) {
    return lines.stream()
        .map(
            l ->
                l.productId()
                    + ":"
                    + l.variantId()
                    + ":"
                    + l.variantName()
                    + ":"
                    + l.name()
                    + ":"
                    + l.color()
                    + ":"
                    + l.size()
                    + ":"
                    + l.quantity()
                    + ":"
                    + l.unitPrice().stripTrailingZeros().toPlainString()
                    + ":"
                    + l.gift())
        .sorted()
        .toList();
  }
}
