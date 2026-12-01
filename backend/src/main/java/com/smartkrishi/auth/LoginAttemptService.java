package com.smartkrishi.auth;

import com.smartkrishi.config.SecurityProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Simple brute-force protection: after N wrong passwords for a phone number,
 * that phone is blocked from logging in for M minutes.
 * Kept in memory (it resets if the backend restarts). Good enough for Phase 2;
 * a shared store such as Redis would be used with several servers.
 */
@Service
public class LoginAttemptService {

    private record Attempts(int failures, Instant blockedUntil) {
    }

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final SecurityProperties props;

    public LoginAttemptService(SecurityProperties props) {
        this.props = props;
    }

    public boolean isBlocked(String phone) {
        Attempts a = attempts.get(phone);
        if (a == null || a.blockedUntil() == null) {
            return false;
        }
        if (Instant.now().isAfter(a.blockedUntil())) {
            attempts.remove(phone);
            return false;
        }
        return true;
    }

    public void recordFailure(String phone) {
        attempts.compute(phone, (key, old) -> {
            int failures = (old == null ? 0 : old.failures()) + 1;
            Instant blockedUntil = failures >= props.maxLoginAttempts()
                    ? Instant.now().plus(Duration.ofMinutes(props.loginBlockMinutes()))
                    : null;
            return new Attempts(failures, blockedUntil);
        });
    }

    public void recordSuccess(String phone) {
        attempts.remove(phone);
    }
}
