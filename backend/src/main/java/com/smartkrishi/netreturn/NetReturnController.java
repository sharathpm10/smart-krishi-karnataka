package com.smartkrishi.netreturn;

import com.smartkrishi.audit.AuditService;
import com.smartkrishi.auth.CurrentUser;
import com.smartkrishi.common.ApiException;
import com.smartkrishi.netreturn.NetReturnDtos.Defaults;
import com.smartkrishi.netreturn.NetReturnDtos.EstimateRequest;
import com.smartkrishi.netreturn.NetReturnDtos.EstimateResponse;
import com.smartkrishi.netreturn.NetReturnDtos.LocationRequest;
import com.smartkrishi.netreturn.NetReturnDtos.VehiclePreset;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET  /api/net-return/defaults          starting values for the form (any logged-in user)
 * POST /api/net-return/estimate          compare markets by estimated net return (any logged-in user)
 * PUT  /api/farmer/location              a farmer saves their farm location (FARMER)
 * PUT  /api/admin/markets/{id}/location  an admin corrects a market's location (ADMIN)
 */
@RestController
public class NetReturnController {

    /**
     * DEFAULT ASSUMPTIONS. These are illustrative starting values, NOT official rates.
     * The form shows them and the farmer should replace them with local rates.
     */
    public static final List<VehiclePreset> VEHICLES = List.of(
            new VehiclePreset("PICKUP", 15, 22),      // pickup / tempo, about 1.5 tonnes
            new VehiclePreset("MINI_TRUCK", 40, 32),  // about 4 tonnes
            new VehiclePreset("TRUCK", 90, 45));      // about 9 tonnes
    static final double DEFAULT_LOADING_PER_QUINTAL = 15;
    static final double DEFAULT_MARKET_FEE_PERCENT = 0;  // often paid by the buyer; the farmer enters it if they pay
    static final double DEFAULT_COMMISSION_PERCENT = 0;
    static final double DEFAULT_OTHER_COSTS_PER_TRIP = 0;
    static final int DEFAULT_MAX_DISTANCE_KM = 200;
    static final int DEFAULT_MAX_PRICE_AGE_DAYS = 7;

    private final NetReturnService service;
    private final RoutingProperties routing;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public NetReturnController(NetReturnService service, RoutingProperties routing, JdbcTemplate jdbc,
                               AuditService audit) {
        this.service = service;
        this.routing = routing;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @GetMapping("/api/net-return/defaults")
    public Defaults defaults() {
        List<Map<String, Object>> saved = jdbc.queryForList(
                "SELECT latitude, longitude FROM farmer_profiles WHERE user_id = ? AND latitude IS NOT NULL",
                CurrentUser.id());
        Double lat = saved.isEmpty() ? null : ((Number) saved.get(0).get("latitude")).doubleValue();
        Double lng = saved.isEmpty() ? null : ((Number) saved.get(0).get("longitude")).doubleValue();
        boolean osrm = routing.osrmBaseUrl() != null && !routing.osrmBaseUrl().isBlank();
        return new Defaults(VEHICLES, DEFAULT_LOADING_PER_QUINTAL, DEFAULT_MARKET_FEE_PERCENT,
                DEFAULT_COMMISSION_PERCENT, DEFAULT_OTHER_COSTS_PER_TRIP, DEFAULT_MAX_DISTANCE_KM,
                DEFAULT_MAX_PRICE_AGE_DAYS, osrm ? DistanceService.OSRM_ROAD : DistanceService.ESTIMATE, lat, lng);
    }

    @PostMapping("/api/net-return/estimate")
    public EstimateResponse estimate(@Valid @RequestBody EstimateRequest req) {
        return service.estimate(req);
    }

    @PutMapping("/api/farmer/location")
    @Transactional
    public Map<String, Double> saveFarmerLocation(@Valid @RequestBody LocationRequest req) {
        int updated = jdbc.update("UPDATE farmer_profiles SET latitude = ?, longitude = ? WHERE user_id = ?",
                req.latitude(), req.longitude(), CurrentUser.id());
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Farmer profile not found");
        }
        return Map.of("latitude", req.latitude(), "longitude", req.longitude());
    }

    @PutMapping("/api/admin/markets/{id}/location")
    @Transactional
    public Map<String, Object> setMarketLocation(@PathVariable long id, @Valid @RequestBody LocationRequest req,
                                                 HttpServletRequest http) {
        int updated = jdbc.update(
                "UPDATE markets SET latitude = ?, longitude = ?, location_note = 'VERIFIED' WHERE id = ?",
                req.latitude(), req.longitude(), id);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MARKET_NOT_FOUND", "Market not found");
        }
        audit.log(CurrentUser.id(), AuditService.MARKET_LOCATION_CHANGED, "MARKET", id,
                req.latitude() + "," + req.longitude(), http);
        return Map.of("marketId", id, "latitude", req.latitude(), "longitude", req.longitude(), "note", "VERIFIED");
    }
}
