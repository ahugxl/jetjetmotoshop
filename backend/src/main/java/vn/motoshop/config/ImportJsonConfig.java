package vn.motoshop.config;

import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The importer uses Jackson 2; Boot 4's HTTP mapper is Jackson 3 (a different type). */
@Configuration
public class ImportJsonConfig {
  @Bean
  ObjectMapper importObjectMapper() {
    JsonMapper mapper = JsonMapper.builder().findAndAddModules().build();
    mapper
        .getFactory()
        .setStreamReadConstraints(
            StreamReadConstraints.builder().maxNestingDepth(30).maxStringLength(100_000).build());
    return mapper;
  }
}
