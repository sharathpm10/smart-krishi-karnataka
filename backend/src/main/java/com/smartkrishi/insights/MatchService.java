package com.smartkrishi.insights;

import com.smartkrishi.netreturn.DistanceService;
import com.smartkrishi.netreturn.DistanceService.GeoPoint;
import com.smartkrishi.price.PriceQueryService;
import com.smartkrishi.trade.Me;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Buyer matching: suggests open listings to a buyer with a transparent, RULE-BASED score (0-100).
 * It is not a trained model: with few users there is no data to train one honestly.
 *
 *   crop interest  up to 40  share of the buyer's past offers/orders that were for this crop
 *   distance       up to 30  30 x (1 - km / 300), from the buyer's district centre to the pickup
 *   price          up to 20  asking price at or below the recent average market price = 20,
 *                            each 1% above it costs 1 point; "open to offers" = 10
 *   quantity       up to 10  enough quantity left for the buyer's usual order size
 * Every suggestion lists the reasons with their numbers.
 */
@Service
public class MatchService {

    static final double MAX_KM = 300;
    static final int PRICE_DAYS = 7;

    public record Reason(String code, Integer points, Map<String, Object> values) {
    }

    public record Match(long listingId, String cropNameEn, String cropNameKn, String variety, String qualityGrade,
                        BigDecimal remainingQuintal, BigDecimal askingPrice, String village, String districtNameEn,
                        String districtNameKn, String farmerName, int score, List<Reason> reasons) {
    }

    private final JdbcTemplate jdbc;
    private final Me me;

    public MatchService(JdbcTemplate jdbc, Me me) {
        this.jdbc = jdbc;
        this.me = me;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> forMe() {
        Me.User buyer = me.load();

        // 1. what this buyer has dealt in before (offers count once, orders twice)
        Map<Long, Double> interest = new HashMap<>();
        jdbc.query("SELECT l.crop_id, COUNT(*) AS n FROM offers o JOIN crop_listings l ON l.id = o.listing_id "
                + "WHERE o.buyer_id = ? GROUP BY l.crop_id", rs -> {
            interest.merge(rs.getLong("crop_id"), rs.getDouble("n"), Double::sum);
        }, buyer.id());
        jdbc.query("SELECT crop_id, COUNT(*) AS n FROM orders WHERE buyer_id = ? AND status <> 'CANCELLED' GROUP BY crop_id",
                rs -> {
                    interest.merge(rs.getLong("crop_id"), 2 * rs.getDouble("n"), Double::sum);
                }, buyer.id());
        double interestTotal = interest.values().stream().mapToDouble(Double::doubleValue).sum();
        Double usualQty = jdbc.queryForObject(
                "SELECT AVG(quantity_quintal) FROM orders WHERE buyer_id = ? AND status <> 'CANCELLED'", Double.class, buyer.id());

        // 2. buyer's location: district centre town (approximate)
        GeoPoint home = null;
        if (buyer.districtId() != null) {
            List<Map<String, Object>> d = jdbc.queryForList(
                    "SELECT latitude, longitude FROM districts WHERE id = ? AND latitude IS NOT NULL", buyer.districtId());
            if (!d.isEmpty()) {
                home = new GeoPoint(((Number) d.get(0).get("latitude")).doubleValue(),
                        ((Number) d.get(0).get("longitude")).doubleValue());
            }
        }

        // 3. recent average market price per crop (real sources preferred over DEMO)
        LocalDate today = PriceQueryService.today();
        Map<Long, double[]> marketPrice = new HashMap<>();   // cropId -> {avg, demo 0/1}
        jdbc.query("""
                SELECT p.crop_id, s.is_demo, AVG(p.modal_price) AS avg_modal
                FROM daily_prices p JOIN price_sources s ON s.id = p.source_id
                WHERE p.price_date BETWEEN ? AND ?
                GROUP BY p.crop_id, s.is_demo
                """, rs -> {
            long crop = rs.getLong("crop_id");
            boolean demo = rs.getBoolean("is_demo");
            double[] existing = marketPrice.get(crop);
            if (existing == null || (existing[1] == 1 && !demo)) {
                marketPrice.put(crop, new double[] {rs.getDouble("avg_modal"), demo ? 1 : 0});
            }
        }, today.minusDays(PRICE_DAYS - 1L), today);

        List<Match> matches = new ArrayList<>();
        GeoPoint from = home;
        jdbc.query("""
                SELECT l.*, c.name_en AS crop_en, c.name_kn AS crop_kn, d.name_en AS district_en,
                       d.name_kn AS district_kn, u.full_name AS farmer_name
                FROM crop_listings l JOIN crops c ON c.id = l.crop_id JOIN districts d ON d.id = l.district_id
                JOIN users u ON u.id = l.farmer_id
                WHERE l.status = 'OPEN' AND l.remaining_quintal > 0
                  AND NOT EXISTS (SELECT 1 FROM offers o WHERE o.listing_id = l.id AND o.buyer_id = ? AND o.status = 'OPEN')
                ORDER BY l.created_at DESC LIMIT 300
                """, rs -> {
            long crop = rs.getLong("crop_id");
            List<Reason> reasons = new ArrayList<>();
            int score = 0;

            if (interestTotal > 0) {
                double share = interest.getOrDefault(crop, 0.0) / interestTotal;
                int pts = (int) Math.round(40 * share);
                score += pts;
                reasons.add(new Reason(pts > 0 ? "CROP_YOU_BUY" : "NEW_CROP_FOR_YOU", pts,
                        Map.of("percent", Math.round(share * 100))));
            } else {
                reasons.add(new Reason("NO_HISTORY", 0, Map.of()));
            }

            if (from != null) {
                double km = DistanceService.haversineKm(from, new GeoPoint(rs.getDouble("pickup_lat"),
                        rs.getDouble("pickup_lng"))) * 1.3;
                int pts = (int) Math.round(30 * Math.max(0, 1 - km / MAX_KM));
                score += pts;
                reasons.add(new Reason("DISTANCE", pts, Map.of("km", Math.round(km))));
            }

            BigDecimal ask = rs.getBigDecimal("asking_price");
            double[] mp = marketPrice.get(crop);
            if (ask == null) {
                score += 10;
                reasons.add(new Reason("OPEN_TO_OFFERS", 10, Map.of()));
            } else if (mp != null) {
                double diff = (ask.doubleValue() - mp[0]) / mp[0] * 100;
                int pts = (int) Math.round(Math.max(0, Math.min(20, 20 - Math.max(0, diff))));
                score += pts;
                reasons.add(new Reason(diff <= 0 ? "BELOW_MARKET" : "ABOVE_MARKET", pts, Map.of(
                        "percent", Math.round(Math.abs(diff)), "marketPrice", Math.round(mp[0]),
                        "days", PRICE_DAYS, "demo", mp[1] == 1)));
            } else {
                reasons.add(new Reason("NO_MARKET_PRICE", 0, Map.of()));
            }

            BigDecimal remaining = rs.getBigDecimal("remaining_quintal");
            if (usualQty != null) {
                boolean enough = remaining.doubleValue() >= usualQty;
                int pts = enough ? 10 : (int) Math.round(10 * remaining.doubleValue() / usualQty);
                score += pts;
                reasons.add(new Reason(enough ? "ENOUGH_QUANTITY" : "LESS_THAN_USUAL", pts,
                        Map.of("usual", Math.round(usualQty))));
            }

            matches.add(new Match(rs.getLong("id"), rs.getString("crop_en"), rs.getString("crop_kn"),
                    rs.getString("variety"), rs.getString("quality_grade"), remaining, ask, rs.getString("village"),
                    rs.getString("district_en"), rs.getString("district_kn"), rs.getString("farmer_name"),
                    Math.min(100, score), reasons));
        }, buyer.id());

        matches.sort(Comparator.comparingInt(Match::score).reversed().thenComparing(Match::listingId,
                Comparator.reverseOrder()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("hasHistory", interestTotal > 0);
        out.put("locationKnown", home != null);
        out.put("matches", matches.subList(0, Math.min(10, matches.size())));
        return out;
    }
}
