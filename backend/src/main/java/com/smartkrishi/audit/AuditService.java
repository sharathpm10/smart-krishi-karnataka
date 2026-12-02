package com.smartkrishi.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records security-relevant events (registration, login, admin actions). */
@Service
public class AuditService {

    public static final String REGISTER = "REGISTER";
    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String LOGIN_BLOCKED = "LOGIN_BLOCKED";
    public static final String USER_STATUS_CHANGED = "USER_STATUS_CHANGED";
    public static final String ADMIN_CREATED = "ADMIN_CREATED";
    public static final String PRICES_IMPORTED = "PRICES_IMPORTED";
    public static final String PRICE_IMPORT_UNDONE = "PRICE_IMPORT_UNDONE";
    public static final String PRICE_FEED_RUN = "PRICE_FEED_RUN";
    public static final String PRICE_FEED_ALIAS_ADDED = "PRICE_FEED_ALIAS_ADDED";
    public static final String PRICE_FEED_ALIAS_REMOVED = "PRICE_FEED_ALIAS_REMOVED";
    public static final String MARKET_LOCATION_CHANGED = "MARKET_LOCATION_CHANGED";
    public static final String LISTING_CREATED = "LISTING_CREATED";
    public static final String LISTING_WITHDRAWN = "LISTING_WITHDRAWN";
    public static final String OFFER_MADE = "OFFER_MADE";
    public static final String OFFER_COUNTERED = "OFFER_COUNTERED";
    public static final String OFFER_ACCEPTED = "OFFER_ACCEPTED";
    public static final String OFFER_REJECTED = "OFFER_REJECTED";
    public static final String OFFER_WITHDRAWN = "OFFER_WITHDRAWN";
    public static final String ORDER_CANCELLED = "ORDER_CANCELLED";
    public static final String ORDER_DELIVERED = "ORDER_DELIVERED";
    public static final String VEHICLE_ADDED = "VEHICLE_ADDED";
    public static final String TRANSPORT_REQUESTED = "TRANSPORT_REQUESTED";
    public static final String TRANSPORT_CANCELLED = "TRANSPORT_CANCELLED";
    public static final String TRANSPORT_ACCEPTED = "TRANSPORT_ACCEPTED";
    public static final String TRANSPORT_STATUS_CHANGED = "TRANSPORT_STATUS_CHANGED";

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    /** Saved together with the action: if the action is rolled back, so is this row. */
    @Transactional
    public void log(Long userId, String action, String targetType, Long targetId, String details, HttpServletRequest request) {
        save(userId, action, targetType, targetId, details, request);
    }

    /**
     * Saved in its OWN transaction, so the row is kept even when the surrounding action fails
     * (used for failed and blocked logins, which end with an error).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logEvenIfActionFails(Long userId, String action, String targetType, Long targetId, String details,
                                     HttpServletRequest request) {
        save(userId, action, targetType, targetId, details, request);
    }

    private void save(Long userId, String action, String targetType, Long targetId, String details, HttpServletRequest request) {
        String ip = request == null ? null : request.getRemoteAddr();
        String safeDetails = details == null ? null : details.substring(0, Math.min(details.length(), 500));
        repository.save(new AuditLog(userId, action, targetType, targetId, safeDetails, ip));
    }
}
