package vn.motoshop.mongo;

import java.time.*;
import java.util.*;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.stereotype.Repository;
import vn.motoshop.document.ChatConversation;

@Repository
public class ChatMemoryMongoRepository implements ChatMemoryRepository {
  private final MongoTemplate mongo;

  public ChatMemoryMongoRepository(MongoTemplate mongo) {
    this.mongo = mongo;
  }

  public List<String> findConversationIds() {
    throw new UnsupportedOperationException("Dùng API lịch sử theo owner");
  }

  public List<Message> findByConversationId(String id) {
    ChatConversation c = mongo.findById(id, ChatConversation.class);
    if (c == null || !c.getExpiresAt().isAfter(Instant.now())) return List.of();
    return c.getMessages().stream().map(this::decode).toList();
  }

  public void saveAll(String id, List<Message> messages) {
    List<ChatConversation.StoredMessage> stored =
        messages.stream()
            .filter(m -> m.getMessageType() != MessageType.SYSTEM)
            .map(this::encode)
            .toList();
    // Chỉ cập nhật hội thoại còn sống; không upsert để không hồi sinh lịch sử đã xóa.
    mongo.updateFirst(
        Query.query(Criteria.where("_id").is(id).and("expiresAt").gt(Instant.now())),
        new Update()
            .set("messages", stored)
            .set("updatedAt", Instant.now())
            .set("expiresAt", Instant.now().plus(Duration.ofDays(30))),
        ChatConversation.class);
  }

  public void deleteByConversationId(String id) {
    mongo.remove(Query.query(Criteria.where("_id").is(id)), ChatConversation.class);
  }

  private ChatConversation.StoredMessage encode(Message m) {
    List<ChatConversation.Call> calls =
        m instanceof AssistantMessage a
            ? a.getToolCalls().stream()
                .map(c -> new ChatConversation.Call(c.id(), c.type(), c.name(), c.arguments()))
                .toList()
            : List.<ChatConversation.Call>of();
    List<ChatConversation.Response> responses =
        m instanceof ToolResponseMessage t
            ? t.getResponses().stream()
                .map(r -> new ChatConversation.Response(r.id(), r.name(), r.responseData()))
                .toList()
            : List.<ChatConversation.Response>of();
    return new ChatConversation.StoredMessage(
        m.getMessageType().name(), m.getText(), calls, responses);
  }

  private Message decode(ChatConversation.StoredMessage m) {
    return switch (m.type()) {
      case "USER" -> new UserMessage(Objects.toString(m.text(), ""));
      case "ASSISTANT" ->
          AssistantMessage.builder()
              .content(m.text())
              .toolCalls(
                  m.calls() == null
                      ? List.of()
                      : m.calls().stream()
                          .map(
                              c ->
                                  new AssistantMessage.ToolCall(
                                      c.id(), c.type(), c.name(), c.arguments()))
                          .toList())
              .build();
      case "TOOL" ->
          ToolResponseMessage.builder()
              .responses(
                  m.responses().stream()
                      .map(r -> new ToolResponseMessage.ToolResponse(r.id(), r.name(), r.data()))
                      .toList())
              .build();
      default -> throw new IllegalStateException("Loại message memory không hợp lệ");
    };
  }
}
