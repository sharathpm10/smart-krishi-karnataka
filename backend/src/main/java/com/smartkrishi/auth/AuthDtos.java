package com.smartkrishi.auth;

import com.smartkrishi.user.Role;
import com.smartkrishi.user.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Request and response shapes for /api/auth.
 * Validation messages are CODES (e.g. PHONE_INVALID); the frontend translates them.
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "REQUIRED") @Size(min = 2, max = 100, message = "NAME_LENGTH")
            String fullName,

            @NotBlank(message = "REQUIRED") @Pattern(regexp = "^[6-9][0-9]{9}$", message = "PHONE_INVALID")
            String phone,

            @Email(message = "EMAIL_INVALID") @Size(max = 150, message = "EMAIL_INVALID")
            String email,

            @NotBlank(message = "REQUIRED")
            @Size(min = 8, max = 72, message = "PASSWORD_LENGTH")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).+$", message = "PASSWORD_WEAK")
            String password,

            @NotNull(message = "REQUIRED")
            Role role,

            @NotNull(message = "REQUIRED")
            Long districtId,

            @Pattern(regexp = "^(en|kn)$", message = "LANGUAGE_INVALID")
            String preferredLanguage,

            // Farmer
            @Size(max = 100, message = "TOO_LONG") String village,
            @Size(max = 100, message = "TOO_LONG") String taluk,

            // Buyer / trader
            @Size(max = 150, message = "TOO_LONG") String businessName,
            @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "GST_INVALID")
            String gstNumber,
            @Size(max = 50, message = "TOO_LONG") String apmcLicenseNumber,

            // Transport provider
            @Size(max = 20, message = "TOO_LONG") String drivingLicenseNumber) {
    }

    public record LoginRequest(
            @NotBlank(message = "REQUIRED") @Pattern(regexp = "^[6-9][0-9]{9}$", message = "PHONE_INVALID")
            String phone,
            @NotBlank(message = "REQUIRED")
            String password) {
    }

    public record UserDto(
            Long id,
            String fullName,
            String phone,
            String email,
            Role role,
            UserStatus status,
            String statusNote,
            String preferredLanguage,
            Long districtId,
            String districtNameEn,
            String districtNameKn,
            Instant createdAt,
            Instant lastLoginAt) {
    }

    public record AuthResponse(String token, Instant expiresAt, UserDto user) {
    }
}
