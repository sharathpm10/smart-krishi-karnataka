package com.smartkrishi.transport;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/** Requests and responses for vehicles and transport requests. */
public final class TransportDtos {

    private TransportDtos() {
    }

    public record VehicleRequest(
            @NotNull(message = "REQUIRED") @Pattern(regexp = "PICKUP|MINI_TRUCK|TRUCK", message = "INVALID") String vehicleType,
            @NotBlank(message = "REQUIRED") @Size(max = 20, message = "TOO_LONG") String registrationNumber,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "500", message = "OUT_OF_RANGE") BigDecimal capacityQuintal) {
    }

    public record VehicleDto(Long id, String vehicleType, String registrationNumber, BigDecimal capacityQuintal,
                             boolean active) {
    }

    /**
     * Drop point: either a market (dropMarketId) or a custom point (dropLat + dropLng + dropLabel).
     * The rate is the requester's own figure (Rs per km per trip); the default is only a suggestion.
     */
    public record TransportRequestBody(
            @NotNull(message = "REQUIRED") @Pattern(regexp = "PICKUP|MINI_TRUCK|TRUCK", message = "INVALID") String vehicleType,
            @NotNull(message = "REQUIRED") @DecimalMin(value = "1", message = "OUT_OF_RANGE")
            @DecimalMax(value = "500", message = "OUT_OF_RANGE") BigDecimal ratePerKm,
            Long dropMarketId,
            @DecimalMin(value = "11.0", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "19.0", message = "OUT_OF_KARNATAKA") Double dropLat,
            @DecimalMin(value = "73.5", message = "OUT_OF_KARNATAKA")
            @DecimalMax(value = "79.0", message = "OUT_OF_KARNATAKA") Double dropLng,
            @Size(max = 150, message = "TOO_LONG") String dropLabel) {
    }

    public record AcceptRequest(@NotNull(message = "REQUIRED") Long vehicleId) {
    }

    /**
     * A transport request as a transporter sees it. Before accepting: village, district and
     * drop label only (no phone numbers, no exact pickup point). After accepting (a "job"):
     * names, phones, exact points and a map link.
     */
    public record TransportDto(
            Long id, Long orderId, String status, String cropNameEn, String cropNameKn, BigDecimal quantityQuintal,
            String vehicleType, int trips, BigDecimal distanceKm, String distanceMethod, BigDecimal ratePerKm,
            BigDecimal fare, String pickupLabel, String pickupDistrictEn, String pickupDistrictKn, String dropLabel,
            Instant createdAt,
            // filled only for the transporter's own jobs
            Double pickupLat, Double pickupLng, Double dropLat, Double dropLng, String farmerName, String farmerPhone,
            String buyerName, String buyerPhone, String vehicleRegistration, String directionsUrl) {
    }
}
