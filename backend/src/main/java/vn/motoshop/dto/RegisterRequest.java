package vn.motoshop.dto;

import jakarta.validation.constraints.*;

public record RegisterRequest(
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_]{3,50}") String username,
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Size(min = 8, max = 72) String password,
    @NotBlank @Size(max = 150) String fullName,
    @Size(max = 20) String phone,
    @Size(max = 500) String address) {}
