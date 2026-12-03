package com.smartkrishi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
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

/**
 * The optional online Kannada voice, against a FAKE Azure Speech server inside the test
 * (no internet, no real key).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SpeechIntegrationTest {

    private static final String FAKE_KEY = "fake-azure-key-0000000000000000";
    private static final byte[] FAKE_MP3 = {0x49, 0x44, 0x33, 0x04, 0x00, 0x01, 0x02};
    private static final List<Map<String, String>> CALLS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger CODE = new AtomicInteger(200);
    private static final HttpServer SERVER = start();

    private static HttpServer start() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/cognitiveservices/v1", ex -> {
                CALLS.add(Map.of(
                        "method", ex.getRequestMethod(),
                        "key", String.valueOf(ex.getRequestHeaders().getFirst("Ocp-Apim-Subscription-Key")),
                        "type", String.valueOf(ex.getRequestHeaders().getFirst("Content-Type")),
                        "format", String.valueOf(ex.getRequestHeaders().getFirst("X-Microsoft-OutputFormat")),
                        "body", new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
                int code = CODE.get();
                byte[] b = code == 200 ? FAKE_MP3 : new byte[0];
                ex.sendResponseHeaders(code, b.length == 0 ? -1 : b.length);
                if (b.length > 0) {
                    ex.getResponseBody().write(b);
                }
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
        r.add("app.speech.azure-key", () -> FAKE_KEY);
        r.add("app.speech.azure-region", () -> "centralindia");
        r.add("app.speech.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
        r.add("app.speech.per-user-per-hour", () -> 3);
        r.add("app.speech.max-chars", () -> 200);
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @Autowired
    private MockMvc mvc;

    private String token(String phone) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName":"Voice Tester","phone":"%s","password":"Krishi2026","role":"FARMER",
                         "districtId":20,"preferredLanguage":"kn","village":"Malur"}
                        """.formatted(phone)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    private static String json(String text) {
        return "{\"text\":\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
    }

    @Test
    @Order(1)
    void kannadaTextBecomesAudio_withEscapedSsml_andTheKeyIsNeverReturned() throws Exception {
        String t = token("9877700001");
        mvc.perform(get("/api/speech/status").header("Authorization", t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kannadaCloud").value(true))
                .andExpect(jsonPath("$.voice").value("kn-IN-SapnaNeural"));

        String text = "ಟೊಮೆಟೊ ಬೆಲೆಗಳು. 1. ಕೋಲಾರ <APMC> & 'ಸಂತೆ'";
        String out = mvc.perform(post("/api/speech/kannada").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(json(text)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("audio/mpeg"))
                .andExpect(content().bytes(FAKE_MP3))
                .andReturn().getResponse().getContentAsString();
        assertThat(out).doesNotContain(FAKE_KEY);

        Map<String, String> call = CALLS.get(0);
        assertThat(call.get("method")).isEqualTo("POST");
        assertThat(call.get("key")).isEqualTo(FAKE_KEY);
        assertThat(call.get("type")).startsWith("application/ssml+xml");
        assertThat(call.get("format")).isEqualTo("audio-24khz-48kbitrate-mono-mp3");
        assertThat(call.get("body"))
                .contains("xml:lang='kn-IN'", "name='kn-IN-SapnaNeural'", "ಟೊಮೆಟೊ ಬೆಲೆಗಳು")
                .contains("&lt;APMC&gt; &amp; &apos;ಸಂತೆ&apos;")
                .doesNotContain("<APMC>");

        // the same text again comes from the cache: Azure is not called a second time
        mvc.perform(post("/api/speech/kannada").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(json(text)))
                .andExpect(status().isOk());
        assertThat(CALLS).hasSize(1);
    }

    @Test
    @Order(2)
    void checksLoginLengthAndTheHourlyLimit() throws Exception {
        mvc.perform(post("/api/speech/kannada").contentType(MediaType.APPLICATION_JSON).content(json("ನಮಸ್ಕಾರ")))
                .andExpect(status().isUnauthorized());
        String t = token("9877700002");
        mvc.perform(post("/api/speech/kannada").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(json("   ")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TEXT_EMPTY"));
        mvc.perform(post("/api/speech/kannada").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(json("ಅ".repeat(201))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TEXT_TOO_LONG"));
        for (int i = 1; i <= 3; i++) {
            mvc.perform(post("/api/speech/kannada").header("Authorization", t)
                            .contentType(MediaType.APPLICATION_JSON).content(json("ಸಂಖ್ಯೆ " + i)))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/speech/kannada").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(json("ಸಂಖ್ಯೆ 4")))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("SPEECH_LIMIT"));
    }

    @Test
    @Order(3)
    void aRefusedKeyIsExplainedWithoutShowingIt() throws Exception {
        CODE.set(401);
        String t = token("9877700003");
        String body = mvc.perform(post("/api/speech/kannada").header("Authorization", t)
                        .contentType(MediaType.APPLICATION_JSON).content(json("ಹೊಸ ಪಠ್ಯ")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("SPEECH_KEY_REFUSED"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(FAKE_KEY);
        CODE.set(200);
    }
}
