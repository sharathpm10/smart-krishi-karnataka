package com.smartkrishi.weather;

import com.smartkrishi.common.ApiException;
import com.smartkrishi.district.District;
import com.smartkrishi.district.DistrictRepository;
import com.smartkrishi.weather.WeatherDtos.Day;
import com.smartkrishi.weather.WeatherDtos.Forecast;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 7-day forecast from Open-Meteo for a district (its headquarters town) or a market location:
 *
 * GET https://api.open-meteo.com/v1/forecast?latitude=..&longitude=..
 *     &daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,
 *            precipitation_probability_max,wind_speed_10m_max
 *     &timezone=Asia/Kolkata&forecast_days=7
 *
 * Only a location is sent (no user details). Answers are cached per location for a while,
 * so many farmers in one district cause one call. A forecast is an estimate, not a promise.
 */
@Service
public class WeatherService {

    private static final Logger log = LoggerFactory.getLogger(WeatherService.class);
    static final String DAILY = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,"
            + "precipitation_probability_max,wind_speed_10m_max";
    private static final int MAX_CACHE = 500;

    private record Cached(Instant at, Instant fetchedAt, String timezone, List<Day> days) {
    }

    private final WeatherProperties props;
    private final DistrictRepository districts;
    private final ObjectMapper json;
    private final HttpClient http;
    private final Clock clock;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public WeatherService(WeatherProperties props, DistrictRepository districts, ObjectMapper json) {
        this.props = props;
        this.districts = districts;
        this.json = json;
        this.clock = Clock.systemUTC();
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(Math.max(3, props.timeoutSeconds())))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    public Forecast forDistrict(long districtId) {
        District d = districts.findById(districtId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "DISTRICT_NOT_FOUND", "No such district"));
        if (d.getLatitude() == null || d.getLongitude() == null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_LOCATION",
                    "This district has no location stored, so there is no forecast");
        }
        // "Uttara Kannada (Karwar)", but just "Kolar" when the town has the district's name
        String town = d.getCentreTown() == null || d.getCentreTown().equalsIgnoreCase(d.getNameEn())
                ? "" : " (" + d.getCentreTown() + ")";
        return forecast(d.getNameEn() + town, d.getNameKn(), d.getLatitude().doubleValue(),
                d.getLongitude().doubleValue());
    }

    /** For a point inside Karnataka, e.g. a market. The caller already checked the limits. */
    public Forecast forPoint(double lat, double lng) {
        return forecast(null, null, lat, lng);
    }

    private Forecast forecast(String placeEn, String placeKn, double lat, double lng) {
        if (!props.enabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WEATHER_OFF", "Weather is switched off on this server");
        }
        // Round to about 1 km so nearby requests share one cached answer.
        double rLat = Math.round(lat * 100) / 100.0;
        double rLng = Math.round(lng * 100) / 100.0;
        String key = rLat + "," + rLng;
        Instant now = clock.instant();
        Cached c = cache.get(key);
        if (c == null || c.at().plus(Duration.ofMinutes(Math.max(1, props.cacheMinutes()))).isBefore(now)) {
            c = fetch(rLat, rLng, now);
            if (cache.size() >= MAX_CACHE) {
                cache.clear();
            }
            cache.put(key, c);
        }
        LocalDate firstRain = c.days().stream().filter(Day::rain).map(Day::date).findFirst().orElse(null);
        int rainDays = (int) c.days().stream().filter(Day::rain).count();
        return new Forecast(placeEn, placeKn, rLat, rLng, c.timezone(), c.fetchedAt(), "Open-Meteo",
                "https://open-meteo.com", props.rainMm(), props.rainChance(), props.heavyRainMm(),
                firstRain, rainDays, c.days());
    }

    private Cached fetch(double lat, double lng, Instant now) {
        String url = props.baseUrl().replaceAll("/+$", "") + "/v1/forecast?latitude=" + fmt(lat) + "&longitude=" + fmt(lng)
                + "&daily=" + DAILY + "&timezone=Asia%2FKolkata&forecast_days=7";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(Math.max(3, props.timeoutSeconds())))
                .header("Accept", "application/json").GET().build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failed("interrupted");
        } catch (Exception e) {
            throw failed(e.getClass().getSimpleName());
        }
        if (response.statusCode() == 429) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WEATHER_BUSY",
                    "The weather service is busy. Try again in a few minutes");
        }
        if (response.statusCode() != 200) {
            throw failed("HTTP " + response.statusCode());
        }
        try {
            JsonNode root = json.readTree(response.body());
            JsonNode d = root.path("daily");
            JsonNode time = d.path("time");
            if (!time.isArray() || time.isEmpty()) {
                throw failed("no daily data");
            }
            List<Day> days = new ArrayList<>();
            for (int i = 0; i < time.size(); i++) {
                Double rainMm = num(d.path("precipitation_sum"), i);
                Double chanceD = num(d.path("precipitation_probability_max"), i);
                Integer chance = chanceD == null ? null : (int) Math.round(chanceD);
                Double codeD = num(d.path("weather_code"), i);
                boolean rain = (rainMm != null && rainMm >= props.rainMm())
                        || (chance != null && chance >= props.rainChance());
                boolean heavy = rainMm != null && rainMm >= props.heavyRainMm();
                days.add(new Day(LocalDate.parse(time.get(i).asString()), codeD == null ? null : (int) Math.round(codeD),
                        num(d.path("temperature_2m_max"), i), num(d.path("temperature_2m_min"), i), rainMm, chance,
                        num(d.path("wind_speed_10m_max"), i), rain, heavy));
            }
            return new Cached(now, now, root.path("timezone").asString("Asia/Kolkata"), days);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw failed("not JSON");
        }
    }

    private static Double num(JsonNode arr, int i) {
        if (!arr.isArray() || i >= arr.size() || arr.get(i).isNull() || !arr.get(i).isNumber()) {
            return null;
        }
        return arr.get(i).asDouble();
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static ApiException failed(String why) {
        log.warn("Open-Meteo forecast failed: {}", why);
        return new ApiException(HttpStatus.BAD_GATEWAY, "WEATHER_FAILED",
                "Could not get the weather forecast right now. Check the internet connection and try again");
    }
}
