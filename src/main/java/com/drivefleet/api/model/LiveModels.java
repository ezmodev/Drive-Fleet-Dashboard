package com.drivefleet.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the dashboard reads about tracking: live map, shifts, trips, fault codes and alerts. Times are ISO-8601. */
public final class LiveModels {

    private LiveModels() {
    }

    /** DRIVING: on a trip with a fresh position; ON_SHIFT: shift open; OFFLINE: shift open but the phone went quiet. */
    public enum LiveStatus { DRIVING, ON_SHIFT, OFFLINE, OFF_SHIFT }

    public record LiveDriver(Long driverId, String driverName, Long vehicleId, String plate, UUID shiftId,
                             UUID tripId, LiveStatus status, Instant positionAt, Double lat, Double lon, Float kmh,
                             Float hdg, Instant heartbeatAt, String bluetooth, String gps, Integer batteryPct,
                             Boolean charging, String appVersion, Integer queueSize) {
    }

    public record Alert(Long id, String type, String severity, Instant at, Long driverId, String driverName,
                        Long vehicleId, String plate, Double lat, Double lon, Double value, String code,
                        Instant acknowledgedAt) {
    }

    public record Shift(UUID id, Long driverId, String driverName, Long vehicleId, String plate, Instant startedAt,
                        Instant endedAt, int trips, double meters) {
    }

    public record Trip(UUID id, UUID shiftId, Long driverId, String driverName, Long vehicleId, String plate,
                       Instant startedAt, Instant endedAt, Double meters, Double litres, String fuelMethod,
                       Integer maxKmh, Integer harshBrakes, Integer harshAccels, Integer overSpeedCount,
                       Integer overSpeedSeconds, Integer idleSeconds, Integer score) {
    }

    public record RoutePoint(Instant t, double lat, double lon, Float kmh) {
    }

    public record TripEvent(UUID id, String type, Instant t, Double lat, Double lon, Double value,
                            Integer durationSeconds, String code) {
    }

    public record TripDetail(Trip trip, List<RoutePoint> route, List<TripEvent> events) {
    }

    public record VehicleDtc(String code, Instant firstSeenAt, Instant lastSeenAt, boolean cleared, boolean mil) {
    }
}
