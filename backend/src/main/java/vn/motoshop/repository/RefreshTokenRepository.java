package vn.motoshop.repository;

import java.util.*;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import vn.motoshop.entity.RefreshToken;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
  @Query("select r.user.id from RefreshToken r where r.tokenHash=:hash")
  Optional<Long> userIdForToken(@Param("hash") String hash);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from RefreshToken r where r.tokenHash=:hash")
  Optional<RefreshToken> lockByHash(@Param("hash") String hash);
}
