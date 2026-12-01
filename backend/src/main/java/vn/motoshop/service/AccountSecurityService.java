package vn.motoshop.service;

import jakarta.persistence.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
@Transactional
public class AccountSecurityService {
  private final EntityManager db;
  private final PasswordEncoder encoder;
  private final CurrentUser current;

  public AccountSecurityService(
      EntityManager db,
      PasswordEncoder encoder,
      CurrentUser current) {
    this.db = db;
    this.encoder = encoder;
    this.current = current;
  }

  private void change(User u, String password) {
    if (password == null
        || password.length() < 8
        || password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw ApiException.conflict("Mật khẩu cần ít nhất 8 ký tự và tối đa 72 byte");
    if (encoder.matches(password, u.getPasswordHash()))
      throw ApiException.conflict("Mật khẩu mới phải khác mật khẩu cũ");
    u.setPasswordHash(encoder.encode(password));
    u.setCredentialsChangedAt(Instant.now());
    db.createQuery(
            "update RefreshToken t set t.revokedAt=:now where t.user.id=:id and t.revokedAt is"
                + " null")
        .setParameter("now", Instant.now())
        .setParameter("id", u.getId())
        .executeUpdate();

  }

  @PreAuthorize("isAuthenticated()")
  public void changePassword(String old, String next) {
    User u = db.find(User.class, current.id(), LockModeType.PESSIMISTIC_WRITE);
    if (!encoder.matches(old, u.getPasswordHash()))
      throw ApiException.conflict("Mật khẩu hiện tại không đúng");
    change(u, next);
  }

}
