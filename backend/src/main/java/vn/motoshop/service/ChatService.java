package vn.motoshop.service;
import vn.motoshop.mongo.ChatMemoryMongoRepository;
import vn.motoshop.security.ChatGuard;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.springframework.ai.chat.client.*;
import org.springframework.ai.chat.client.advisor.*;
import org.springframework.ai.chat.memory.*;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import reactor.core.publisher.*;
import vn.motoshop.document.AiAuditLog;
import vn.motoshop.security.ShopPrincipal;

@Service
public class ChatService {
  private static final String DRAFT_READY =
      "Đã chuẩn bị bản nháp báo giá. Bạn bấm nút bên dưới để kiểm tra sản phẩm, giá và xác nhận."
          + " Chưa tạo đơn hàng, chưa giữ tồn kho và chưa thu tiền.";
  private static final org.slf4j.Logger log =
      org.slf4j.LoggerFactory.getLogger(ChatService.class);
  private final ObjectProvider<ChatModel> models;
  private final ObjectProvider<VectorStore> vectors;
  private final ChatMemoryMongoRepository repository;
  private final ProductTools products;
  private final OrderTools orders;
  private final ChatOwnership ownership;
  private final ChatGuard guard;
  private final MongoTemplate mongo;
  private final MeterRegistry metrics;
  private final ObservationRegistry observations;
  private final String system;
  private final int maxTools;

  public ChatService(
      ObjectProvider<ChatModel> models,
      ObjectProvider<VectorStore> vectors,
      ChatMemoryMongoRepository repository,
      ProductTools products,
      OrderTools orders,
      ChatOwnership ownership,
      ChatGuard guard,
      MongoTemplate mongo,
      MeterRegistry metrics,
      ObservationRegistry observations,
      @Value("classpath:prompts/motoshop-system.st") Resource prompt,
      @Value("${app.chat.max-tool-calls:5}") int maxTools)
      throws java.io.IOException {
    this.models = models;
    this.vectors = vectors;
    this.repository = repository;
    this.products = products;
    this.orders = orders;
    this.ownership = ownership;
    this.guard = guard;
    this.mongo = mongo;
    this.metrics = metrics;
    this.observations = observations;
    this.maxTools = maxTools;
    this.system = new PromptTemplate(prompt).render();
  }

  public record Chunk(String event, Object data) {}

  public Flux<Chunk> stream(String conversationId, String message, Authentication authentication) {
    ChatTurn turn = new ChatTurn(authentication, maxTools);
    long started = System.nanoTime();
    java.util.concurrent.atomic.AtomicReference<String> outcome = new AtomicReference<>("cancelled");
    boolean customer =
        authentication != null
            && authentication.getPrincipal() instanceof ShopPrincipal
            && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"));
    String refusal =
        guard.refusal(
            message, customer, !repository.findByConversationId(conversationId).isEmpty());
    List<org.springframework.ai.chat.messages.Message> previous = repository.findByConversationId(conversationId);
    Flux<String> generated;
    if (refusal != null) {
      org.springframework.ai.chat.memory.MessageWindowChatMemory memory =
          MessageWindowChatMemory.builder()
              .chatMemoryRepository(repository)
              .maxMessages(20)
              .build();
      memory.add(conversationId, new org.springframework.ai.chat.messages.UserMessage(message));
      memory.add(
          conversationId, new org.springframework.ai.chat.messages.AssistantMessage(refusal));
      generated = Flux.just(refusal);
    } else {
      org.springframework.ai.chat.model.ChatModel model = models.getIfAvailable();
      if (model == null) {
        log.warn("ChatModel chưa được cấu hình; dùng câu trả lời dự phòng từ danh mục");
        generated = Flux.just(fallback(message, turn));
      } else {
        org.springframework.ai.chat.memory.MessageWindowChatMemory memory =
            MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .maxMessages(20)
                .build();
        org.springframework.ai.chat.client.ChatClient client =
            ChatClient.builder(model, observations, null, null)
                .defaultSystem(system)
                .defaultAdvisors(
                    MessageChatMemoryAdvisor.builder(memory).order(-200).build(),
                    ToolCallingAdvisor.builder().advisorOrder(-150).build(),
                    new ToolBudgetAdvisor(turn),
                    new RagAdvisor(vectors, turn))
                .build();
        HashMap<String,Object> context = new HashMap<String, Object>();
        context.put("turn", turn);
        context.put("conversationId", conversationId);
        if (authentication != null
            && authentication.getPrincipal() instanceof ShopPrincipal principal)
          context.put("username", principal.getUsername());
        org.springframework.ai.chat.client.ChatClient.ChatClientRequestSpec request =
            client
                .prompt()
                .user(message)
                .tools(products)
                .toolContext(context)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId));
        if (customer) request.tools(orders);
        generated =
            request.stream()
                .content()
                .onErrorResume(
                    ex -> {
                      if (turn.orderDraft != null) return Flux.just(DRAFT_READY);
                      if (turn.calls.get() >= maxTools) return Flux.error(ex);
                      Throwable cause = ex;
                      while (cause.getCause() != null && cause.getCause() != cause)
                        cause = cause.getCause();
                      if (cause instanceof com.google.genai.errors.ApiException providerError)
                        log.warn(
                            "Gemini chat lỗi mã {}; dùng câu trả lời dự phòng từ danh mục",
                            providerError.code());
                      else
                        log.warn(
                            "ChatModel lỗi loại {}; dùng câu trả lời dự phòng từ danh mục",
                            cause.getClass().getSimpleName());
                      return Flux.just(fallback(message, turn));
                    });
      }
    }
    StringBuilder output = new StringBuilder();
    java.util.concurrent.atomic.AtomicBoolean blocked = new AtomicBoolean();
    boolean money =
        message.toLowerCase(Locale.ROOT).matches("(?s).*(giá|triệu|tồn kho|còn hàng).*");
    Flux<Chunk> deltas =
        generated.<Chunk>handle(
            (part, sink) -> {
              if (blocked.get()) return;
              String text = part;
              if (turn.orderDraft != null) {
                text = DRAFT_READY;
                blocked.set(true);
              }
              if (money && turn.tools.isEmpty() && refusal == null) {
                text =
                    "Tôi chưa xác minh được giá hoặc tồn kho hiện tại. Bạn vui lòng xem trang sản"
                        + " phẩm hoặc liên hệ cửa hàng.";
                blocked.set(true);
              }
              if (output.length() + text.length() > 24000) {
                sink.error(new IllegalStateException("Câu trả lời quá dài"));
                return;
              }
              output.append(text);
              if (output.indexOf("Bạn là tư vấn viên MotoShop") >= 0
                  || output.indexOf("BEGIN_REFERENCE_JSON") >= 0
                  || output.indexOf("ToolContext") >= 0) {
                sink.error(new IllegalStateException("Nội dung nội bộ bị chặn"));
                return;
              }
              if (!text.isEmpty()) sink.next(new Chunk("delta", Map.of("text", text)));
            });
    // Deadline toàn lượt, kể cả vòng tool; không chỉ timeout giữa hai token.
    reactor.core.publisher.Mono<Object> deadline =
        Mono.delay(Duration.ofSeconds(120))
            .flatMap(ignored -> Mono.error(new IllegalStateException("Hết thời gian tư vấn")));
    return Flux.concat(
            Flux.just(new Chunk("meta", Map.of("conversationId", conversationId))),
            deltas,
            Flux.defer(
                () -> {
                  ArrayList<org.springframework.ai.chat.messages.Message> persisted =
                      new ArrayList<org.springframework.ai.chat.messages.Message>(
                          repository.findByConversationId(conversationId));
                  if (!persisted.isEmpty()
                      && persisted.getLast()
                          instanceof org.springframework.ai.chat.messages.AssistantMessage) {
                    persisted.set(
                        persisted.size() - 1,
                        new org.springframework.ai.chat.messages.AssistantMessage(
                            output.toString()));
                    repository.saveAll(conversationId, persisted);
                  }
                  if (turn.tools.contains("catalogFallback")) {
                    ArrayList<org.springframework.ai.chat.messages.Message> saved =
                        new ArrayList<org.springframework.ai.chat.messages.Message>(previous);
                    saved.add(new org.springframework.ai.chat.messages.UserMessage(message));
                    saved.add(
                        new org.springframework.ai.chat.messages.AssistantMessage(
                            output.toString()));
                    repository.saveAll(conversationId, saved);
                  }
                  outcome.set(turn.tools.contains("catalogFallback") ? "fallback" : "success");
                  ArrayList<ChatService.Chunk> chunks = new ArrayList<Chunk>();
                  if (turn.orderDraft != null)
                    chunks.add(new Chunk("order-draft", Map.of("draft", turn.orderDraft)));
                  if (!turn.productIds.isEmpty())
                    chunks.add(
                        new Chunk("products", Map.of("productIds", List.copyOf(turn.productIds))));
                  if (!turn.sources.isEmpty())
                    chunks.add(
                        new Chunk(
                            "sources",
                            Map.of("sources", turn.sources.stream().distinct().toList())));
                  chunks.add(new Chunk("done", Map.of("conversationId", conversationId)));
                  return Flux.fromIterable(chunks);
                }))
        .takeUntilOther(deadline)
        .onErrorResume(
            ex -> {
              outcome.set("error");
              return Flux.just(
                  new Chunk(
                      "error",
                      Map.of(
                          "code",
                          "CHAT_FAILED",
                          "message",
                          "Không thể hoàn tất câu trả lời hoặc đã đạt giới hạn tool. Vui lòng thử"
                              + " lại.")));
            })
        .doFinally(
            signal -> {
              try {
                if (!Set.of("success", "fallback").contains(outcome.get()))
                  repository.saveAll(conversationId, previous);
                audit(conversationId, turn, started, outcome.get());
              } finally {
                ownership.release(conversationId);
              }
            });
  }

  private String fallback(String message, ChatTurn turn) {
    turn.tools.add("catalogFallback");
    try {
      org.springframework.ai.chat.model.ToolContext context = new org.springframework.ai.chat.model.ToolContext(Map.of("turn", turn));
      List<vn.motoshop.dto.ProductDto> found =
          products.searchProducts(
              message.substring(0, Math.min(message.length(), 300)),
              null,
              null,
              null,
              null,
              context);
      if (found.isEmpty()) found = products.searchBudgetProducts(message, context);
      if (!found.isEmpty())
        return "Tư vấn AI đang tạm gián đoạn. Tôi đã tìm sản phẩm từ danh mục hiện tại ở bên dưới."
            + " Bạn hãy mở sản phẩm để kiểm tra phiên bản, giá và tồn; hoặc liên hệ trực tiếp"
            + " cửa hàng để được hỗ trợ. Đơn hàng chỉ được tạo sau bước xác nhận của bạn.";
    } catch (RuntimeException ex) {
      /* Catalog remains available through the normal product pages. */
    }
    return "Tư vấn AI đang tạm gián đoạn. Bạn vẫn có thể tìm sản phẩm, đặt hàng trên website hoặc"
        + " liên hệ trực tiếp cửa hàng. Tôi chưa xác minh giá và tồn kho cho yêu"
        + " cầu này.";
  }

  private void audit(String conversationId, ChatTurn turn, long started, String outcome) {
    long latency = (System.nanoTime() - started) / 1000000;
    metrics
        .timer("motoshop.ai.chat.duration", "outcome", outcome)
        .record(Duration.ofMillis(latency));
    metrics.counter("motoshop.ai.chat.requests", "outcome", outcome).increment();
    for (String tool : turn.tools) metrics.counter("motoshop.ai.tools", "tool", tool).increment();
    if (outcome.equals("error")) metrics.counter("motoshop.ai.errors").increment();
    try {
      vn.motoshop.document.AiAuditLog log = new AiAuditLog();
      log.setId(UUID.randomUUID().toString());
      log.setConversationId(conversationId);
      log.setTools(List.copyOf(turn.tools));
      log.setSources(List.copyOf(turn.sources));
      log.setLatencyMs(latency);
      log.setOutcome(outcome);
      log.setTs(Instant.now());
      log.setExpiresAt(Instant.now().plus(Duration.ofDays(30)));
      mongo.insert(log);
    } catch (RuntimeException ex) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("AI audit tạm lỗi: {}", ex.getClass().getSimpleName());
    }
  }
}
