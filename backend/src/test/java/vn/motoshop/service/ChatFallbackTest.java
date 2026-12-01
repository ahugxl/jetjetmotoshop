package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.mongodb.core.MongoTemplate;
import vn.motoshop.mongo.ChatMemoryMongoRepository;
import vn.motoshop.security.ChatGuard;

class ChatFallbackTest {
  @Test
  void missingProviderReturnsUsefulSafeFallbackAndReleasesConversation() throws Exception {
    @SuppressWarnings("unchecked")
    ObjectProvider<ChatModel> models = mock(ObjectProvider.class);
    @SuppressWarnings("unchecked")
    ObjectProvider<VectorStore> vectors = mock(ObjectProvider.class);
    ChatMemoryMongoRepository memory = mock(ChatMemoryMongoRepository.class);
    when(memory.findByConversationId(anyString())).thenReturn(List.of());
    ChatOwnership ownership = mock(ChatOwnership.class);
    ProductTools products = mock(ProductTools.class);
    ChatService chat =
        new ChatService(
            models,
            vectors,
            memory,
            products,
            mock(OrderTools.class),
            ownership,
            new ChatGuard(),
            mock(MongoTemplate.class),
            new SimpleMeterRegistry(),
            ObservationRegistry.NOOP,
            new ByteArrayResource("Tư vấn MotoShop".getBytes(StandardCharsets.UTF_8)),
            5);
    List<ChatService.Chunk> chunks =
        chat.stream("test-conversation", "Tôi muốn mua xe Honda", null)
            .collectList()
            .block(Duration.ofSeconds(5));
    assertThat(chunks)
        .extracting(ChatService.Chunk::event)
        .containsExactly("meta", "delta", "done");
    assertThat(chunks.toString())
        .contains("tạm gián đoạn", "chưa xác minh")
        .doesNotContain("token=", "api-key");
    verify(ownership).release("test-conversation");
    verify(memory).saveAll(eq("test-conversation"), argThat(messages -> messages.size() == 2));
  }
}
