package com.smartkrishi.netreturn;

import com.smartkrishi.netreturn.DistanceService.DistanceResult;
import com.smartkrishi.netreturn.DistanceService.GeoPoint;
import com.smartkrishi.netreturn.NetReturnDtos.EstimateRequest;
import com.smartkrishi.netreturn.NetReturnDtos.EstimateResponse;
import com.smartkrishi.netreturn.NetReturnDtos.MarketResult;
import com.smartkrishi.netreturn.NetReturnDtos.Skipped;
import com.smartkrishi.price.PriceDtos.LatestPrices;
import com.smartkrishi.price.PriceDtos.PriceRow;
import com.smartkrishi.price.PriceQueryService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * THE NET-RETURN ESTIMATE (explainable on purpose: every number comes from a visible formula)
 *
 *   gross value      = quantity x modal price
 *   trips            = quantity / vehicle capacity, rounded UP
 *   transport cost   = trips x distance (km) x rate per km
 *   loading cost     = quantity x loading charge per quintal
 *   market fee       = gross value x market fee %
 *   commission       = gross value x commission %
 *   other costs      = trips x other costs per trip (tolls, food, ...)
 *   NET RETURN       = gross value - all costs
 *
 * Also shown: the net return if the farmer only gets the day's MIN price or gets the MAX price,
 * because the modal price is not guaranteed. This is an estimate, never a promise.
 */
@Service
public class NetReturnService {

    private record MarketPoint(long id, String code, String nameEn, String nameKn, String districtEn,
                               String districtKn, double lat, double lng, boolean approximate) {
    }

    private final PriceQueryService prices;
    private final DistanceService distances;
    private final RoutingProperties routing;
    private final JdbcTemplate jdbc;

    public NetReturnService(PriceQueryService prices, DistanceService distances, RoutingProperties routing,
                            JdbcTemplate jdbc) {
        this.prices = prices;
        this.distances = distances;
        this.routing = routing;
        this.jdbc = jdbc;
    }

    public EstimateResponse estimate(EstimateRequest req) {
        LatestPrices latest = prices.latest(req.cropId(), null); // 404 if the crop doesn't exist

        // 1. One price per market: real data before DEMO, then the most recently added row.
        Map<Long, PriceRow> priceByMarket = new LinkedHashMap<>();
        int tooOld = 0;
        for (PriceRow row : latest.rows()) {
            if (row.daysOld() > req.maxPriceAgeDays()) {
                continue;
            }
            priceByMarket.merge(row.marketId(), row, NetReturnService::better);
        }
        long marketsWithAnyPrice = latest.rows().stream().map(PriceRow::marketId).distinct().count();
        tooOld = (int) (marketsWithAnyPrice - priceByMarket.size());

        // 2. Market locations.
        List<MarketPoint> points = new ArrayList<>();
        for (Long marketId : priceByMarket.keySet()) {
            jdbc.query("""
                    SELECT m.id, m.code, m.name_en, m.name_kn, d.name_en AS d_en, d.name_kn AS d_kn,
                           m.latitude, m.longitude, m.location_note
                    FROM markets m JOIN districts d ON d.id = m.district_id
                    WHERE m.id = ? AND m.latitude IS NOT NULL AND m.longitude IS NOT NULL
                    """, rs -> {
                points.add(new MarketPoint(rs.getLong("id"), rs.getString("code"), rs.getString("name_en"),
                        rs.getString("name_kn"), rs.getString("d_en"), rs.getString("d_kn"),
                        rs.getDouble("latitude"), rs.getDouble("longitude"),
                        !"VERIFIED".equals(rs.getString("location_note"))));
            }, marketId);
        }

        // 3. Distances (OSRM road distance, or estimate).
        GeoPoint origin = new GeoPoint(req.originLat(), req.originLng());
        DistanceResult dist = distances.distances(origin,
                points.stream().map(p -> new GeoPoint(p.lat(), p.lng())).toList());

        // 4. Costs for each market within reach.
        double q = req.quantityQuintal();
        int trips = (int) Math.ceil(q / req.vehicleCapacityQuintal() - 1e-9);
        List<MarketResult> results = new ArrayList<>();
        int tooFar = 0;
        int noRoad = 0;
        for (int i = 0; i < points.size(); i++) {
            MarketPoint m = points.get(i);
            Double km = dist.km().get(i);
            if (km == null) {
                noRoad++;
                continue;
            }
            if (km > req.maxDistanceKm()) {
                tooFar++;
                continue;
            }
            PriceRow p = priceByMarket.get(m.id());
            double modal = p.modalPrice().doubleValue();
            double gross = q * modal;
            double transport = trips * km * req.transportRatePerKm();
            double loading = q * req.loadingPerQuintal();
            double fee = gross * req.marketFeePercent() / 100.0;
            double commission = gross * req.commissionPercent() / 100.0;
            double other = trips * req.otherCostsPerTrip();
            double total = transport + loading + fee + commission + other;
            double net = gross - total;
            double pct = (req.marketFeePercent() + req.commissionPercent()) / 100.0;
            double fixed = transport + loading + other;
            double netMin = q * p.minPrice().doubleValue() * (1 - pct) - fixed;
            double netMax = q * p.maxPrice().doubleValue() * (1 - pct) - fixed;
            results.add(new MarketResult(m.id(), m.code(), m.nameEn(), m.nameKn(), m.districtEn(), m.districtKn(),
                    m.approximate(), m.lat(), m.lng(), Math.round(km * 10) / 10.0,
                    p.priceDate(), p.daysOld(), p.variety(), p.sourceCode(), p.demo(),
                    Math.round(p.minPrice().doubleValue()), Math.round(modal), Math.round(p.maxPrice().doubleValue()),
                    trips, Math.round(gross), Math.round(transport), Math.round(loading), Math.round(fee),
                    Math.round(commission), Math.round(other), Math.round(total), Math.round(net),
                    Math.round(net / q), Math.round(netMin), Math.round(netMax), 0));
        }

        // 5. Highest estimated net return first; compare each with the nearest market.
        MarketResult nearest = results.stream().min(Comparator.comparingDouble(MarketResult::distanceKm)).orElse(null);
        List<MarketResult> ranked = results.stream()
                .map(r -> nearest == null ? r : withDifference(r, r.netReturn() - nearest.netReturn()))
                .sorted(Comparator.comparingLong(MarketResult::netReturn).reversed()
                        .thenComparingDouble(MarketResult::distanceKm))
                .toList();

        return new EstimateResponse(req.cropId(), latest.cropNameEn(), latest.cropNameKn(), q, req,
                dist.method(), routing.roadFactor(), dist.osrmFailed(), latest.today(), ranked,
                new Skipped(tooOld, tooFar, noRoad), nearest == null ? null : nearest.marketId(),
                ranked.stream().anyMatch(MarketResult::demo));
    }

    /** Prefer real data over DEMO; otherwise the row added most recently. */
    private static PriceRow better(PriceRow a, PriceRow b) {
        if (a.demo() != b.demo()) {
            return a.demo() ? b : a;
        }
        return b.addedAt().isAfter(a.addedAt()) ? b : a;
    }

    private static MarketResult withDifference(MarketResult r, long diff) {
        return new MarketResult(r.marketId(), r.marketCode(), r.marketNameEn(), r.marketNameKn(), r.districtNameEn(),
                r.districtNameKn(), r.locationApproximate(), r.latitude(), r.longitude(), r.distanceKm(), r.priceDate(), r.priceDaysOld(),
                r.variety(), r.sourceCode(), r.demo(), r.minPrice(), r.modalPrice(), r.maxPrice(), r.trips(),
                r.grossValue(), r.transportCost(), r.loadingCost(), r.marketFee(), r.commission(), r.otherCosts(),
                r.totalCosts(), r.netReturn(), r.netPerQuintal(), r.netIfMinPrice(), r.netIfMaxPrice(), diff);
    }
}
