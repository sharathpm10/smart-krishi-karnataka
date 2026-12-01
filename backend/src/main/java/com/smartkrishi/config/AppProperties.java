package com.smartkrishi.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under "app." in application.yml.
 * Values come from environment variables / the .env file, never hardcoded secrets.
 *
 * @param corsAllowedOrigins browser origins (frontend URLs) allowed to call this API
 * @param mlServiceUrl       base URL of the Python FastAPI ML service
 * @param version            application version shown by /api/health
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(List<String> corsAllowedOrigins, String mlServiceUrl, String version) {
}
