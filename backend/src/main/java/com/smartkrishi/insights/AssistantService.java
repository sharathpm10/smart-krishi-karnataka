package com.smartkrishi.insights;

import com.smartkrishi.common.ApiException;
import com.smartkrishi.price.PriceDtos.PriceRow;
import com.smartkrishi.price.PriceQueryService;
import com.smartkrishi.trade.Me;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * The chat assistant. It is RULE-BASED: it finds the intent (price, forecast, where to sell,
 * my orders, my offers) and the crop/district from keywords in Kannada or English, then answers
 * ONLY from the app's own data. It never invents a number; if it has no data, it says so.
 * The backend returns structured data; the frontend writes the sentence in the user's language.
 */
@Service
public class AssistantService {

    public static final String PRICE = "PRICE";
    public static final String FORECAST = "FORECAST";
    public static final String WHERE_TO_SELL = "WHERE_TO_SELL";
    public static final String MY_ORDERS = "MY_ORDERS";
    public static final String MY_OFFERS = "MY_OFFERS";
    public static final String HELP = "HELP";

    // keyword lists; checked in this order, so "price forecast" is a FORECAST
    private static final Map<String, List<String>> KEYWORDS = new LinkedHashMap<>();

    static {
        KEYWORDS.put(FORECAST, List.of("forecast", "predict", "tomorrow", "next week", "future", "will the price",
                "ಮುನ್ಸೂಚನೆ", "ಮುಂದಿನ", "ನಾಳೆ", "ಮುಂದೆ"));
        KEYWORDS.put(WHERE_TO_SELL, List.of("where to sell", "where should i sell", "best market", "which market",
                "net return", "ಎಲ್ಲಿ ಮಾರ", "ಯಾವ ಮಾರುಕಟ್ಟೆ", "ಉತ್ತಮ ಮಾರುಕಟ್ಟೆ", "ನಿವ್ವಳ"));
        KEYWORDS.put(MY_ORDERS, List.of("order", "delivery", "transport", "truck", "ಆರ್ಡರ್", "ಸಾರಿಗೆ", "ವಿತರಣೆ"));
        KEYWORDS.put(MY_OFFERS, List.of("offer", "negotiat", "counter", "ಆಫರ್", "ಮಾತುಕತೆ"));
        KEYWORDS.put(PRICE, List.of("price", "rate", "cost", "how much", "today", "ಬೆಲೆ", "ದರ", "ಇಂದು", "ಎಷ್ಟು"));
    }

    private final JdbcTemplate jdbc;
    private final PriceQueryService prices;
    private final InsightsService insights;
    private final Me me;

    public AssistantService(JdbcTemplate jdbc, PriceQueryService prices, InsightsService insights, Me me) {
        this.jdbc = jdbc;
        this.prices = prices;
        this.insights = insights;
        this.me = me;
    }

    public Map<String, Object> answer(String message) {
        String text = message.toLowerCase(Locale.ROOT).trim();
        Map<String, Object> crop = find(text, "SELECT id, code, name_en, name_kn FROM crops WHERE active = TRUE");
        Map<String, Object> district = find(text, "SELECT id, code, name_en, name_kn FROM districts");
        String intent = intentOf(text, crop != null);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("intent", intent);
        if (crop != null) {
            out.put("crop", Map.of("id", crop.get("id"), "nameEn", crop.get("name_en"), "nameKn", crop.get("name_kn")));
        }
        if (district != null) {
            out.put("district", Map.of("id", district.get("id"), "nameEn", district.get("name_en"),
                    "nameKn", district.get("name_kn")));
        }
        switch (intent) {
            case PRICE -> {
                if (crop == null) {
                    out.put("needCrop", true);
                    break;
                }
                Long d = district == null ? null : ((Number) district.get("id")).longValue();
                List<PriceRow> rows = prices.latest(((Number) crop.get("id")).longValue(), d).rows().stream()
                        .sorted(Comparator.comparing(PriceRow::modalPrice).reversed()).limit(3).toList();
                out.put("prices", rows);
            }
            case FORECAST -> {
                if (crop == null) {
                    out.put("needCrop", true);
                    break;
                }
                Long market = busiestMarket(((Number) crop.get("id")).longValue(),
                        district == null ? null : ((Number) district.get("id")).longValue());
                if (market == null) {
                    out.put("noData", true);
                    break;
                }
                try {
                    out.put("forecast", insights.forecast(((Number) crop.get("id")).longValue(), market, 7));
                } catch (ApiException e) {
                    out.put("mlDown", "ML_UNAVAILABLE".equals(e.getCode()));
                }
            }
            case MY_ORDERS -> {
                Me.User user = me.load();
                String column = user.isFarmer() ? "farmer_id" : user.isBuyer() ? "buyer_id" : null;
                if (column != null) {
                    out.put("orders", jdbc.queryForList("SELECT status, COUNT(*) AS n FROM orders WHERE " + column
                            + " = ? GROUP BY status", user.id()));
                }
                out.put("role", user.role());
            }
            case MY_OFFERS -> {
                Me.User user = me.load();
                Integer waiting = null;
                if (user.isBuyer()) {
                    waiting = jdbc.queryForObject("SELECT COUNT(*) FROM offers WHERE buyer_id = ? AND status = 'OPEN' "
                            + "AND last_action_by = 'FARMER'", Integer.class, user.id());
                } else if (user.isFarmer()) {
                    waiting = jdbc.queryForObject("SELECT COUNT(*) FROM offers o JOIN crop_listings l ON l.id = o.listing_id "
                            + "WHERE l.farmer_id = ? AND o.status = 'OPEN' AND o.last_action_by = 'BUYER'", Integer.class, user.id());
                }
                out.put("waitingForYou", waiting);
                out.put("role", user.role());
            }
            default -> {
                // WHERE_TO_SELL and HELP: the frontend shows a link and example questions
            }
        }
        return out;
    }

    static String intentOf(String text, boolean hasCrop) {
        for (Map.Entry<String, List<String>> e : KEYWORDS.entrySet()) {
            if (e.getValue().stream().anyMatch(text::contains)) {
                return e.getKey();
            }
        }
        return hasCrop ? PRICE : HELP;   // "tomato?" alone is most likely a price question
    }

    /** First row whose English name, Kannada name or code appears in the text (longest names first). */
    private Map<String, Object> find(String text, String sql) {
        return jdbc.queryForList(sql).stream()
                .filter(r -> List.of("name_en", "name_kn", "code").stream().anyMatch(k -> {
                    String v = String.valueOf(r.get(k)).toLowerCase(Locale.ROOT);
                    return v.length() >= 3 && text.contains(v);
                }))
                .max(Comparator.comparingInt(r -> String.valueOf(r.get("name_en")).length()))
                .orElse(null);
    }

    /** The market with the most price days for this crop in the last 60 days (optionally in a district). */
    private Long busiestMarket(long cropId, Long districtId) {
        List<Long> ids = jdbc.queryForList("""
                SELECT p.market_id FROM daily_prices p JOIN markets m ON m.id = p.market_id
                WHERE p.crop_id = ? AND p.price_date >= ? AND (? IS NULL OR m.district_id = ?)
                GROUP BY p.market_id ORDER BY COUNT(DISTINCT p.price_date) DESC, p.market_id LIMIT 1
                """, Long.class, cropId, PriceQueryService.today().minusDays(60), districtId, districtId);
        return ids.isEmpty() ? null : ids.get(0);
    }
}
