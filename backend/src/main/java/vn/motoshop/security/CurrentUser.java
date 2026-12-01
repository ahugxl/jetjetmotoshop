package vn.motoshop.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {
  public Long optionalId() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null && auth.getPrincipal() instanceof ShopPrincipal p ? p.getId() : null;
  }

  public Long id() {
    Long id = optionalId();
    if (id == null) throw new AuthenticationCredentialsNotFoundException("Vui lòng đăng nhập");
    return id;
  }
}
