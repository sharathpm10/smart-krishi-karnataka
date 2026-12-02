package com.smartkrishi.netreturn;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/** Request and response of the net-return calculator. Money is in whole rupees. */
public final class NetReturnDtos {

    private NetReturnDtos() {
    }

    /**
     * Everything the farmer tells us. Every cost assumption is sent by the user (the form is
     * pre-filled with defaults), so the result can always be explained line by line.
     */
    public record EstimateRequest(
            @NotNull(message = "REQUIRED") Long cropId,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0.1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "1000", message = "OUT_OF_RANGE") Double quantityQuintal,
            // Where the crop starts from (Karnataka roughly lies between these limits)
            @NotNull(message = "REQUIRED") @DecimalMin(value = "11.0", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "19.0", message = "OUT_OF_KARNATAKA") Double originLat,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "73.5", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "79.0", message = "OUT_OF_KARNATAKA") Double originLng,
            // Vehicle and costs
            @NotNull(message = "REQUIRED") @DecimalMin(value = "1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "300", message = "OUT_OF_RANGE") Double vehicleCapacityQuintal,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0", message = "OUT_OF_RANGE")
            @DecimalMax(value = "500", message = "OUT_OF_RANGE") Double transportRatePerKm,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0", message = "OUT_OF_RANGE")
            @DecimalMax(value = "500", message = "OUT_OF_RANGE") Double loadingPerQuintal,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0", message = "OUT_OF_RANGE")
            @DecimalMax(value = "20", message = "OUT_OF_RANGE") Double marketFeePercent,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0", message = "OUT_OF_RANGE")
            @DecimalMax(value = "20", message = "OUT_OF_RANGE") Double commissionPercent,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "0", message = "OUT_OF_RANGE")
            @DecimalMax(value = "1000000", message = "OUT_OF_RANGE") Double otherCostsPerTrip,
            // Which markets to include
            @NotNull(message = "REQUIRED") @Min(value = 10, message = "OUT_OF_RANGE")
            @Max(value = 1000, message = "OUT_OF_RANGE") Integer maxDistanceKm,
            @NotNull(message = "REQUIRED") @Min(value = 1, message = "OUT_OF_RANGE")
            @Max(value = 30, message = "OUT_OF_RANGE") Integer maxPriceAgeDays) {
    }

    /** One line of the cost breakdown. */
    public record MarketResult(
            Long marketId, String marketCode, String marketNameEn, String marketNameKn,
            String districtNameEn, String districtNameKn, boolean locationApproximate,
            double latitude, double longitude, // for the map
            double distanceKm,
            // the price used
            LocalDate priceDate, long priceDaysOld, String variety, String sourceCode, boolean demo,
            long minPrice, long modalPrice, long maxPrice,
            // the calculation
            int trips, long grossValue, long transportCost, long loadingCost, long marketFee, long commission,
            long otherCosts, long totalCosts, long netReturn, long netPerQuintal,
            long netIfMinPrice, long netIfMaxPrice,
            long differenceVsNearest) {
    }

    public record Skipped(int noPriceRecently, int tooFar, int noRoad) {
    }

    public record EstimateResponse(
            Long cropId, String cropNameEn, String cropNameKn, double quantityQuintal,
            EstimateRequest assumptions,
            String distanceMethod, double roadFactor, boolean osrmFailed,
            LocalDate today,
            List<MarketResult> results, Skipped skipped, Long nearestMarketId, boolean anyDemo) {
    }

    /** A vehicle preset: the form fills capacity and rate from it, and the user can change both. */
    public record VehiclePreset(String code, double capacityQuintal, double ratePerKm) {
    }

    public record Defaults(List<VehiclePreset> vehicles, double loadingPerQuintal, double marketFeePercent,
                           double commissionPercent, double otherCostsPerTrip, int maxDistanceKm,
                           int maxPriceAgeDays, String distanceMethod, Double savedLat, Double savedLng) {
    }

    public record LocationRequest(
            @NotNull(message = "REQUIRED") @DecimalMin(value = "11.0", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "19.0", message = "OUT_OF_KARNATAKA") Double latitude,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "73.5", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "79.0", message = "OUT_OF_KARNATAKA") Double longitude) {
    }
}
