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
    private final Map<String, Attempts> ipAttempts = new ConcurrentHashMap<>();
    private final SecurityProperties props;

    public LoginAttemptService(SecurityProperties props) {
        this.props = props;
    }

    public boolean isBlocked(String phone) {
        return isBlocked(phone, attempts);
    }

    /**
     * Second layer: one network address trying many DIFFERENT phone numbers ("password spraying")
     * is blocked after {@code maxLoginAttemptsPerIp} failures. Behind a proxy every user shares the
     * proxy's address, so this limit is set much higher than the per-phone one.
     */
    public boolean isIpBlocked(String ip) {
        return ip != null && isBlocked(ip, ipAttempts);
    }

    public void recordIpFailure(String ip) {
        if (ip != null) {
            record(ip, ipAttempts, props.maxLoginAttemptsPerIp());
        }
    }

    private static boolean isBlocked(String key, Map<String, Attempts> attempts) {
        Attempts a = attempts.get(key);
        if (a == null || a.blockedUntil() == null) {
            return false;
        }
        if (Instant.now().isAfter(a.blockedUntil())) {
            attempts.remove(key);
            return false;
        }
        return true;
    }

    public void recordFailure(String phone) {
        record(phone, attempts, props.maxLoginAttempts());
    }

    private void record(String k, Map<String, Attempts> map, int max) {
        map.compute(k, (key, old) -> {
            int failures = (old == null ? 0 : old.failures()) + 1;
            Instant blockedUntil = failures >= max
                    ? Instant.now().plus(Duration.ofMinutes(props.loginBlockMinutes()))
                    : null;
            return new Attempts(failures, blockedUntil);
        });
    }

    public void recordSuccess(String phone) {
        attempts.remove(phone);
    }
}
