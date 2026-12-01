package vn.motoshop.config;

import org.springframework.context.annotation.*;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import vn.motoshop.dto.ProductColor;

@Configuration
public class ProductColorMongoConfig {
  @ReadingConverter
  public static class LegacyColorReader implements Converter<String, ProductColor> {
    public ProductColor convert(String source) {
      return ProductColor.legacy(source);
    }
  }

  @Bean
  MongoCustomConversions mongoCustomConversions() {
    return MongoCustomConversions.create(
        adapter -> adapter.registerConverter(new LegacyColorReader()));
  }
}
