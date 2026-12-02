package com.smartkrishi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under "app.security" in application.yml (values come from .env).
 *
 * @param jwtSecret          secret used to sign login tokens; at least 32 characters, never committed
 * @param jwtExpiryMinutes   how long a login token stays valid
 * @param maxLoginAttempts   failed logins allowed before a temporary block
 * @param loginBlockMinutes  how long that block lasts
 * @param maxLoginAttemptsPerIp failed logins from one network address (any phones) before a temporary block
 * @param adminPhone         phone of the first admin account (created at startup if missing)
 * @param adminPassword      password of the first admin account
 * @param adminName          display name of the first admin account
 */
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(
        String jwtSecret,
        int jwtExpiryMinutes,
        int maxLoginAttempts,
        int loginBlockMinutes,
        int maxLoginAttemptsPerIp,
        String adminPhone,
        String adminPassword,
        String adminName) {
}
