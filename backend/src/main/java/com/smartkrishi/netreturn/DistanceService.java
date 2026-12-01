package com.smartkrishi.netreturn;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Distance from the farmer to each market.
 *
 * 1. If OSRM_BASE_URL is set, asks OSRM for real ROAD distances (one request for all markets,
 *    using OSRM's "table" service).
 * 2. If OSRM is not set, or does not answer, ESTIMATES: straight-line distance x road factor (1.3).
 * The result always says which method was used, so the user knows how exact it is.
 */
@Service
public class DistanceService {

    public static final String OSRM_ROAD = "OSRM_ROAD";
    public static final String ESTIMATE = "ESTIMATE";
    private static final Logger log = LoggerFactory.getLogger(DistanceService.class);

    public record GeoPoint(double lat, double lng) {
    }

    /** km.get(i) is the distance to destinations.get(i); null if no road was found. */
    public record DistanceResult(List<Double> km, String method, boolean osrmFailed) {
    }

    private final RoutingProperties props;
    private final RestClient osrm;

    public DistanceService(RoutingProperties props) {
        this.props = props;
        if (props.osrmBaseUrl() == null || props.osrmBaseUrl().isBlank()) {
            this.osrm = null;
        } else {
            int timeout = Math.max(1, props.timeoutSeconds());
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(timeout)).build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
            factory.setReadTimeout(Duration.ofSeconds(timeout));
            this.osrm = RestClient.builder().baseUrl(props.osrmBaseUrl().replaceAll("/+$", ""))
                    .requestFactory(factory).build();
        }
    }

    public DistanceResult distances(GeoPoint origin, List<GeoPoint> destinations) {
        if (destinations.isEmpty()) {
            return new DistanceResult(List.of(), osrm == null ? ESTIMATE : OSRM_ROAD, false);
        }
        if (osrm != null) {
            try {
                return new DistanceResult(osrmTable(origin, destinations), OSRM_ROAD, false);
            } catch (RuntimeException e) {
                log.warn("OSRM did not answer ({}); using the straight-line estimate instead", e.getMessage());
                return new DistanceResult(estimate(origin, destinations), ESTIMATE, true);
            }
        }
        return new DistanceResult(estimate(origin, destinations), ESTIMATE, false);
    }

    private List<Double> estimate(GeoPoint origin, List<GeoPoint> destinations) {
        double factor = props.roadFactor() > 0 ? props.roadFactor() : 1.3;
        return destinations.stream().map(d -> haversineKm(origin, d) * factor).toList();
    }

    /** GET /table/v1/driving/lng,lat;lng,lat;...?sources=0&annotations=distance  (OSRM uses lng,lat order!) */
    @SuppressWarnings("unchecked")
    private List<Double> osrmTable(GeoPoint origin, List<GeoPoint> destinations) {
        StringBuilder coords = new StringBuilder(fmt(origin));
        for (GeoPoint d : destinations) {
            coords.append(';').append(fmt(d));
        }
        Map<String, Object> body = osrm.get()
                .uri("/table/v1/driving/" + coords + "?sources=0&annotations=distance")
                .retrieve().body(Map.class);
        return parseTable(body, destinations.size());
    }

    /** Reads OSRM's answer: {"code":"Ok","distances":[[0, d1, d2, ...]]} in metres. */
    @SuppressWarnings("unchecked")
    static List<Double> parseTable(Map<String, Object> body, int destinationCount) {
        if (body == null || !"Ok".equals(body.get("code"))) {
            throw new IllegalStateException("OSRM answered " + (body == null ? "nothing" : body.get("code")));
        }
        List<List<Number>> rows = (List<List<Number>>) body.get("distances");
        List<Number> row = rows.get(0);
        if (row.size() != destinationCount + 1) {
            throw new IllegalStateException("OSRM returned " + row.size() + " distances");
        }
        List<Double> km = new ArrayList<>();
        for (int i = 1; i < row.size(); i++) {
            Number metres = row.get(i);
            km.add(metres == null ? null : metres.doubleValue() / 1000.0);
        }
        return km;
    }

    private static String fmt(GeoPoint p) {
        return String.format(Locale.ROOT, "%.6f,%.6f", p.lng(), p.lat());
    }

    /** Great-circle ("as the crow flies") distance in km. */
    public static double haversineKm(GeoPoint a, GeoPoint b) {
        double r = 6371.0;
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLng = Math.toRadians(b.lng() - a.lng());
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(a.lat())) * Math.cos(Math.toRadians(b.lat()))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(h));
    }
}
