package vn.motoshop.security;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import vn.motoshop.dto.ProfileForm;
import vn.motoshop.dto.UserDto;
import vn.motoshop.entity.User;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.service.AuthService;

class ProfileUpdateTest {
  @Test
  void updatesOnlyPrincipalProfileAndPreservesPrivilegeFields() {
    UserRepository users = mock(UserRepository.class);
    User user = new User();
    user.setId(42L);
    user.setUsername("profile_test");
    user.setPasswordHash("hash");
    user.setEmail("profile@example.test");
    user.setFullName("Old");
    user.setRole("ROLE_CUSTOMER");
    user.setEnabled(true);
    when(users.findById(42L)).thenReturn(Optional.of(user));
    when(users.saveAndFlush(user)).thenReturn(user);
    AuthService service = new AuthService(users, null, null, null, null);
    UserDto dto =
        service.updateProfile(
            new ShopPrincipal(user),
            new ProfileForm(" New Name ", "0900000000", "Test address"));
    assertThat(dto.id()).isEqualTo(42L);
    assertThat(dto.fullName()).isEqualTo("New Name");
    assertThat(dto.role()).isEqualTo("ROLE_CUSTOMER");
    assertThat(dto.enabled()).isTrue();
    assertThat(user.getPasswordHash()).isEqualTo("hash");
    assertThat(dto.email()).isEqualTo("profile@example.test");
    verify(users).findById(42L);
  }

  @Test
  void profileApiRequiresAuthentication() {
    MockHttpServletRequest request =
        new org.springframework.mock.web.MockHttpServletRequest("PATCH", "/api/me");
    assertThat(new ApiAccessPolicy().match(request)).get()
        .extracting(ApiAccessPolicy.Rule::access)
        .isEqualTo(ApiAccessPolicy.Access.AUTHENTICATED);
  }
}
