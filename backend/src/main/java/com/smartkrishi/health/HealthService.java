package com.smartkrishi.health;

import com.smartkrishi.config.AppProperties;
import com.smartkrishi.health.HealthResponse.ComponentStatus;
import java.net.http.HttpClient;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Checks the backend and its dependencies.
 * A dependency being DOWN never crashes the backend; it is reported honestly instead.
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);

    private final DataSource dataSource;
    private final AppProperties props;
    private final RestClient mlClient;

    public HealthService(DataSource dataSource, AppProperties props) {
        this.dataSource = dataSource;
        this.props = props;
        // Short timeouts: a slow ML service must not make the health check hang.
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.mlClient = RestClient.builder().baseUrl(props.mlServiceUrl()).requestFactory(factory).build();
    }

    public HealthResponse check() {
        return new HealthResponse(
                "UP",
                "smart-krishi-backend",
                props.version(),
                Instant.now(),
                checkDatabase(),
                checkMlService());
    }

    ComponentStatus checkDatabase() {
        try (Connection connection = dataSource.getConnection()) {
            if (!connection.isValid(2)) {
                return ComponentStatus.down("Connection is not valid");
            }
            DatabaseMetaData meta = connection.getMetaData();
            return ComponentStatus.up(meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());
        } catch (Exception e) {
            log.warn("Database health check failed: {}", e.getMessage());
            return ComponentStatus.down("Cannot connect to the database. Check that MySQL is running and the .env values are correct.");
        }
    }

    ComponentStatus checkMlService() {
        try {
            Map<?, ?> body = mlClient.get().uri("/health").retrieve().body(Map.class);
            if (body == null || !"UP".equals(body.get("status"))) {
                return ComponentStatus.down("ML service answered but did not report UP");
            }
            return ComponentStatus.up(body.get("service") + " v" + body.get("version"));
        } catch (Exception e) {
            // The ML service is optional: the core platform must work without it.
            return ComponentStatus.down("ML service not reachable at " + props.mlServiceUrl() + " (needed only for forecasts and price checks)");
        }
    }
}
