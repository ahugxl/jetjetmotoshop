package vn.motoshop.dto;

import vn.motoshop.entity.*;


public record UserDto(
    Long id,
    String username,
    String email,
    String fullName,
    String phone,
    String address,
    String role,
    boolean enabled) {
  public static UserDto from(User u) {
    return new UserDto(
        u.getId(),
        u.getUsername(),
        u.getEmail(),
        u.getFullName(),
        u.getPhone(),
        u.getAddress(),
        u.getRole(),
        u.isEnabled());
  }
}
