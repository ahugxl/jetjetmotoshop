package vn.motoshop.security;

import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import vn.motoshop.repository.UserRepository;

@Service
public class CustomUserDetailsService implements UserDetailsService {
  private final UserRepository users;

  public CustomUserDetailsService(UserRepository users) {
    this.users = users;
  }

  @Override
  public ShopPrincipal loadUserByUsername(String username) {
    return new ShopPrincipal(
        users
            .findByUsernameIgnoreCase(username)
            .orElseThrow(() -> new UsernameNotFoundException("Thông tin đăng nhập không hợp lệ")));
  }

  public ShopPrincipal loadById(Long id) {
    return new ShopPrincipal(
        users
            .findById(id)
            .orElseThrow(() -> new UsernameNotFoundException("Thông tin đăng nhập không hợp lệ")));
  }
}
