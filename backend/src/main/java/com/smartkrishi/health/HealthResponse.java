package com.smartkrishi.health;

import java.time.Instant;

/** JSON returned by GET /api/health. */
public record HealthResponse(
        String status,          // "UP" if the backend itself is running
        String service,
        String version,
        Instant timestamp,
        ComponentStatus database,
        ComponentStatus mlService) {

    /** Status of one dependency, e.g. MySQL or the ML service. */
    public record ComponentStatus(String status, String detail) {
        public static ComponentStatus up(String detail) {
            return new ComponentStatus("UP", detail);
        }

        public static ComponentStatus down(String detail) {
            return new ComponentStatus("DOWN", detail);
        }
    }
}
