package vn.motoshop.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.util.ClassUtils;
import vn.motoshop.entity.EventType;

class ApplicationPropertiesTest {
  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withInitializer(new ConfigDataApplicationContextInitializer())
          .withPropertyValues(
              "spring.config.import=",
              "GEMINI_API_KEY=test-only-no-network",
              "EMBEDDING_DIMENSIONS=768",
              "VECTOR_ENABLED=false");

  @Test
  void devLoadsPropertiesWithoutAnAiProviderAndKeepsTrackingWeights() {
    runner
        .withPropertyValues("spring.profiles.active=dev")
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              ConfigurableEnvironment environment = context.getEnvironment();
              assertThat(environment.getProperty("spring.ai.model.chat")).isEqualTo("none");
              assertThat(environment.getProperty("spring.ai.model.embedding")).isEqualTo("none");
              assertThat(environment.getProperty("spring.ai.model.embedding.text"))
                  .isEqualTo("none");
              assertThat(environment.getProperty("app.vector.enabled", Boolean.class)).isFalse();
              assertThat(
                      environment.getProperty(
                          "spring.datasource.hikari.maximum-pool-size", Integer.class))
                  .isEqualTo(5);
              assertThat(environment.getProperty("spring.flyway.locations"))
                  .isEqualTo("classpath:db/migration,classpath:db/dev");
              assertThat(environment.getProperty("logging.level.org.springframework.ai"))
                  .isEqualTo("OFF");
              TrackingProperties trackingProperties =
                  Binder.get(environment).bind("app.tracking", TrackingProperties.class).get();
              assertThat(trackingProperties.getWeights())
                  .containsEntry(EventType.PRODUCT_VIEW, 1.0)
                  .containsEntry(EventType.PURCHASE, 6.0);
            });
  }

  @Test
  void geminiProfileSelectsOnlyGoogleChatAndEmbeddingWithTheSameDimensions() {
    runner
        .withPropertyValues("spring.profiles.active=dev,gemini")
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              ConfigurableEnvironment environment = context.getEnvironment();
              assertThat(environment.getProperty("spring.ai.model.chat")).isEqualTo("google-genai");
              assertThat(environment.getProperty("spring.ai.model.embedding")).isEqualTo("none");
              assertThat(environment.getProperty("spring.ai.model.embedding.text"))
                  .isEqualTo("google-genai");
              assertThat(
                      environment.getProperty(
                          "spring.ai.google.genai.embedding.text.dimensions", Integer.class))
                  .isEqualTo(768);
              assertThat(
                      environment.getProperty(
                          "spring.ai.vectorstore.pgvector.dimensions", Integer.class))
                  .isEqualTo(768);
              assertThat(
                      environment.getProperty(
                          "spring.flyway.placeholders.vectorDimensions", Integer.class))
                  .isEqualTo(768);
              assertThat(environment.getProperty("app.vector.enabled", Boolean.class)).isFalse();
            });
  }

  @Test
  void prodPropertiesKeepSecureCookiesAndPrivateDocumentation() {
    runner
        .withPropertyValues("spring.profiles.active=prod")
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              ConfigurableEnvironment environment = context.getEnvironment();
              assertThat(environment.getProperty("app.security.cookie-secure", Boolean.class))
                  .isTrue();
              assertThat(environment.getProperty("app.security.docs-public", Boolean.class))
                  .isFalse();
              assertThat(environment.getProperty("management.endpoint.health.show-details"))
                  .isEqualTo("never");
              assertThat(environment.getProperty("spring.flyway.locations"))
                  .isEqualTo("classpath:db/migration");
              assertThat(environment.getProperty("server.servlet.session.timeout"))
                  .isEqualTo("30m");
            });
  }

  @Test
  void localChatCanUseGeminiWithoutEnablingEmbeddingOrVectorStore() {
    runner.withPropertyValues("spring.profiles.active=local", "CHAT_PROVIDER=google-genai")
        .run(context -> {
          assertThat(context).hasNotFailed();
          ConfigurableEnvironment environment = context.getEnvironment();
          assertThat(environment.getProperty("spring.ai.model.chat")).isEqualTo("google-genai");
          assertThat(environment.getProperty("spring.ai.model.embedding.text")).isEqualTo("none");
          assertThat(environment.getProperty("app.vector.enabled", Boolean.class)).isFalse();
        });
  }

  @Test
  void removedProvidersAreAbsentAndGeminiModelsRemainOnTheClasspath() {
    ClassLoader classLoader = getClass().getClassLoader();
    assertThat(ClassUtils.isPresent("org.springframework.ai.ollama.OllamaChatModel", classLoader))
        .isFalse();
    assertThat(ClassUtils.isPresent("org.springframework.ai.openai.OpenAiChatModel", classLoader))
        .isFalse();
    assertThat(
            ClassUtils.isPresent(
                "org.springframework.ai.google.genai.GoogleGenAiChatModel", classLoader))
        .isTrue();
  }
}
