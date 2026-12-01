package com.smartkrishi.trade;

import com.smartkrishi.auth.CurrentUser;
import com.smartkrishi.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The logged-in user, read FRESH from the database (not from the token), so a user who was
 * suspended a minute ago cannot keep trading with an old token.
 */
@Component
public class Me {

    public record User(long id, String role, String status, String fullName, String phone, Long districtId) {

        public boolean isFarmer() {
            return "FARMER".equals(role);
        }

        public boolean isBuyer() {
            return "BUYER".equals(role);
        }

        public boolean isTransporter() {
            return "TRANSPORTER".equals(role);
        }

        /** Trading needs an ACTIVE (verified) account. */
        public User requireActive() {
            if (!"ACTIVE".equals(status)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_VERIFIED",
                        "Your account must be verified by the admin first");
            }
            return this;
        }
    }

    private final JdbcTemplate jdbc;

    public Me(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public User load() {
        long id = CurrentUser.id();
        return jdbc.query("SELECT id, role, status, full_name, phone, district_id FROM users WHERE id = ?",
                rs -> {
                    if (!rs.next()) {
                        throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Please log in again");
                    }
                    long d = rs.getLong("district_id");
                    return new User(rs.getLong("id"), rs.getString("role"), rs.getString("status"),
                            rs.getString("full_name"), rs.getString("phone"), rs.wasNull() ? null : d);
                }, id);
    }
}
