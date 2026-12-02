package com.smartkrishi.pricefeed;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads the daily mandi prices from the data.gov.in API.
 *
 * GET {baseUrl}/resource/{resourceId}?api-key=...&format=json&limit=1000&offset=N&filters[state.keyword]=Karnataka
 *
 * The API key is a secret: it is never logged, never returned to the browser, and removed from
 * any error message before that message is saved.
 */
@Component
public class DataGovInClient {

    static final int PAGE_SIZE = 1000;

    /** One price line from the feed, with field names already made uniform. */
    public record FeedRecord(String state, String district, String market, String commodity, String variety,
                             String grade, String arrivalDate, String minPrice, String maxPrice, String modalPrice) {
    }

    public record FeedResult(List<FeedRecord> records, int received) {
    }

    /** A problem talking to data.gov.in. The message is safe to show (no key inside). */
    public static class FeedException extends RuntimeException {
        public FeedException(String message) {
            super(message);
        }
    }

    private final DataGovInProperties props;
    private final ObjectMapper json;
    private final HttpClient http;

    public DataGovInClient(DataGovInProperties props, ObjectMapper json) {
        this.props = props;
        this.json = json;
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(Math.max(3, props.timeoutSeconds())))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    /** Fetches all pages for the configured state. First tries the newer filter name, then the older one. */
    public FeedResult fetchState() {
        FeedResult result = fetchAll("filters[state.keyword]");
        if (result.received() == 0) {
            result = fetchAll("filters[state]");
        }
        return result;
    }

    private FeedResult fetchAll(String filterName) {
        List<FeedRecord> all = new ArrayList<>();
        int received = 0;
        for (int page = 0; page < Math.max(1, props.maxPages()); page++) {
            JsonNode root = getPage(filterName, page * PAGE_SIZE);
            JsonNode records = root.path("records");
            if (!records.isArray() || records.isEmpty()) {
                break;
            }
            for (JsonNode r : records) {
                all.add(toRecord(r));
            }
            received += records.size();
            int total = root.path("total").asInt(0);
            if (records.size() < PAGE_SIZE || (total > 0 && received >= total)) {
                break;
            }
        }
        return new FeedResult(all, received);
    }

    private JsonNode getPage(String filterName, int offset) {
        String url = trimSlash(props.baseUrl()) + "/resource/" + enc(props.resourceId())
                + "?api-key=" + enc(props.apiKey()) + "&format=json&limit=" + PAGE_SIZE + "&offset=" + offset
                + "&" + enc(filterName) + "=" + enc(props.state());
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(Math.max(5, props.timeoutSeconds())))
                .header("Accept", "application/json").GET().build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FeedException("Interrupted while waiting for data.gov.in");
        } catch (Exception e) {
            throw new FeedException("Could not reach data.gov.in (" + e.getClass().getSimpleName() + "). "
                    + "Check the internet connection.");
        }
        int code = response.statusCode();
        if (code == 401 || code == 403) {
            throw new FeedException("data.gov.in refused the API key (HTTP " + code + "). Check DATA_GOV_IN_API_KEY in .env.");
        }
        if (code == 429) {
            throw new FeedException("data.gov.in says too many requests (HTTP 429). Try again later.");
        }
        if (code != 200) {
            throw new FeedException("data.gov.in answered HTTP " + code + ".");
        }
        try {
            JsonNode root = json.readTree(response.body());
            if (root == null || !root.isObject()) {
                throw new FeedException("data.gov.in did not answer with JSON.");
            }
            String status = root.path("status").asString("");
            if ("error".equalsIgnoreCase(status)) {
                throw new FeedException("data.gov.in reported an error: " + clip(root.path("message").asString("")));
            }
            return root;
        } catch (FeedException e) {
            throw e;
        } catch (Exception e) {
            throw new FeedException("data.gov.in did not answer with JSON.");
        }
    }

    /**
     * Field names differ between versions of the dataset ("arrival_date", "Arrival_Date",
     * "Arrival_x0020_Date"...). They are made uniform: lowercase, no spaces/underscores.
     */
    static FeedRecord toRecord(JsonNode r) {
        Map<String, String> f = new HashMap<>();
        for (Map.Entry<String, JsonNode> e : r.properties()) {
            String key = e.getKey().toLowerCase(Locale.ROOT).replace("_x0020_", "").replaceAll("[^a-z0-9]", "");
            JsonNode v = e.getValue();
            f.put(key, v == null || v.isNull() ? "" : v.asString("").trim());
        }
        return new FeedRecord(f.getOrDefault("state", ""), f.getOrDefault("district", ""),
                f.getOrDefault("market", ""), f.getOrDefault("commodity", ""), f.getOrDefault("variety", ""),
                f.getOrDefault("grade", ""), f.getOrDefault("arrivaldate", ""), f.getOrDefault("minprice", ""),
                f.getOrDefault("maxprice", ""), f.getOrDefault("modalprice", ""));
    }

    /** Removes the API key from any text before it is stored or shown. */
    public String hideKey(String text) {
        if (text == null || !props.keyConfigured()) {
            return text;
        }
        return text.replace(props.apiKey(), "***").replace(enc(props.apiKey()), "***");
    }

    private static String clip(String s) {
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    private static String trimSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }
}
