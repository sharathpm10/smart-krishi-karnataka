package com.smartkrishi.speech;

import com.smartkrishi.common.ApiException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Turns a short Kannada text into MP3 audio with Azure Speech (text-to-speech REST API):
 *
 * POST https://{region}.tts.speech.microsoft.com/cognitiveservices/v1
 *   Ocp-Apim-Subscription-Key: {key}
 *   Content-Type: application/ssml+xml
 *   X-Microsoft-OutputFormat: audio-24khz-48kbitrate-mono-mp3
 *   body: SSML with the kn-IN neural voice
 *
 * Only the text being read (prices, market and crop names) is sent; no user details.
 * The key is never logged or returned. Answers are cached in memory, so the same summary is
 * fetched once, and each user has an hourly limit, to stay inside the free monthly quota.
 */
@Service
public class SpeechService {

    private static final Logger log = LoggerFactory.getLogger(SpeechService.class);
    static final String OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3";
    private static final int CACHE_SIZE = 200;

    private final SpeechProperties props;
    private final HttpClient http;
    private final Clock clock;
    private final Map<Long, Deque<Instant>> calls = new ConcurrentHashMap<>();
    private final Map<String, byte[]> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    public SpeechService(SpeechProperties props) {
        this.props = props;
        this.clock = Clock.systemUTC();
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(Math.max(3, props.timeoutSeconds()))).build();
    }

    public boolean available() {
        return props.cloudConfigured();
    }

    public String voice() {
        return props.voice();
    }

    public byte[] kannada(long userId, String text) {
        if (!props.cloudConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SPEECH_OFF",
                    "The online Kannada voice is not set up on this server");
        }
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TEXT_EMPTY", "Nothing to read");
        }
        if (clean.length() > props.maxChars()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TEXT_TOO_LONG", "The text is too long to read aloud");
        }
        synchronized (cache) {
            byte[] hit = cache.get(clean);
            if (hit != null) {
                return hit;   // cached answers do not count against the hourly limit
            }
        }
        countCall(userId);
        byte[] audio = callAzure(clean);
        synchronized (cache) {
            cache.put(clean, audio);
        }
        return audio;
    }

    private void countCall(long userId) {
        Instant now = clock.instant();
        Deque<Instant> q = calls.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst().isBefore(now.minus(Duration.ofHours(1)))) {
                q.pollFirst();
            }
            if (q.size() >= props.perUserPerHour()) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "SPEECH_LIMIT",
                        "Too many read-aloud requests. Please try again later");
            }
            q.addLast(now);
        }
    }

    private byte[] callAzure(String text) {
        String ssml = "<speak version='1.0' xml:lang='kn-IN'><voice xml:lang='kn-IN' name='" + xml(props.voice())
                + "'>" + xml(text) + "</voice></speak>";
        HttpRequest req = HttpRequest.newBuilder(URI.create(props.endpoint()))
                .timeout(Duration.ofSeconds(Math.max(3, props.timeoutSeconds())))
                .header("Ocp-Apim-Subscription-Key", props.azureKey().trim())
                .header("Content-Type", "application/ssml+xml")
                .header("X-Microsoft-OutputFormat", OUTPUT_FORMAT)
                .header("User-Agent", "smart-krishi")
                .POST(HttpRequest.BodyPublishers.ofString(ssml, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> res;
        try {
            res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable("interrupted");
        } catch (Exception e) {
            throw unavailable(e.getClass().getSimpleName());   // never the message: it could hold the URL or key
        }
        if (res.statusCode() == 401 || res.statusCode() == 403) {
            log.warn("Azure Speech refused the key (HTTP {}). Check AZURE_SPEECH_KEY and AZURE_SPEECH_REGION in .env.",
                    res.statusCode());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "SPEECH_KEY_REFUSED",
                    "The online Kannada voice refused the key. The admin should check the .env settings");
        }
        if (res.statusCode() == 429) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "SPEECH_QUOTA",
                    "The online Kannada voice is busy or its free quota is used up. Please try later");
        }
        if (res.statusCode() != 200 || res.body() == null || res.body().length == 0) {
            throw unavailable("HTTP " + res.statusCode());
        }
        return res.body();
    }

    private ApiException unavailable(String why) {
        log.warn("Azure Speech call failed: {}", why);
        return new ApiException(HttpStatus.BAD_GATEWAY, "SPEECH_FAILED",
                "The online Kannada voice did not answer. Please try again");
    }

    /** Escapes text for SSML (XML), so a market name can never break or change the SSML. */
    static String xml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
