package vn.motoshop.security;

import vn.motoshop.entity.*;

import java.util.*;


import org.springframework.security.core.authority.SimpleGrantedAuthority;

public final class ShopPrincipal extends org.springframework.security.core.userdetails.User {
  private final Long id;
  private final java.time.Instant credentialsChangedAt;

  public ShopPrincipal(User user) {
    super(
        user.getUsername(),
        user.getPasswordHash(),
        user.isEnabled(),
        true,
        true,
        true,
        List.of(new SimpleGrantedAuthority(user.getRole())));
    this.id = user.getId();
    this.credentialsChangedAt = user.getCredentialsChangedAt();
  }

  public java.time.Instant getCredentialsChangedAt() {
    return credentialsChangedAt;
  }

  public Long getId() {
    return id;
  }
}
