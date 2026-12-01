package vn.motoshop.service;

import vn.motoshop.entity.*;

import org.springframework.data.domain.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.UserDto;
import vn.motoshop.entity.UserRole;
import vn.motoshop.exception.ApiException;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.security.ShopPrincipal;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class UserAdminService {
  private final UserRepository users;

  public UserAdminService(UserRepository users) {
    this.users = users;
  }

  public PageResponse<UserDto> list(int page, int size) {
    return PageResponse.of(
        users.findAll(PageRequest.of(page, size, Sort.by("id"))).map(UserDto::from));
  }

  private boolean self(Long id) {
    return ((ShopPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal())
        .getId()
        .equals(id);
  }

  @Transactional
  public UserDto enabled(Long id, boolean enabled) {
    if (self(id) && !enabled) throw ApiException.conflict("Bạn không thể tự khóa tài khoản");
    User user = users.lockById(id).orElseThrow(ApiException::notFound);
    user.setEnabled(enabled);
    return UserDto.from(user);
  }

  @Transactional
  public UserDto role(Long id, UserRole role) {
    if (self(id) && role != UserRole.ROLE_ADMIN)
      throw ApiException.conflict("Bạn không thể tự hạ quyền quản trị");
    User user = users.lockById(id).orElseThrow(ApiException::notFound);
    user.setRole(role.name());
    return UserDto.from(user);
  }
}
