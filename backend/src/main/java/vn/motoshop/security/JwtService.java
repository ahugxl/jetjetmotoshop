package vn.motoshop.security;

import java.time.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
  private final JwtEncoder encoder;
  private final NimbusJwtDecoder decoder;
  private final String issuer;
  private final Duration ttl;

  public JwtService(
      @Value("${app.security.jwt-secret}") String secret,
      @Value("${app.security.jwt-issuer}") String issuer,
      @Value("${app.security.access-ttl}") Duration ttl) {
    byte[] bytes = Base64.getDecoder().decode(secret);
    if (bytes.length < 32)
      throw new IllegalArgumentException(
          "JWT_SECRET phải là Base64 của ít nhất 32 byte ngẫu nhiên");
    this.issuer = issuer;
    this.ttl = ttl;
    SecretKeySpec key = new SecretKeySpec(bytes, "HmacSHA256");
    encoder = NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
    decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<Jwt>(
            new JwtTimestampValidator(Duration.ZERO),
            new JwtIssuerValidator(issuer),
            new JwtClaimValidator<List<String>>(
                "aud", a -> a != null && a.contains("motoshop-api")),
            new JwtClaimValidator<Instant>("exp", Objects::nonNull)));
  }

  public String issue(Long userId) {
    return issue(userId, null);
  }

  public String issue(Long userId, Instant changedAt) {
    Instant now = Instant.now();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(userId.toString())
            .claim("cv", changedAt == null ? 0L : changedAt.toEpochMilli())
            .audience(List.of("motoshop-api"))
            .issuedAt(now)
            .expiresAt(now.plus(ttl))
            .id(UUID.randomUUID().toString())
            .build();
    return encoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }

  public boolean credentialsValid(String token, Instant changedAt) {
    Number stamp = decoder.decode(token).getClaim("cv");
    return (stamp == null ? 0L : stamp.longValue())
        == (changedAt == null ? 0L : changedAt.toEpochMilli());
  }

  public Instant issuedAt(String token) {
    return decoder.decode(token).getIssuedAt();
  }

  public Long userId(String token) {
    Jwt jwt = decoder.decode(token);
    try {
      return Long.valueOf(jwt.getSubject());
    } catch (RuntimeException ex) {
      throw new BadJwtException("JWT không hợp lệ");
    }
  }

  public long expiresIn() {
    return ttl.toSeconds();
  }
}
