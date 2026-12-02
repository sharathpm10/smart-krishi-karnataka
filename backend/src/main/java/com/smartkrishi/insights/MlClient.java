package com.smartkrishi.insights;

import com.smartkrishi.common.ApiException;
import com.smartkrishi.config.AppProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Calls the Python ML service. If it is not running, the user gets a clear
 * "ML_UNAVAILABLE" message; the rest of the platform keeps working.
 */
@Component
public class MlClient {

    private static final Logger log = LoggerFactory.getLogger(MlClient.class);
    private final RestClient client;
    private final String baseUrl;

    public MlClient(AppProperties props) {
        // HTTP/1.1 on purpose: uvicorn refuses the HTTP/2 upgrade the JDK client tries by default,
        // and the request body is then lost.
        this.baseUrl = props.mlServiceUrl();
        HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> post(String path, Object body) {
        try {
            Map<String, Object> result = client.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(Map.class);
            if (result == null) {
                throw new IllegalStateException("empty answer");
            }
            return result;
        } catch (RuntimeException e) {
            log.warn("ML service call {} failed: {}", path, e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ML_UNAVAILABLE",
                    "The ML service is not running at " + baseUrl);
        }
    }
}
