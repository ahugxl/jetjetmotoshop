package vn.motoshop.security;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.service.DemoUserSeeder;

class DemoUserSeederTest {
  private ApplicationContextRunner context(String profile) {
    return new ApplicationContextRunner()
        .withInitializer(c -> c.getEnvironment().setActiveProfiles(profile))
        .withUserConfiguration(DemoUserSeeder.class)
        .withBean(UserRepository.class, () -> mock(UserRepository.class))
        .withBean(
            org.springframework.security.crypto.password.PasswordEncoder.class,
            BCryptPasswordEncoder::new);
  }

  @Test
  void noFlagMeansNoSeeder() {
    context("dev").run(c -> assertThat(c).doesNotHaveBean(DemoUserSeeder.class));
  }

  @Test
  void productionNeverSeedsEvenIfFlagIsTrue() {
    context("prod")
        .withPropertyValues("app.security.seed-demo-users=true")
        .run(c -> assertThat(c).doesNotHaveBean(DemoUserSeeder.class));
  }

  @Test
  void enablingWithoutPasswordFailsClosed() {
    context("dev")
        .withPropertyValues("app.security.seed-demo-users=true")
        .run(c -> assertThat(c).hasFailed());
  }
}
