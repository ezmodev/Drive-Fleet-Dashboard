package com.drivefleet.api.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Fuel fill-ups: what the driver app or the dashboard sends, and what the dashboard reads. */
public final class FuelModels {

    private FuelModels() {
    }

    /**
     * A fill-up. The id is made by the sender (phone or dashboard), so sending it again is safe. Times are epoch ms.
     * The driver app may leave vehicleId out (its current vehicle) and never sends driverId; the dashboard must send
     * vehicleId and may send driverId.
     */
    public record FillupRequest(@NotNull UUID id,
                                Long vehicleId,
                                Long driverId,
                                @NotNull Long filledAt,
                                @NotNull @DecimalMin("0.5") @DecimalMax("2000") Double litres,
                                @DecimalMin("0") @DecimalMax("10000000") Double amount,
                                @Min(0) @Max(5_000_000) Integer odometerKm,
                                Boolean fullTank,
                                @Size(max = 80) String station,
                                @Size(max = 300) String note,
                                @DecimalMin("-90") @DecimalMax("90") Double lat,
                                @DecimalMin("-180") @DecimalMax("180") Double lon) {
    }

    /**
     * How the paid litres compare with what the engine measured.
     * status: OK, GAP (paid more than measured by over the company's fuel gap %), or UNKNOWN (nothing to compare).
     *
     * @param sinceAt          the previous fill-up of the vehicle; engine litres are counted from there
     * @param engineLitres     fuel the trips measured since the previous fill-up (both must be full-tank fill-ups)
     * @param tripsWithoutFuel trips in that time with no fuel measurement (the engine check is skipped if any)
     * @param tankRiseLitres   how much the tank level rose around the fill-up (OBD fuel level x tank size)
     * @param gapLitres        litres paid for beyond what was measured, when status is GAP
     */
    public record FuelCheck(String status, Instant sinceAt, Double engineLitres, Double meters,
                            Integer tripsWithoutFuel, Double tankRiseLitres, Double gapLitres) {
    }

    public record Fillup(UUID id, Long vehicleId, String plate, Long driverId, String driverName, Instant filledAt,
                         double litres, Double amount, Double pricePerLitre, Integer odometerKm, boolean fullTank,
                         String station, String note, Double lat, Double lon, String source, boolean hasReceipt,
                         Instant receivedAt, FuelCheck check) {
    }

    /** One vehicle over the chosen days: fuel paid for and fuel the engine measured. */
    public record VehicleFuel(Long vehicleId, String plate, int fillups, double litres, double amount,
                              double engineLitres, double km) {
    }

    public record FuelReport(int gapPct, List<Fillup> fillups, List<VehicleFuel> vehicles) {
    }
}
