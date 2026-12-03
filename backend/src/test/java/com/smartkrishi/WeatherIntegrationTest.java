package com.smartkrishi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** District weather, against a FAKE Open-Meteo server inside the test (no internet). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WeatherIntegrationTest {

    // Shaped like a real Open-Meteo answer. Day 3 has 8 mm (rain), day 5 has 26 mm (heavy rain),
    // day 6 has only 1 mm but an 80% chance (rain), day 7 has no numbers at all.
    private static final String ANSWER = """
            {"latitude":13.125,"longitude":78.125,"timezone":"Asia/Kolkata","timezone_abbreviation":"GMT+5:30",
             "daily_units":{"time":"iso8601","precipitation_sum":"mm"},
             "daily":{"time":["2026-12-03","2026-12-04","2026-12-05","2026-12-06","2026-12-07","2026-12-08","2026-12-09"],
              "weather_code":[1,2,61,3,65,80,null],
              "temperature_2m_max":[28.1,29.0,25.4,27.0,23.2,26.0,null],
              "temperature_2m_min":[17.2,18.0,18.9,17.5,19.0,18.1,null],
              "precipitation_sum":[0.0,0.2,8.0,0.0,26.4,1.0,null],
              "precipitation_probability_max":[5,10,75,20,95,80,null],
              "wind_speed_10m_max":[12.0,10.5,18.2,9.0,30.1,14.0,null]}}
            """;
    private static final List<String> CALLS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger CODE = new AtomicInteger(200);
    private static final HttpServer SERVER = start();

    private static HttpServer start() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/v1/forecast", ex -> {
                CALLS.add(ex.getRequestURI().toString());
                int code = CODE.get();
                byte[] b = (code == 200 ? ANSWER : "{\"error\":true}").getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(code, b.length);
                ex.getResponseBody().write(b);
                ex.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("app.weather.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @Autowired
    private MockMvc mvc;

    private String token(String phone) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Weather Tester","phone":"%s","password":"Krishi2026","role":"FARMER",
                         "districtId":20,"preferredLanguage":"kn","village":"Malur"}
                        """.formatted(phone)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    @Test
    @Order(1)
    void districtForecast_marksRainAndHeavyRain_andIsCached() throws Exception {
        String t = token("9877800001");
        mvc.perform(get("/api/weather/district/20").header("Authorization", t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeEn").value("Kolar"))
                .andExpect(jsonPath("$.placeKn").value("ಕೋಲಾರ"))
                .andExpect(jsonPath("$.source").value("Open-Meteo"))
                .andExpect(jsonPath("$.days.length()").value(7))
                .andExpect(jsonPath("$.days[0].date").value("2026-12-03"))
                .andExpect(jsonPath("$.days[0].rain").value(false))
                .andExpect(jsonPath("$.days[2].rain").value(true))
                .andExpect(jsonPath("$.days[2].heavyRain").value(false))
                .andExpect(jsonPath("$.days[4].heavyRain").value(true))
                .andExpect(jsonPath("$.days[5].rain").value(true))      // only 1 mm, but 80% chance
                .andExpect(jsonPath("$.days[6].tempMax").doesNotExist())
                .andExpect(jsonPath("$.days[6].rain").value(false))
                .andExpect(jsonPath("$.firstRainDay").value("2026-12-05"))
                .andExpect(jsonPath("$.rainDays").value(3));

        assertThat(CALLS).hasSize(1);
        assertThat(CALLS.get(0)).contains("latitude=13.14", "longitude=78.13", "forecast_days=7",
                "timezone=Asia%2FKolkata", "precipitation_sum");

        // a second farmer in the same district: answered from the cache, Open-Meteo is not asked again
        mvc.perform(get("/api/weather/district/20").header("Authorization", token("9877800002")))
                .andExpect(status().isOk());
        assertThat(CALLS).hasSize(1);
    }

    @Test
    @Order(2)
    void pointForecast_staysInsideKarnataka_andNeedsLogin() throws Exception {
        String t = token("9877800003");
        mvc.perform(get("/api/weather/point?lat=15.85&lng=74.50").header("Authorization", t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeEn").doesNotExist())
                .andExpect(jsonPath("$.latitude").value(15.85));
        mvc.perform(get("/api/weather/point?lat=28.6&lng=77.2").header("Authorization", t))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OUT_OF_KARNATAKA"));
        mvc.perform(get("/api/weather/district/999").header("Authorization", t))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/weather/district/20")).andExpect(status().isUnauthorized());
    }

    @Test
    @Order(3)
    void whenOpenMeteoFails_theAppSaysSoInsteadOfInventingWeather() throws Exception {
        CODE.set(500);
        String t = token("9877800004");
        mvc.perform(get("/api/weather/point?lat=12.30&lng=76.64").header("Authorization", t))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("WEATHER_FAILED"));
        CODE.set(429);
        mvc.perform(get("/api/weather/point?lat=12.31&lng=76.64").header("Authorization", t))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("WEATHER_BUSY"));
        CODE.set(200);
    }
}
