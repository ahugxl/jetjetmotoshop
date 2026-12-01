package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.dto.TokenResponse;
import vn.motoshop.dto.UserDto;
import vn.motoshop.entity.RefreshToken;
import vn.motoshop.exception.ApiException;
import vn.motoshop.repository.RefreshTokenRepository;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.security.JwtService;

@Service
public class RefreshTokenService {
  private final RefreshTokenRepository tokens;
  private final UserRepository users;
  private final JwtService jwt;
  private final Duration ttl;
  private final SecureRandom random = new SecureRandom();

  public RefreshTokenService(
      RefreshTokenRepository tokens,
      UserRepository users,
      JwtService jwt,
      @Value("${app.security.refresh-ttl}") Duration ttl) {
    this.tokens = tokens;
    this.users = users;
    this.jwt = jwt;
    this.ttl = ttl;
  }

  public record Session(TokenResponse response, String refreshToken) {}

  @Transactional
  public Session issue(Long userId) {
    return create(
        users
            .findById(userId)
            .filter(User::isEnabled)
            .orElseThrow(RefreshTokenService::unauthorized));
  }

  private Session create(User user) {
    byte[] bytes = new byte[48];
    random.nextBytes(bytes);
    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    RefreshToken token = new RefreshToken();
    token.setUser(user);
    token.setTokenHash(hash(raw));
    token.setCreatedAt(Instant.now());
    token.setExpiresAt(token.getCreatedAt().plus(ttl));
    tokens.save(token);
    return new Session(
        new TokenResponse(
            jwt.issue(user.getId(), user.getCredentialsChangedAt()),
            "Bearer",
            jwt.expiresIn(),
            UserDto.from(user)),
        raw);
  }

  @Transactional
  public Session rotate(String raw) {
    String hash = hashChecked(raw);
    Long owner = tokens.userIdForToken(hash).orElseThrow(RefreshTokenService::unauthorized);
    users.lockById(owner).orElseThrow(RefreshTokenService::unauthorized);
    RefreshToken token = tokens.lockByHash(hash).orElseThrow(RefreshTokenService::unauthorized);
    if (token.getRevokedAt() != null || !token.getExpiresAt().isAfter(Instant.now()))
      throw unauthorized();
    User user =
        users
            .findById(token.getUser().getId())
            .filter(User::isEnabled)
            .orElseThrow(RefreshTokenService::unauthorized);
    // Khóa token cũ cho tới commit: hai refresh đồng thời chỉ một lần được tiêu thụ.
    token.setRevokedAt(Instant.now());
    tokens.save(token);
    return create(user);
  }

  @Transactional
  public void revoke(String raw) {
    if (raw == null) return;
    if (!raw.matches("[A-Za-z0-9_-]{64}")) return;
    tokens
        .lockByHash(hash(raw))
        .ifPresent(
            t -> {
              if (t.getRevokedAt() == null) t.setRevokedAt(Instant.now());
            });
  }

  private String hashChecked(String raw) {
    if (raw == null || !raw.matches("[A-Za-z0-9_-]{64}")) throw unauthorized();
    return hash(raw);
  }

  public static String hash(String raw) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static ApiException unauthorized() {
    return new ApiException(HttpStatus.UNAUTHORIZED, "Phiên làm mới không hợp lệ hoặc đã hết hạn");
  }
}
