package vn.motoshop.mongo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import vn.motoshop.document.ChatConversation;

class ChatMemoryMappingTest {
  private final MongoTemplate mongo = mock(MongoTemplate.class);
  private final ChatMemoryMongoRepository repository = new ChatMemoryMongoRepository(mongo);

  @Test
  void memoryRoundTripPreservesToolCallsResponsesAndExcludesSystemPrompt() {
    AssistantMessage assistant =
        AssistantMessage.builder()
            .content("Đang kiểm tra giá")
            .toolCalls(
                List.of(
                    new AssistantMessage.ToolCall(
                        "call-1", "function", "checkStock", "{\"productId\":1}")))
            .build();
    ToolResponseMessage tool =
        ToolResponseMessage.builder()
            .responses(
                List.of(
                    new ToolResponseMessage.ToolResponse(
                        "call-1", "checkStock", "{\"price\":100000}")))
            .build();
    repository.saveAll(
        "conversation-test",
        List.of(
            new SystemMessage("Không lưu prompt"),
            new UserMessage("Giá bao nhiêu?"),
            assistant,
            tool));
    ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
    verify(mongo).updateFirst(any(Query.class), update.capture(), eq(ChatConversation.class));
    Document changedFields = update.getValue().getUpdateObject().get("$set", Document.class);
    List<?> rawMessages = (List<?>) changedFields.get("messages");
    List<ChatConversation.StoredMessage> messages = new ArrayList<>();
    for (Object rawMessage : rawMessages) messages.add((ChatConversation.StoredMessage) rawMessage);
    assertThat(messages)
        .extracting(ChatConversation.StoredMessage::type)
        .containsExactly("USER", "ASSISTANT", "TOOL");
    ChatConversation conversation = new ChatConversation();
    conversation.setExpiresAt(Instant.now().plusSeconds(300));
    conversation.setMessages(messages);
    when(mongo.findById("conversation-test", ChatConversation.class)).thenReturn(conversation);
    List<Message> restored = repository.findByConversationId("conversation-test");
    assertThat(restored).hasSize(3);
    assertThat(restored.get(0).getText()).isEqualTo("Giá bao nhiêu?");
    assertThat(((AssistantMessage) restored.get(1)).getToolCalls().getFirst().name())
        .isEqualTo("checkStock");
    assertThat(((AssistantMessage) restored.get(1)).getToolCalls().getFirst().arguments())
        .isEqualTo("{\"productId\":1}");
    assertThat(((ToolResponseMessage) restored.get(2)).getResponses().getFirst().responseData())
        .isEqualTo("{\"price\":100000}");
  }

  @Test
  void expiredHistoryStaysEmptyAndOldAssistantWithoutCallsStillLoads() {
    ChatConversation conversation = new ChatConversation();
    conversation.setExpiresAt(Instant.now().minusSeconds(1));
    when(mongo.findById("old", ChatConversation.class)).thenReturn(conversation);
    assertThat(repository.findByConversationId("old")).isEmpty();
    conversation.setExpiresAt(Instant.now().plusSeconds(300));
    conversation.setMessages(
        List.of(new ChatConversation.StoredMessage("ASSISTANT", "Xin chào", null, List.of())));
    List<Message> restored = repository.findByConversationId("old");
    assertThat(restored.getFirst().getText()).isEqualTo("Xin chào");
    assertThat(((AssistantMessage) restored.getFirst()).getToolCalls()).isEmpty();
  }
}
