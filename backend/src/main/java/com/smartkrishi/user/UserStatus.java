package com.smartkrishi.user;

/**
 * ACTIVE               - can use all features of their role
 * PENDING_VERIFICATION - registered, waiting for an admin to verify (buyers and transporters)
 * SUSPENDED            - blocked by an admin; cannot log in
 * REJECTED             - verification refused by an admin; cannot log in
 */
public enum UserStatus {
    ACTIVE,
    PENDING_VERIFICATION,
    SUSPENDED,
    REJECTED;

    public boolean canLogIn() {
        return this == ACTIVE || this == PENDING_VERIFICATION;
    }
}
