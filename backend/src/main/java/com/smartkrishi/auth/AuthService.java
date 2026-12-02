package com.smartkrishi.auth;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.auth.AuthDtos.AuthResponse;
import com.smartkrishi.auth.AuthDtos.LoginRequest;
import com.smartkrishi.auth.AuthDtos.RegisterRequest;
import com.smartkrishi.auth.AuthDtos.UserDto;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.district.District;
import com.smartkrishi.district.DistrictRepository;
import com.smartkrishi.user.BuyerProfile;
import com.smartkrishi.user.FarmerProfile;
import com.smartkrishi.user.BuyerProfileRepository;
import com.smartkrishi.user.FarmerProfileRepository;
import com.smartkrishi.user.TransportProfileRepository;
import com.smartkrishi.user.Role;
import com.smartkrishi.user.TransportProfile;
import com.smartkrishi.user.User;
import com.smartkrishi.user.UserRepository;
import com.smartkrishi.user.UserStatus;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    /** A real BCrypt hash of a random value, so a wrong phone takes as long to check as a wrong password. */
    private final String dummyHash;

    private final UserRepository users;
    private final DistrictRepository districts;
    private final FarmerProfileRepository farmerProfiles;
    private final BuyerProfileRepository buyerProfiles;
    private final TransportProfileRepository transportProfiles;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttempts;
    private final AuditService audit;

    public AuthService(UserRepository users, DistrictRepository districts, FarmerProfileRepository farmerProfiles,
                       BuyerProfileRepository buyerProfiles, TransportProfileRepository transportProfiles,
                       PasswordEncoder passwordEncoder, JwtService jwtService, LoginAttemptService loginAttempts,
                       AuditService audit) {
        this.users = users;
        this.districts = districts;
        this.farmerProfiles = farmerProfiles;
        this.buyerProfiles = buyerProfiles;
        this.transportProfiles = transportProfiles;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginAttempts = loginAttempts;
        this.audit = audit;
        this.dummyHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse register(RegisterRequest req, HttpServletRequest http) {
        if (req.role() == Role.ADMIN) {
            // Admins are never self-registered: the first admin comes from .env, others are created by an admin.
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", "Admin accounts cannot be self-registered");
        }
        String email = blankToNull(req.email());
        if (users.existsByPhone(req.phone())) {
            throw new ApiException(HttpStatus.CONFLICT, "PHONE_ALREADY_REGISTERED", "This phone number is already registered");
        }
        if (email != null && users.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED", "This email is already registered");
        }
        District district = districts.findById(req.districtId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "DISTRICT_INVALID", "Unknown district"));
        validateRoleFields(req);

        // Farmers can start immediately. Buyers and transporters must be verified by an admin first.
        UserStatus status = req.role() == Role.FARMER ? UserStatus.ACTIVE : UserStatus.PENDING_VERIFICATION;
        String language = req.preferredLanguage() == null ? "kn" : req.preferredLanguage();

        User user = users.save(new User(req.fullName().trim(), req.phone(), email,
                passwordEncoder.encode(req.password()), req.role(), status, language, district));

        switch (req.role()) {
            case FARMER -> farmerProfiles.save(new FarmerProfile(user.getId(), req.village().trim(), blankToNull(req.taluk())));
            case BUYER -> buyerProfiles.save(new BuyerProfile(user.getId(), req.businessName().trim(),
                    upperOrNull(req.gstNumber()), blankToNull(req.apmcLicenseNumber())));
            case TRANSPORTER -> transportProfiles.save(new TransportProfile(user.getId(),
                    req.drivingLicenseNumber().trim().toUpperCase(Locale.ROOT)));
            default -> throw new IllegalStateException("Unexpected role");
        }

        audit.log(user.getId(), AuditService.REGISTER, "USER", user.getId(), "role=" + user.getRole(), http);
        return issueFor(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest req, HttpServletRequest http) {
        String phone = req.phone();
        String ip = http == null ? null : http.getRemoteAddr();
        if (loginAttempts.isBlocked(phone) || loginAttempts.isIpBlocked(ip)) {
            audit.logEvenIfActionFails(null, AuditService.LOGIN_BLOCKED, "PHONE", null, "phone=" + mask(phone), http);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Too many failed attempts. Please wait and try again.");
        }
        User user = users.findByPhone(phone).orElse(null);
        // Always run BCrypt, even for unknown phones, so response time does not reveal which phones exist.
        boolean passwordOk = passwordEncoder.matches(req.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !passwordOk) {
            loginAttempts.recordFailure(phone);
            loginAttempts.recordIpFailure(ip);
            audit.logEvenIfActionFails(user == null ? null : user.getId(), AuditService.LOGIN_FAILED, "PHONE", null, "phone=" + mask(phone), http);
            // Same message for "no such user" and "wrong password", so attackers cannot discover phone numbers.
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Phone number or password is incorrect");
        }
        if (!user.getStatus().canLogIn()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_" + user.getStatus().name(),
                    "This account cannot log in (" + user.getStatus() + ")");
        }
        loginAttempts.recordSuccess(phone);
        user.recordLogin();
        audit.log(user.getId(), AuditService.LOGIN_SUCCESS, "USER", user.getId(), null, http);
        return issueFor(user);
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Please log in again"));
        if (!user.getStatus().canLogIn()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_" + user.getStatus().name(), "This account is blocked");
        }
        return UserMapper.toDto(user);
    }

    private AuthResponse issueFor(User user) {
        JwtService.IssuedToken token = jwtService.issue(user);
        return new AuthResponse(token.value(), token.expiresAt(), UserMapper.toDto(user));
    }

    private void validateRoleFields(RegisterRequest req) {
        switch (req.role()) {
            case FARMER -> require(req.village(), "village");
            case BUYER -> require(req.businessName(), "businessName");
            case TRANSPORTER -> {
                require(req.drivingLicenseNumber(), "drivingLicenseNumber");
                if (!req.drivingLicenseNumber().trim().matches("^[A-Za-z]{2}[0-9 -]{11,16}$")) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "LICENSE_INVALID", "Driving licence number looks invalid");
                }
            }
            default -> { }
        }
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_" + field.toUpperCase(Locale.ROOT),
                    field + " is required for this role");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String upperOrNull(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase(Locale.ROOT);
    }

    /** 98xxxxxx21: we never write full phone numbers into failure logs. */
    static String mask(String phone) {
        return phone.length() < 4 ? "****" : phone.substring(0, 2) + "xxxxxx" + phone.substring(phone.length() - 2);
    }
}
