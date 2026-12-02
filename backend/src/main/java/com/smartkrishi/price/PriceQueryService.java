package com.smartkrishi.price;

import com.smartkrishi.common.ApiException;
import com.smartkrishi.price.PriceDtos.BatchDto;
import com.smartkrishi.price.PriceDtos.HistoryPoint;
import com.smartkrishi.price.PriceDtos.MapMarket;
import com.smartkrishi.price.PriceDtos.PriceMap;
import com.smartkrishi.price.PriceDtos.LatestPrices;
import com.smartkrishi.price.PriceDtos.PriceHistory;
import com.smartkrishi.price.PriceDtos.PriceRow;
import com.smartkrishi.price.PriceDtos.SourceDto;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Read-only price reports. */
@Service
public class PriceQueryService {

    /** A price older than this many days is shown with an "old price" warning. */
    public static final int STALE_AFTER_DAYS = 3;
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final JdbcTemplate jdbc;

    public PriceQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** "Today" in India, whatever time zone the server runs in. */
    public static LocalDate today() {
        return LocalDate.now(INDIA);
    }

    public List<SourceDto> sources() {
        return jdbc.query("SELECT id, code, name, website, is_demo, description FROM price_sources ORDER BY is_demo, name",
                (rs, i) -> new SourceDto(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("website"), rs.getBoolean("is_demo"), rs.getString("description")));
    }

    /** For one crop: each market's most recent price (optionally only markets in one district). */
    public LatestPrices latest(long cropId, Long districtId) {
        Map<String, Object> crop = crop(cropId);
        LocalDate today = today();
        List<Object> args = new ArrayList<>(List.of(cropId));
        String sql = """
                SELECT m.id AS market_id, m.code AS market_code, m.name_en AS market_en, m.name_kn AS market_kn,
                       d.name_en AS district_en, d.name_kn AS district_kn, v.name AS variety,
                       p.price_date, p.min_price, p.max_price, p.modal_price, p.arrival_quintal, p.created_at,
                       s.code AS source_code, s.name AS source_name, s.is_demo
                FROM daily_prices p
                JOIN markets m ON m.id = p.market_id
                JOIN districts d ON d.id = m.district_id
                JOIN crop_varieties v ON v.id = p.variety_id
                JOIN price_sources s ON s.id = p.source_id
                WHERE p.crop_id = ?
                  AND p.price_date = (SELECT MAX(p2.price_date) FROM daily_prices p2
                                      WHERE p2.market_id = p.market_id AND p2.crop_id = p.crop_id)
                """;
        if (districtId != null) {
            sql += " AND m.district_id = ?";
            args.add(districtId);
        }
        sql += " ORDER BY p.modal_price DESC, m.name_en";
        List<PriceRow> rows = jdbc.query(sql, (rs, i) -> {
            LocalDate date = rs.getDate("price_date").toLocalDate();
            long daysOld = ChronoUnit.DAYS.between(date, today);
            return new PriceRow(rs.getLong("market_id"), rs.getString("market_code"), rs.getString("market_en"),
                    rs.getString("market_kn"), rs.getString("district_en"), rs.getString("district_kn"),
                    rs.getString("variety"), date, rs.getBigDecimal("min_price"), rs.getBigDecimal("max_price"),
                    rs.getBigDecimal("modal_price"), rs.getBigDecimal("arrival_quintal"), rs.getString("source_code"),
                    rs.getString("source_name"), rs.getBoolean("is_demo"), daysOld, daysOld > STALE_AFTER_DAYS,
                    rs.getTimestamp("created_at").toInstant());
        }, args.toArray());
        return new LatestPrices(cropId, (String) crop.get("name_en"), (String) crop.get("name_kn"),
                (String) crop.get("unit"), today, STALE_AFTER_DAYS, rows);
    }

    /**
     * The price map: every active market that has a location, with its latest price for one crop.
     * When a market has several rows for its latest day (varieties, sources), the same rule as the
     * net-return calculator picks one: a real price beats a DEMO price, then the most recently added.
     */
    public PriceMap map(long cropId) {
        LatestPrices latest = latest(cropId, null);
        Map<Long, PriceRow> byMarket = new java.util.HashMap<>();
        for (PriceRow r : latest.rows()) {
            byMarket.merge(r.marketId(), r, (a, b) -> a.demo() != b.demo() ? (a.demo() ? b : a)
                    : (b.addedAt().isAfter(a.addedAt()) ? b : a));
        }
        int[] noLocation = {0};
        List<MapMarket> markets = new ArrayList<>();
        jdbc.query("""
                SELECT m.id, m.code, m.name_en, m.name_kn, d.name_en AS d_en, d.name_kn AS d_kn,
                       m.latitude, m.longitude, m.location_note
                FROM markets m JOIN districts d ON d.id = m.district_id
                WHERE m.active = TRUE
                ORDER BY m.name_en
                """, rs -> {
            Object lat = rs.getObject("latitude");
            Object lng = rs.getObject("longitude");
            if (lat == null || lng == null) {
                noLocation[0]++;
                return;
            }
            long id = rs.getLong("id");
            markets.add(new MapMarket(id, rs.getString("code"), rs.getString("name_en"), rs.getString("name_kn"),
                    rs.getString("d_en"), rs.getString("d_kn"), rs.getDouble("latitude"), rs.getDouble("longitude"),
                    !"VERIFIED".equals(rs.getString("location_note")), byMarket.get(id)));
        });
        return new PriceMap(cropId, latest.cropNameEn(), latest.cropNameKn(), latest.unit(), latest.today(),
                latest.staleAfterDays(), noLocation[0], markets);
    }

    /** Price history of one crop in one market for the last N days, oldest first. */
    public PriceHistory history(long cropId, long marketId, int days) {
        Map<String, Object> crop = crop(cropId);
        Map<String, Object> market = jdbc.queryForList("SELECT name_en, name_kn FROM markets WHERE id = ?", marketId)
                .stream().findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MARKET_NOT_FOUND", "Market not found"));
        LocalDate from = today().minusDays(days - 1L);
        List<HistoryPoint> points = jdbc.query("""
                SELECT p.price_date, v.name AS variety, p.min_price, p.max_price, p.modal_price, p.arrival_quintal,
                       s.code AS source_code, s.is_demo
                FROM daily_prices p
                JOIN crop_varieties v ON v.id = p.variety_id
                JOIN price_sources s ON s.id = p.source_id
                WHERE p.crop_id = ? AND p.market_id = ? AND p.price_date >= ?
                ORDER BY p.price_date, v.name, s.code
                """, (rs, i) -> new HistoryPoint(rs.getDate("price_date").toLocalDate(), rs.getString("variety"),
                rs.getBigDecimal("min_price"), rs.getBigDecimal("max_price"), rs.getBigDecimal("modal_price"),
                rs.getBigDecimal("arrival_quintal"), rs.getString("source_code"), rs.getBoolean("is_demo")),
                cropId, marketId, Date.valueOf(from));
        return new PriceHistory(cropId, (String) crop.get("name_en"), (String) crop.get("name_kn"), marketId,
                (String) market.get("name_en"), (String) market.get("name_kn"), days, points);
    }

    public List<BatchDto> recentBatches() {
        return jdbc.query("""
                SELECT b.id, s.code, s.name, s.is_demo, b.source_reference, b.file_name, b.rows_total,
                       b.rows_imported, b.rows_duplicate, u.full_name, b.created_at,
                       (SELECT COUNT(*) FROM daily_prices p WHERE p.batch_id = b.id) AS still_stored
                FROM price_import_batches b
                JOIN price_sources s ON s.id = b.source_id
                LEFT JOIN users u ON u.id = b.uploaded_by   -- NULL for automatic daily imports
                ORDER BY b.created_at DESC, b.id DESC
                LIMIT 50
                """, (rs, i) -> new BatchDto(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                rs.getBoolean("is_demo"), rs.getString("source_reference"), rs.getString("file_name"),
                rs.getInt("rows_total"), rs.getInt("rows_imported"), rs.getInt("rows_duplicate"),
                rs.getString("full_name"), rs.getTimestamp("created_at").toInstant(), rs.getLong("still_stored")));
    }

    private Map<String, Object> crop(long cropId) {
        return jdbc.queryForList("SELECT name_en, name_kn, unit FROM crops WHERE id = ?", cropId).stream().findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CROP_NOT_FOUND", "Crop not found"));
    }
}
