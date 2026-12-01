package com.smartkrishi.common;

import java.util.List;

/**
 * Every error the API returns has this shape.
 * "code" is a stable machine-readable key (e.g. PHONE_ALREADY_REGISTERED) that the
 * frontend translates into Kannada or English. "message" is English, for developers.
 */
public record ApiError(String code, String message, List<FieldError> fieldErrors) {

    public record FieldError(String field, String code) {
    }

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, List.of());
    }
}
