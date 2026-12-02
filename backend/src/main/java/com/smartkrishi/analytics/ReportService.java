package com.smartkrishi.analytics;

import com.smartkrishi.trade.Me;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CSV reports. They contain only what the person is allowed to see, and no passwords or phone
 * numbers (data minimisation: a report file is easy to forward by mistake).
 */
@Service
public class ReportService {

    private static final int MAX_ROWS = 20_000;

    private final JdbcTemplate jdbc;
    private final Me me;

    public ReportService(JdbcTemplate jdbc, Me me) {
        this.jdbc = jdbc;
        this.me = me;
    }

    private static final String ORDERS = """
            SELECT o.id, o.created_at, o.status, c.name_en AS crop_en, c.name_kn AS crop_kn, l.variety,
                   l.quality_grade, o.quantity_quintal, o.price_per_quintal, o.total_amount,
                   f.full_name AS farmer, d.name_en AS district, b.full_name AS buyer, bp.business_name,
                   (SELECT MAX(t.fare) FROM transport_requests t
                     WHERE t.order_id = o.id AND t.status <> 'CANCELLED') AS transport_fare,
                   o.cancel_reason
            FROM orders o
            JOIN crop_listings l ON l.id = o.listing_id
            JOIN crops c ON c.id = o.crop_id
            JOIN districts d ON d.id = l.district_id
            JOIN users f ON f.id = o.farmer_id
            JOIN users b ON b.id = o.buyer_id
            LEFT JOIN buyer_profiles bp ON bp.user_id = o.buyer_id
            """;

    /** Admin: all orders in the period. */
    @Transactional(readOnly = true)
    public String allOrders(int days) {
        return orders(ORDERS + " WHERE o.created_at >= ? ORDER BY o.id DESC LIMIT " + MAX_ROWS,
                AnalyticsService.since(days));
    }

    /** Farmer or buyer: their own orders in the period. */
    @Transactional(readOnly = true)
    public String myOrders(int days) {
        Me.User user = me.load();
        String column = user.isFarmer() ? "o.farmer_id" : "o.buyer_id";
        return orders(ORDERS + " WHERE o.created_at >= ? AND " + column + " = ? ORDER BY o.id DESC LIMIT " + MAX_ROWS,
                AnalyticsService.since(days), user.id());
    }

    private String orders(String sql, Object... args) {
        Csv csv = new Csv().row("order_id", "created_at_utc", "status", "crop", "crop_kn", "variety", "grade",
                "quantity_quintal", "price_per_quintal_rs", "total_rs", "farmer", "farmer_district", "buyer",
                "buyer_business", "transport_fare_rs", "cancel_reason");
        jdbc.query(sql, rs -> {
            Timestamp t = rs.getTimestamp("created_at");
            csv.row(rs.getLong("id"), t.toInstant().toString(), rs.getString("status"), rs.getString("crop_en"),
                    rs.getString("crop_kn"), rs.getString("variety"), rs.getString("quality_grade"),
                    rs.getBigDecimal("quantity_quintal"), rs.getBigDecimal("price_per_quintal"),
                    rs.getBigDecimal("total_amount"), rs.getString("farmer"), rs.getString("district"),
                    rs.getString("buyer"), rs.getString("business_name"), rs.getBigDecimal("transport_fare"),
                    rs.getString("cancel_reason"));
        }, args);
        return csv.toString();
    }

    /** Admin: prices reported in the period, with their source and DEMO flag. */
    @Transactional(readOnly = true)
    public String prices(int days) {
        Csv csv = new Csv().row("price_date", "market_code", "market", "district", "crop_code", "crop", "variety",
                "min_price_rs", "max_price_rs", "modal_price_rs", "arrival_quintal", "source", "is_demo");
        jdbc.query("""
                SELECT p.price_date, m.code AS market_code, m.name_en AS market, d.name_en AS district,
                       c.code AS crop_code, c.name_en AS crop, v.name AS variety, p.min_price, p.max_price,
                       p.modal_price, p.arrival_quintal, s.code AS source, s.is_demo
                FROM daily_prices p
                JOIN markets m ON m.id = p.market_id
                JOIN districts d ON d.id = m.district_id
                JOIN crops c ON c.id = p.crop_id
                JOIN crop_varieties v ON v.id = p.variety_id
                JOIN price_sources s ON s.id = p.source_id
                WHERE p.price_date >= ?
                ORDER BY p.price_date DESC, m.code, c.code, v.name
                LIMIT
                """ + MAX_ROWS, rs -> {
            csv.row(rs.getDate("price_date").toLocalDate().toString(), rs.getString("market_code"),
                    rs.getString("market"), rs.getString("district"), rs.getString("crop_code"), rs.getString("crop"),
                    rs.getString("variety"), rs.getBigDecimal("min_price"), rs.getBigDecimal("max_price"),
                    rs.getBigDecimal("modal_price"), rs.getBigDecimal("arrival_quintal"), rs.getString("source"),
                    rs.getBoolean("is_demo") ? "YES" : "NO");
        }, Date.valueOf(LocalDate.now(AnalyticsService.INDIA).minusDays(days)));
        return csv.toString();
    }

    /** Admin: user list without phone numbers or password hashes. */
    @Transactional(readOnly = true)
    public String users() {
        Csv csv = new Csv().row("user_id", "role", "status", "name", "district", "registered_at_utc");
        jdbc.query("""
                SELECT u.id, u.role, u.status, u.full_name, d.name_en AS district, u.created_at
                FROM users u LEFT JOIN districts d ON d.id = u.district_id
                ORDER BY u.id
                LIMIT
                """ + MAX_ROWS, rs -> {
            csv.row(rs.getLong("id"), rs.getString("role"), rs.getString("status"), rs.getString("full_name"),
                    rs.getString("district"), rs.getTimestamp("created_at").toInstant().toString());
        });
        return csv.toString();
    }
}
