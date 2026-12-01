package vn.motoshop.dto;

import java.util.*;

import jakarta.validation.constraints.*;

public record LoginRequest(
    @NotBlank @Size(max = 50) String username,
    @NotBlank @Size(max = 72) String password,
    UUID anonymousId) {}
