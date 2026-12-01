package vn.motoshop.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

@Configuration(proxyBeanMethods = false)
// Tách phạm vi để hai Spring Data module không nhận nhầm repository.
@EnableJpaRepositories(basePackages = "vn.motoshop.repository")
@EnableMongoRepositories(basePackages = "vn.motoshop.mongo")
public class PersistenceConfig {}
