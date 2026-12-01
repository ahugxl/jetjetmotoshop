package vn.motoshop.config;

import org.springframework.context.annotation.*;

@Configuration
@Profile({"gemini", "local"})
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name = "spring.ai.model.embedding.text",
    havingValue = "google-genai")
@Import(
    org.springframework.ai.model.google.genai.autoconfigure.embedding
        .GoogleGenAiEmbeddingConnectionAutoConfiguration.class)
public class GeminiConnectionConfig {}
