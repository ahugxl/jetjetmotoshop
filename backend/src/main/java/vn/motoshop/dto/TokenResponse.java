package vn.motoshop.dto;

public record TokenResponse(String accessToken, String tokenType, long expiresIn, UserDto user) {}
