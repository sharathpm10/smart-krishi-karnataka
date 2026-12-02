package com.smartkrishi.insights;

import com.smartkrishi.common.ApiException;
import com.smartkrishi.price.PriceQueryService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Prepares price data for the ML service and adds the facts users must see next to the
 * numbers: which sources were used, whether DEMO data was involved, how old the data is.
 */
@Service
public class InsightsService {

    static final int FORECAST_LOOKBACK_DAYS = 120;
    static final int ANOMALY_HISTORY_DAYS = 60;

    private final JdbcTemplate jdbc;
    private final MlClient ml;

    public InsightsService(JdbcTemplate jdbc, MlClient ml) {
        this.jdbc = jdbc;
        this.ml = ml;
    }

    /** One modal price per day for a crop in a market. Real sources beat DEMO on the same day. */
    record DayPrice(LocalDate date, double price, boolean demo, String source) {
    }

    List<DayPrice> dailySeries(long cropId, long marketId, LocalDate from, LocalDate to) {
        Map<LocalDate, List<DayPrice>> byDay = new TreeMap<>();
        jdbc.query("""
                SELECT p.price_date, p.modal_price, s.is_demo, s.code
                FROM daily_prices p JOIN price_sources s ON s.id = p.source_id
                WHERE p.crop_id = ? AND p.market_id = ? AND p.price_date BETWEEN ? AND ?
                """, rs -> {
            LocalDate d = rs.getObject("price_date", LocalDate.class);
            byDay.computeIfAbsent(d, k -> new ArrayList<>()).add(new DayPrice(d, rs.getDouble("modal_price"),
                    rs.getBoolean("is_demo"), rs.getString("code")));
        }, cropId, marketId, from, to);
        List<DayPrice> out = new ArrayList<>();
        byDay.forEach((day, rows) -> {
            List<DayPrice> real = rows.stream().filter(r -> !r.demo()).toList();
            List<DayPrice> use = real.isEmpty() ? rows : real;   // several varieties: average them
            double avg = use.stream().mapToDouble(DayPrice::price).average().orElse(0);
            out.add(new DayPrice(day, avg, real.isEmpty(), use.get(0).source()));
        });
        return out;
    }

    public Map<String, Object> forecast(long cropId, long marketId, int horizon) {
        Map<String, Object> crop = one("SELECT id, name_en, name_kn FROM crops WHERE id = ?", cropId, "CROP_NOT_FOUND");
        Map<String, Object> market = one("SELECT id, name_en, name_kn FROM markets WHERE id = ?", marketId, "MARKET_NOT_FOUND");
        LocalDate today = PriceQueryService.today();
        List<DayPrice> series = dailySeries(cropId, marketId, today.minusDays(FORECAST_LOOKBACK_DAYS), today);

        List<Map<String, Object>> points = series.stream()
                .map(p -> Map.<String, Object>of("date", p.date().toString(), "price", p.price())).toList();
        Map<String, Object> result = ml.post("/forecast", Map.of("points", points, "horizon", horizon,
                "today", today.toString()));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cropId", cropId);
        out.put("cropNameEn", crop.get("name_en"));
        out.put("cropNameKn", crop.get("name_kn"));
        out.put("marketId", marketId);
        out.put("marketNameEn", market.get("name_en"));
        out.put("marketNameKn", market.get("name_kn"));
        out.put("today", today.toString());
        out.put("horizon", horizon);
        out.put("demoDaysUsed", series.stream().filter(DayPrice::demo).count());
        out.put("realDaysUsed", series.stream().filter(p -> !p.demo()).count());
        out.put("sources", series.stream().map(DayPrice::source).distinct().sorted().toList());
        out.put("history", points);
        out.putAll(result);
        return out;
    }

    /**
     * Checks every price reported in the last `days` days. For each row the ML service gets the
     * same market's earlier prices (history) and other markets' prices for that crop that day (peers).
     */
    public Map<String, Object> anomalies(int days) {
        LocalDate today = PriceQueryService.today();
        LocalDate from = today.minusDays(days - 1L);
        List<Map<String, Object>> recent = jdbc.queryForList("""
                SELECT p.id, p.crop_id, p.market_id, p.price_date, p.modal_price, p.min_price, p.max_price,
                       c.name_en AS crop_en, c.name_kn AS crop_kn, m.name_en AS market_en, m.name_kn AS market_kn,
                       v.name AS variety, s.code AS source_code, s.is_demo
                FROM daily_prices p
                JOIN crops c ON c.id = p.crop_id JOIN markets m ON m.id = p.market_id
                JOIN crop_varieties v ON v.id = p.variety_id JOIN price_sources s ON s.id = p.source_id
                WHERE p.price_date BETWEEN ? AND ?
                ORDER BY p.price_date DESC, p.id DESC LIMIT 3000
                """, from, today);
        if (recent.isEmpty()) {
            return Map.of("days", days, "checked", 0, "notChecked", 0, "flagged", List.of(),
                    "zLimit", 3.5, "jumpLimitPercent", 50.0);
        }
        // average modal price per crop, market and day (one query), grouped by crop in memory
        record Cell(long market, LocalDate date, double modal) {
        }
        Map<Long, List<Cell>> byCrop = new HashMap<>();
        jdbc.query("""
                SELECT crop_id, market_id, price_date, AVG(modal_price) AS modal
                FROM daily_prices WHERE price_date BETWEEN ? AND ?
                GROUP BY crop_id, market_id, price_date
                ORDER BY price_date
                """, rs -> {
            byCrop.computeIfAbsent(rs.getLong("crop_id"), k -> new ArrayList<>()).add(new Cell(rs.getLong("market_id"),
                    rs.getObject("price_date", LocalDate.class), rs.getDouble("modal")));
        }, from.minusDays(ANOMALY_HISTORY_DAYS), today);

        List<Map<String, Object>> rows = new ArrayList<>();
        Map<Long, Map<String, Object>> byId = new HashMap<>();
        for (Map<String, Object> r : recent) {
            long crop = ((Number) r.get("crop_id")).longValue();
            long market = ((Number) r.get("market_id")).longValue();
            LocalDate date = toDate(r.get("price_date"));
            List<Double> history = new ArrayList<>();   // same market, earlier days, oldest first
            List<Double> peers = new ArrayList<>();     // other markets, same day
            for (Cell c : byCrop.getOrDefault(crop, List.of())) {
                if (c.market() == market && c.date().isBefore(date)
                        && !c.date().isBefore(date.minusDays(ANOMALY_HISTORY_DAYS))) {
                    history.add(c.modal());
                } else if (c.market() != market && c.date().equals(date)) {
                    peers.add(c.modal());
                }
            }
            long id = ((Number) r.get("id")).longValue();
            rows.add(Map.of("id", id, "price", ((Number) r.get("modal_price")).doubleValue(), "history", history,
                    "peers", peers));
            byId.put(id, r);
        }
        Map<String, Object> result = ml.post("/anomalies", Map.of("rows", rows));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> results = (List<Map<String, Object>>) result.get("results");
        List<Map<String, Object>> flagged = new ArrayList<>();
        int checked = 0;
        for (Map<String, Object> res : results) {
            if (Boolean.TRUE.equals(res.get("checked"))) {
                checked++;
            }
            if (!Boolean.TRUE.equals(res.get("anomaly"))) {
                continue;
            }
            Map<String, Object> r = byId.get(((Number) res.get("id")).longValue());
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("priceId", r.get("id"));
            f.put("priceDate", toDate(r.get("price_date")).toString());
            f.put("cropNameEn", r.get("crop_en"));
            f.put("cropNameKn", r.get("crop_kn"));
            f.put("marketNameEn", r.get("market_en"));
            f.put("marketNameKn", r.get("market_kn"));
            f.put("variety", r.get("variety"));
            f.put("modalPrice", r.get("modal_price"));
            f.put("sourceCode", r.get("source_code"));
            f.put("demo", r.get("is_demo"));
            f.putAll(res);
            f.remove("id");
            flagged.add(f);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);
        out.put("checked", checked);
        out.put("notChecked", results.size() - checked);
        out.put("zLimit", result.get("zLimit"));
        out.put("jumpLimitPercent", result.get("jumpLimitPercent"));
        out.put("flagged", flagged);
        return out;
    }

    private static LocalDate toDate(Object o) {
        return o instanceof java.sql.Date d ? d.toLocalDate() : o instanceof LocalDate l ? l : LocalDate.parse(o.toString());
    }

    private Map<String, Object> one(String sql, long id, String code) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, code, code);
        }
        return rows.get(0);
    }
}
