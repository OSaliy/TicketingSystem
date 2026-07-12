package com.ticketing.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record SignupRequest(
            @NotBlank @Size(max = 320) String email,
            @NotBlank @Size(min = 8, max = 200) String password,
            @NotBlank @Size(max = 100) String displayName) {
    }

    public record LoginRequest(
            @NotBlank String email,
            @NotBlank String password) {
    }

    public record ResendRequest(
            @NotBlank @Size(max = 320) String email) {
    }

    public record UserResponse(String email, String displayName, String role) {
    }

    public record MessageResponse(String message) {
    }
}
