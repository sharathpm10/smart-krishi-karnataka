package com.smartkrishi.analytics;

import com.smartkrishi.trade.Me;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Counts and sums over the app's own records. Nothing here is estimated except the
 * "market average" comparison, which is labelled with the price source it used.
 */
@Service
public class AnalyticsService {

    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    /** One crop's deals, with the average price paid and the market average around the deal days. */
    public record CropDeals(String cropNameEn, String cropNameKn, long orders, BigDecimal quantity, BigDecimal value,
                            BigDecimal avgPrice, BigDecimal marketAvgPrice, String marketPriceBasis,
                            BigDecimal diffPercent) {
    }

    public record DayPoint(String date, long orders, BigDecimal value) {
    }

    private final JdbcTemplate jdbc;
    private final Me me;

    public AnalyticsService(JdbcTemplate jdbc, Me me) {
        this.jdbc = jdbc;
        this.me = me;
    }

    // ================================================================ admin

    @Transactional(readOnly = true)
    public Map<String, Object> admin(int days) {
        Timestamp since = since(days);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);

        Map<String, Object> users = new LinkedHashMap<>();
        Map<String, Long> byRole = new TreeMap<>();
        jdbc.query("SELECT role, COUNT(*) AS n FROM users GROUP BY role",
                rs -> { byRole.put(rs.getString("role"), rs.getLong("n")); });
        users.put("byRole", byRole);
        users.put("pending", count("SELECT COUNT(*) FROM users WHERE status = 'PENDING_VERIFICATION'"));
        users.put("suspended", count("SELECT COUNT(*) FROM users WHERE status = 'SUSPENDED'"));
        users.put("newInPeriod", count("SELECT COUNT(*) FROM users WHERE created_at >= ?", since));
        out.put("users", users);

        Map<String, Object> trade = new LinkedHashMap<>();
        trade.put("listingsOpen", count("SELECT COUNT(*) FROM crop_listings WHERE status = 'OPEN'"));
        trade.put("listingsInPeriod", count("SELECT COUNT(*) FROM crop_listings WHERE created_at >= ?", since));
        trade.put("offersInPeriod", count("SELECT COUNT(*) FROM offers WHERE created_at >= ?", since));
        long accepted = count("SELECT COUNT(*) FROM offers WHERE created_at >= ? AND status = 'ACCEPTED'", since);
        long decided = count("""
                SELECT COUNT(*) FROM offers WHERE created_at >= ? AND status IN ('ACCEPTED', 'REJECTED', 'WITHDRAWN')
                """, since);
        trade.put("offersAccepted", accepted);
        trade.put("offersDecided", decided);
        trade.put("acceptRatePercent", decided == 0 ? null : percent(accepted, decided));
        Double moves = jdbc.queryForObject("""
                SELECT AVG(n) FROM (
                    SELECT COUNT(*) AS n FROM offer_events e JOIN offers o ON o.id = e.offer_id
                    WHERE o.status = 'ACCEPTED' AND o.created_at >= ? GROUP BY e.offer_id) t
                """, Double.class, since);
        trade.put("avgStepsToDeal", moves == null ? null : BigDecimal.valueOf(moves).setScale(1, RoundingMode.HALF_UP));
        out.put("trade", trade);

        out.put("orders", orderTotals(null, null, since));
        out.put("byCrop", byCrop(null, null, since));
        out.put("daily", daily(null, null, days));

        Map<String, Object> transport = new LinkedHashMap<>();
        Map<String, Long> byStatus = new TreeMap<>();
        jdbc.query("SELECT status, COUNT(*) AS n FROM transport_requests WHERE created_at >= ? GROUP BY status",
                rs -> { byStatus.put(rs.getString("status"), rs.getLong("n")); }, since);
        transport.put("byStatus", byStatus);
        transport.put("fareTotal", money(jdbc.queryForObject("""
                SELECT COALESCE(SUM(fare), 0) FROM transport_requests WHERE created_at >= ? AND status <> 'CANCELLED'
                """, BigDecimal.class, since)));
        transport.put("distanceTotalKm", jdbc.queryForObject("""
                SELECT COALESCE(SUM(distance_km * trips), 0) FROM transport_requests
                WHERE created_at >= ? AND status <> 'CANCELLED'
                """, BigDecimal.class, since));
        out.put("transport", transport);

        Map<String, Object> prices = new LinkedHashMap<>();
        LocalDate fromDay = LocalDate.now(INDIA).minusDays(days);
        prices.put("realRows", count("""
                SELECT COUNT(*) FROM daily_prices p JOIN price_sources s ON s.id = p.source_id
                WHERE s.is_demo = FALSE AND p.price_date >= ?
                """, Date.valueOf(fromDay)));
        prices.put("demoRows", count("""
                SELECT COUNT(*) FROM daily_prices p JOIN price_sources s ON s.id = p.source_id
                WHERE s.is_demo = TRUE AND p.price_date >= ?
                """, Date.valueOf(fromDay)));
        prices.put("latestRealDate", dateOrNull(jdbc.queryForObject("""
                SELECT MAX(p.price_date) FROM daily_prices p JOIN price_sources s ON s.id = p.source_id
                WHERE s.is_demo = FALSE
                """, Date.class)));
        prices.put("marketsReporting", count("SELECT COUNT(DISTINCT market_id) FROM daily_prices WHERE price_date >= ?",
                Date.valueOf(fromDay)));
        prices.put("uploadsInPeriod", count("SELECT COUNT(*) FROM price_import_batches WHERE created_at >= ?", since));
        out.put("prices", prices);
        return out;
    }

    // ================================================================ farmer / buyer

    @Transactional(readOnly = true)
    public Map<String, Object> mine(int days) {
        Me.User user = me.load();
        String column = user.isFarmer() ? "farmer_id" : "buyer_id";
        Timestamp since = since(days);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);
        out.put("role", user.role());
        out.put("orders", orderTotals(column, user.id(), since));
        out.put("byCrop", byCrop(column, user.id(), since));
        out.put("daily", daily(column, user.id(), days));
        if (user.isFarmer()) {
            out.put("listingsOpen", count("SELECT COUNT(*) FROM crop_listings WHERE farmer_id = ? AND status = 'OPEN'",
                    user.id()));
            out.put("quantityOnOffer", jdbc.queryForObject("""
                    SELECT COALESCE(SUM(remaining_quintal), 0) FROM crop_listings WHERE farmer_id = ? AND status = 'OPEN'
                    """, BigDecimal.class, user.id()));
            out.put("offersWaitingForYou", count("""
                    SELECT COUNT(*) FROM offers o JOIN crop_listings l ON l.id = o.listing_id
                    WHERE l.farmer_id = ? AND o.status = 'OPEN' AND o.last_action_by = 'BUYER'
                    """, user.id()));
        } else {
            out.put("offersWaitingForYou", count("""
                    SELECT COUNT(*) FROM offers WHERE buyer_id = ? AND status = 'OPEN' AND last_action_by = 'FARMER'
                    """, user.id()));
            out.put("transportFareTotal", money(jdbc.queryForObject("""
                    SELECT COALESCE(SUM(t.fare), 0) FROM transport_requests t JOIN orders o ON o.id = t.order_id
                    WHERE o.buyer_id = ? AND t.status <> 'CANCELLED' AND t.created_at >= ?
                    """, BigDecimal.class, user.id(), since)));
        }
        return out;
    }

    /** Transporter: trips and fares (fares are what was agreed in the app; payment happens outside it). */
    @Transactional(readOnly = true)
    public Map<String, Object> transporter(int days) {
        Me.User user = me.load();
        Timestamp since = since(days);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);
        Map<String, Long> byStatus = new TreeMap<>(Map.of("ACCEPTED", 0L, "PICKED_UP", 0L, "DELIVERED", 0L));
        jdbc.query("""
                SELECT status, COUNT(*) AS n FROM transport_requests
                WHERE transporter_id = ? AND updated_at >= ? AND status <> 'CANCELLED' GROUP BY status
                """, rs -> { byStatus.put(rs.getString("status"), rs.getLong("n")); }, user.id(), since);
        out.put("tripsByStatus", byStatus);
        Map<String, Object> done = jdbc.queryForMap("""
                SELECT COALESCE(SUM(fare), 0) AS fare, COALESCE(SUM(distance_km * trips), 0) AS km,
                       COALESCE(SUM(quantity_quintal), 0) AS q
                FROM transport_requests WHERE transporter_id = ? AND status = 'DELIVERED' AND updated_at >= ?
                """, user.id(), since);
        out.put("deliveredFareTotal", money((BigDecimal) done.get("fare")));
        out.put("deliveredDistanceKm", done.get("km"));
        out.put("deliveredQuantity", done.get("q"));
        out.put("vehicles", count("SELECT COUNT(*) FROM vehicles WHERE transporter_id = ? AND active = TRUE", user.id()));
        out.put("openTripsNow", count("SELECT COUNT(*) FROM transport_requests WHERE status = 'OPEN'"));
        return out;
    }

    // ================================================================ shared pieces

    private Map<String, Object> orderTotals(String column, Long userId, Timestamp since) {
        String who = column == null ? "" : " AND " + column + " = ?";
        Map<String, Object> o = new LinkedHashMap<>();
        Map<String, Long> byStatus = new TreeMap<>(Map.of("CONFIRMED", 0L, "DELIVERED", 0L, "CANCELLED", 0L));
        jdbc.query("SELECT status, COUNT(*) AS n FROM orders WHERE created_at >= ?" + who + " GROUP BY status",
                rs -> { byStatus.put(rs.getString("status"), rs.getLong("n")); }, args(since, userId));
        o.put("byStatus", byStatus);
        Map<String, Object> sums = jdbc.queryForMap("""
                SELECT COALESCE(SUM(total_amount), 0) AS v, COALESCE(SUM(quantity_quintal), 0) AS q
                FROM orders WHERE status <> 'CANCELLED' AND created_at >= ?
                """ + who, args(since, userId));
        o.put("value", money((BigDecimal) sums.get("v")));
        o.put("quantity", sums.get("q"));
        return o;
    }

    /**
     * Per crop: orders (not cancelled), quantity, value and average price; compared with the average
     * modal price of that crop over all markets in the 7 days up to each deal (real prices if any,
     * otherwise DEMO, and the basis says which).
     */
    private List<CropDeals> byCrop(String column, Long userId, Timestamp since) {
        String who = column == null ? "" : " AND o." + column + " = ?";
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT o.crop_id, c.name_en, c.name_kn, o.created_at, o.quantity_quintal, o.price_per_quintal,
                       o.total_amount
                FROM orders o JOIN crops c ON c.id = o.crop_id
                WHERE o.status <> 'CANCELLED' AND o.created_at >= ?
                """ + who + " ORDER BY o.crop_id", args(since, userId));
        Map<Long, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            grouped.computeIfAbsent(((Number) r.get("crop_id")).longValue(), k -> new ArrayList<>()).add(r);
        }
        List<CropDeals> out = new ArrayList<>();
        for (var e : grouped.entrySet()) {
            BigDecimal qty = BigDecimal.ZERO;
            BigDecimal value = BigDecimal.ZERO;
            BigDecimal marketWeighted = BigDecimal.ZERO;
            BigDecimal marketQty = BigDecimal.ZERO;
            boolean anyDemo = false;
            boolean anyReal = false;
            for (Map<String, Object> r : e.getValue()) {
                BigDecimal q = (BigDecimal) r.get("quantity_quintal");
                qty = qty.add(q);
                value = value.add((BigDecimal) r.get("total_amount"));
                LocalDate day = ((Timestamp) r.get("created_at")).toInstant().atZone(INDIA).toLocalDate();
                Object[] avg = marketAverage(e.getKey(), day);
                if (avg != null) {
                    marketWeighted = marketWeighted.add(((BigDecimal) avg[0]).multiply(q));
                    marketQty = marketQty.add(q);
                    if ((Boolean) avg[1]) {
                        anyDemo = true;
                    } else {
                        anyReal = true;
                    }
                }
            }
            BigDecimal avgPrice = value.divide(qty, 0, RoundingMode.HALF_UP);
            BigDecimal market = marketQty.signum() == 0 ? null : marketWeighted.divide(marketQty, 0, RoundingMode.HALF_UP);
            String basis = market == null ? null : anyDemo && anyReal ? "MIXED" : anyDemo ? "DEMO" : "REAL";
            BigDecimal diff = market == null ? null
                    : avgPrice.subtract(market).multiply(BigDecimal.valueOf(100)).divide(market, 1, RoundingMode.HALF_UP);
            Map<String, Object> first = e.getValue().get(0);
            out.add(new CropDeals((String) first.get("name_en"), (String) first.get("name_kn"), e.getValue().size(),
                    qty, money(value), avgPrice, market, basis, diff));
        }
        out.sort((a, b) -> b.value().compareTo(a.value()));
        return out;
    }

    /** [average modal price, isDemo] for a crop over the 7 days up to a day; real prices win. */
    private Object[] marketAverage(long cropId, LocalDate day) {
        for (boolean demo : new boolean[] {false, true}) {
            BigDecimal avg = jdbc.queryForObject("""
                    SELECT AVG(p.modal_price) FROM daily_prices p JOIN price_sources s ON s.id = p.source_id
                    WHERE p.crop_id = ? AND s.is_demo = ? AND p.price_date BETWEEN ? AND ?
                    """, BigDecimal.class, cropId, demo, Date.valueOf(day.minusDays(7)), Date.valueOf(day));
            if (avg != null) {
                return new Object[] {avg.setScale(0, RoundingMode.HALF_UP), demo};
            }
        }
        return null;
    }

    /** Orders (not cancelled) per day, India time, with zero days filled in. */
    private List<DayPoint> daily(String column, Long userId, int days) {
        String who = column == null ? "" : " AND " + column + " = ?";
        LocalDate today = LocalDate.now(INDIA);
        LocalDate first = today.minusDays(days - 1L);
        Map<LocalDate, long[]> counts = new TreeMap<>();
        Map<LocalDate, BigDecimal> values = new TreeMap<>();
        for (LocalDate d = first; !d.isAfter(today); d = d.plusDays(1)) {
            counts.put(d, new long[1]);
            values.put(d, BigDecimal.ZERO);
        }
        Timestamp since = Timestamp.from(first.atStartOfDay(INDIA).toInstant());
        jdbc.query("SELECT created_at, total_amount FROM orders WHERE status <> 'CANCELLED' AND created_at >= ?" + who,
                rs -> {
                    LocalDate d = rs.getTimestamp("created_at").toInstant().atZone(INDIA).toLocalDate();
                    if (counts.containsKey(d)) {
                        counts.get(d)[0]++;
                        values.put(d, values.get(d).add(rs.getBigDecimal("total_amount")));
                    }
                }, args(since, userId));
        List<DayPoint> out = new ArrayList<>();
        counts.forEach((d, c) -> out.add(new DayPoint(d.toString(), c[0], money(values.get(d)))));
        return out;
    }

    // ================================================================ helpers

    /** Query arguments: the period start, then the user id when the query is for one user. */
    private static Object[] args(Timestamp since, Long userId) {
        return userId == null ? new Object[] {since} : new Object[] {since, userId};
    }

    static Timestamp since(int days) {
        return Timestamp.from(Instant.now().minus(days, ChronoUnit.DAYS));
    }

    private long count(String sql, Object... args) {
        Long c = jdbc.queryForObject(sql, Long.class, args);
        return c == null ? 0 : c;
    }

    private static BigDecimal percent(long part, long whole) {
        return BigDecimal.valueOf(part * 100.0 / whole).setScale(1, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(0, RoundingMode.HALF_UP);
    }

    private static String dateOrNull(Date d) {
        return d == null ? null : d.toLocalDate().toString();
    }
}
