package com.smartkrishi.netreturn;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under "app.routing." in application.yml.
 *
 * @param osrmBaseUrl OSRM server for real road distances, e.g. http://localhost:5000.
 *                    Empty = no OSRM: distances are estimated (straight line x roadFactor).
 * @param roadFactor  roads are longer than a straight line; 1.3 is a common rough factor
 * @param timeoutSeconds how long to wait for OSRM before falling back to the estimate
 */
@ConfigurationProperties(prefix = "app.routing")
public record RoutingProperties(String osrmBaseUrl, double roadFactor, int timeoutSeconds) {
}
