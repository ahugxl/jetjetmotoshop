package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.util.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.repository.UserRepository;

@Component
@org.springframework.core.annotation.Order(10)
@Profile("dev")
@ConditionalOnProperty(name = "app.security.seed-demo-users", havingValue = "true")
public class DemoUserSeeder implements ApplicationRunner {
  private final UserRepository users;
  private final PasswordEncoder encoder;
  private final String password;

  public DemoUserSeeder(
      UserRepository users,
      PasswordEncoder encoder,
      @Value("${app.security.demo-users-password:}") String password) {
    if (password.isBlank()
        || password.length() < 8
        || password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new IllegalArgumentException(
          "DEMO_USERS_PASSWORD phải có ít nhất 8 ký tự và tối đa 72 byte khi bật seed");
    this.users = users;
    this.encoder = encoder;
    this.password = password;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    for (String name : List.of("admin1", "seller1", "customer1", "customer2", "locked")) {
      if (users.existsByUsernameIgnoreCase(name)) continue;
      User user = new User();
      user.setUsername(name);
      user.setEmail(name + "@motoshop.example");
      user.setFullName("Tài khoản demo " + name);
      user.setPasswordHash(encoder.encode(password));
      user.setRole(
          name.equals("admin1") || name.equals("seller1") ? "ROLE_ADMIN" : "ROLE_CUSTOMER");
      user.setEnabled(!name.equals("locked"));
      user.setCreatedAt(Instant.now());
      users.save(user);
    }
  }
}
