package com.smartkrishi.netreturn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartkrishi.netreturn.DistanceService.DistanceResult;
import com.smartkrishi.netreturn.DistanceService.GeoPoint;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Tests the OSRM connection against a tiny fake OSRM server running inside the test,
 * so no internet is needed. Also checks the fallback when OSRM fails.
 */
class DistanceServiceTest {

    private static final GeoPoint KOLAR = new GeoPoint(13.1367, 78.1292);
    private static final List<GeoPoint> MARKETS = List.of(new GeoPoint(13.4355, 77.7315), new GeoPoint(12.9716, 77.5946));

    private static HttpServer fakeOsrm(int status, String json, AtomicReference<String> seenPath) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            seenPath.set(exchange.getRequestURI().toString());
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return server;
    }

    @Test
    void usesOsrmRoadDistances_inLngLatOrder() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        HttpServer server = fakeOsrm(200, "{\"code\":\"Ok\",\"distances\":[[0,74512.3,null]]}", path);
        try {
            DistanceService service = new DistanceService(
                    new RoutingProperties("http://127.0.0.1:" + server.getAddress().getPort() + "/", 1.3, 2));
            DistanceResult r = service.distances(KOLAR, MARKETS);
            assertEquals(DistanceService.OSRM_ROAD, r.method());
            assertFalse(r.osrmFailed());
            assertEquals(74.5123, r.km().get(0), 1e-6);
            assertNull(r.km().get(1), "no road found -> null");
            assertTrue(path.get().startsWith("/table/v1/driving/78.129200,13.136700;77.731500,13.435500;"),
                    "OSRM wants longitude first: " + path.get());
            assertTrue(path.get().endsWith("?sources=0&annotations=distance"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void fallsBackToEstimateWhenOsrmFails() throws Exception {
        HttpServer server = fakeOsrm(500, "{\"code\":\"Error\"}", new AtomicReference<>());
        try {
            DistanceService service = new DistanceService(
                    new RoutingProperties("http://127.0.0.1:" + server.getAddress().getPort(), 1.3, 2));
            DistanceResult r = service.distances(KOLAR, MARKETS);
            assertEquals(DistanceService.ESTIMATE, r.method());
            assertTrue(r.osrmFailed());
            assertEquals(DistanceService.haversineKm(KOLAR, MARKETS.get(0)) * 1.3, r.km().get(0), 1e-9);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void withoutOsrmEstimatesStraightLineTimesRoadFactor() {
        DistanceService service = new DistanceService(new RoutingProperties("", 1.3, 5));
        DistanceResult r = service.distances(KOLAR, MARKETS);
        assertEquals(DistanceService.ESTIMATE, r.method());
        assertFalse(r.osrmFailed());
        // Kolar to Bengaluru is about 60.7 km in a straight line
        assertEquals(60.7, DistanceService.haversineKm(KOLAR, MARKETS.get(1)), 0.5);
        assertEquals(DistanceService.haversineKm(KOLAR, MARKETS.get(1)) * 1.3, r.km().get(1), 1e-9);
    }
}
