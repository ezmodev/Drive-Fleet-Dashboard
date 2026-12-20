package com.drivefleet.api.service;

import com.drivefleet.api.dao.VehicleDao;
import com.drivefleet.api.entity.Driver;
import com.drivefleet.api.exception.ResourceExists;
import com.drivefleet.api.exception.UnprocessableException;
import com.drivefleet.api.exception.ValidationException;
import com.drivefleet.api.model.driverapp.TrackingModels.*;
import com.drivefleet.api.service.live.LiveService;
import com.drivefleet.api.util.Sql;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Stores what the driver app sends while a driver works: shifts, trips, telemetry batches, fault codes and heartbeats.
 * <p>
 * Every write carries an id made on the phone, so sending it again is answered as a duplicate and changes nothing.
 * The phone may send queued data late (after the shift ended, or hours later after being offline), so times are
 * checked against the shift's own start and end, never against whether the shift is still open.
 */
@Service
@RequiredArgsConstructor
public class TrackingService {

    public static final String UNKNOWN_SHIFT = "UNKNOWN_SHIFT";
    public static final String UNKNOWN_TRIP = "UNKNOWN_TRIP";
    public static final String UNKNOWN_VEHICLE = "UNKNOWN_VEHICLE";
    public static final String OUTSIDE_SHIFT = "OUTSIDE_SHIFT";

    /** Phone clocks may run a little ahead of the server's. */
    static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    /** Data this close to the shift's start or end still belongs to it. */
    static final Duration SHIFT_EDGE = Duration.ofMinutes(2);
    static final Instant EARLIEST = Instant.parse("2025-01-01T00:00:00Z");

    record ShiftRow(UUID id, long driverId, Long vehicleId, Instant startedAt, Instant endedAt) {

        boolean covers(Instant t, Instant now) {
            Instant from = startedAt.minus(SHIFT_EDGE);
            Instant to = endedAt != null ? endedAt.plus(SHIFT_EDGE) : now.plus(CLOCK_SKEW);
            return !t.isBefore(from) && !t.isAfter(to);
        }
    }

    record TripRow(UUID id, UUID shiftId, long driverId, Long vehicleId, Instant startedAt, Instant summarizedAt) {
    }

    private final JdbcTemplate jdbc;
    private final DriverAppService driverAppService;
    private final VehicleDao vehicleDao;
    private final AlertService alertService;
    private final LiveService liveService;

    // ---------------------------------------------------------------- shifts

    @Transactional
    public Accepted startShift(ShiftStart request) {
        Driver driver = driverAppService.currentDriver();
        Long companyId = driver.getCompany().getId();
        Optional<ShiftRow> existing = shift(request.id());
        if (existing.isPresent()) {
            return duplicateOf(existing.get().driverId(), driver);
        }
        Instant startedAt = time(request.startedAt(), "startedAt");
        Long vehicleId = vehicle(companyId, request.vehicleId());

        // a shift the phone never ended (app reinstalled, phone lost) ends where the new one starts
        jdbc.update("""
                update shift set ended_at = ? where driver_id = ? and ended_at is null and started_at <= ?""",
                Sql.ts(startedAt), driver.getId(), Sql.ts(startedAt));
        int inserted = jdbc.update("""
                        insert into shift (id, company_id, driver_id, vehicle_id, started_at) values (?, ?, ?, ?, ?)
                        on conflict (id) do nothing""",
                request.id(), companyId, driver.getId(), vehicleId, Sql.ts(startedAt));
        if (inserted == 0) {
            return Accepted.DUPLICATE;
        }
        jdbc.update("""
                        insert into driver_live (driver_id, company_id, shift_id, vehicle_id, heartbeat_at)
                        values (?, ?, ?, ?, ?)
                        on conflict (driver_id) do update
                           set shift_id = excluded.shift_id, trip_id = null, offline_alerted = false,
                               vehicle_id = coalesce(excluded.vehicle_id, driver_live.vehicle_id),
                               heartbeat_at = greatest(driver_live.heartbeat_at, excluded.heartbeat_at)""",
                driver.getId(), companyId, request.id(), vehicleId, Sql.ts(startedAt));
        liveService.publishDriver(companyId, driver.getId());
        return Accepted.NEW;
    }

    @Transactional
    public Accepted endShift(UUID id, ShiftEnd request) {
        Driver driver = driverAppService.currentDriver();
        ShiftRow shift = ownShift(driver, id);
        if (shift.endedAt() != null) {
            return Accepted.DUPLICATE;
        }
        Instant endedAt = time(request.endedAt(), "endedAt");
        if (endedAt.isBefore(shift.startedAt())) {
            throw new ValidationException("endedAt is before startedAt");
        }
        jdbc.update("update shift set ended_at = ? where id = ?", Sql.ts(endedAt), id);
        // trips the phone did not end yet end with the shift; their summary may still come
        jdbc.update("update trip set ended_at = ? where shift_id = ? and ended_at is null", Sql.ts(endedAt), id);
        jdbc.update("update driver_live set shift_id = null, trip_id = null where driver_id = ? and shift_id = ?",
                driver.getId(), id);
        liveService.publishDriver(driver.getCompany().getId(), driver.getId());
        return Accepted.NEW;
    }

    // ---------------------------------------------------------------- trips

    @Transactional
    public Accepted startTrip(TripStart request) {
        Driver driver = driverAppService.currentDriver();
        Long companyId = driver.getCompany().getId();
        Optional<TripRow> existing = trip(request.id());
        if (existing.isPresent()) {
            return duplicateOf(existing.get().driverId(), driver);
        }
        ShiftRow shift = ownShift(driver, request.shiftId());
        Instant startedAt = time(request.startedAt(), "startedAt");
        if (!shift.covers(startedAt, Instant.now())) {
            throw new UnprocessableException(OUTSIDE_SHIFT);
        }
        Long vehicleId = request.vehicleId() != null ? vehicle(companyId, request.vehicleId()) : shift.vehicleId();
        int inserted = jdbc.update("""
                        insert into trip (id, company_id, shift_id, driver_id, vehicle_id, started_at)
                        values (?, ?, ?, ?, ?, ?)
                        on conflict (id) do nothing""",
                request.id(), companyId, shift.id(), driver.getId(), vehicleId, Sql.ts(startedAt));
        if (inserted == 0) {
            return Accepted.DUPLICATE;
        }
        jdbc.update("""
                        update driver_live set trip_id = ?, vehicle_id = coalesce(?, vehicle_id)
                         where driver_id = ? and shift_id = ?""",
                request.id(), vehicleId, driver.getId(), shift.id());
        liveService.publishDriver(companyId, driver.getId());
        return Accepted.NEW;
    }

    @Transactional
    public Accepted endTrip(UUID id, TripEnd request) {
        Driver driver = driverAppService.currentDriver();
        TripRow trip = trip(id).filter(t -> t.driverId() == driver.getId())
                .orElseThrow(() -> new UnprocessableException(UNKNOWN_TRIP));
        if (trip.summarizedAt() != null) {
            return Accepted.DUPLICATE;
        }
        Instant endedAt = time(request.endedAt(), "endedAt");
        if (endedAt.isBefore(trip.startedAt())) {
            throw new ValidationException("endedAt is before startedAt");
        }
        jdbc.update("""
                        update trip set ended_at = ?, meters = ?, litres = ?, fuel_method = ?, max_kmh = ?,
                                        harsh_brakes = ?, harsh_accels = ?, over_speed_count = ?,
                                        over_speed_seconds = ?, idle_seconds = ?, score = ?, summarized_at = now()
                         where id = ?""",
                Sql.ts(endedAt), request.meters(), request.litres(), request.fuelMethod(), request.maxKmh(),
                request.harshBrakes(), request.harshAccels(), request.overSpeedCount(), request.overSpeedSeconds(),
                request.idleSeconds(), request.score(), id);
        if (jdbc.update("update driver_live set trip_id = null where driver_id = ? and trip_id = ?",
                driver.getId(), id) > 0) {
            liveService.publishDriver(driver.getCompany().getId(), driver.getId());
        }
        return Accepted.NEW;
    }

    // ---------------------------------------------------------------- telemetry

    @Transactional
    public Accepted batch(Batch batch) {
        Driver driver = driverAppService.currentDriver();
        Long companyId = driver.getCompany().getId();
        if (exists("select count(*) from telemetry_batch where id = ?", batch.batchId())) {
            return Accepted.DUPLICATE;
        }
        ShiftRow shift = ownShift(driver, batch.shiftId());
        if (batch.tripId() != null && trip(batch.tripId())
                .filter(t -> t.driverId() == driver.getId() && t.shiftId().equals(shift.id())).isEmpty()) {
            throw new UnprocessableException(UNKNOWN_TRIP);
        }
        Long vehicleId = batch.vehicleId() != null ? vehicle(companyId, batch.vehicleId()) : shift.vehicleId();
        List<Point> points = orEmpty(batch.points());
        List<ObdReading> obd = orEmpty(batch.obd());
        List<Event> events = orEmpty(batch.events());

        Instant now = Instant.now();
        boolean outside = Stream.of(points.stream().map(Point::t), obd.stream().map(ObdReading::t),
                        events.stream().map(Event::t))
                .flatMap(s -> s)
                .anyMatch(t -> !shift.covers(Instant.ofEpochMilli(t), now));
        if (outside) {
            throw new UnprocessableException(OUTSIDE_SHIFT);
        }

        int inserted = jdbc.update("""
                        insert into telemetry_batch (id, company_id, shift_id, points, obd, events)
                        values (?, ?, ?, ?, ?, ?) on conflict (id) do nothing""",
                batch.batchId(), companyId, shift.id(), points.size(), obd.size(), events.size());
        if (inserted == 0) {
            return Accepted.DUPLICATE;
        }

        jdbc.batchUpdate("""
                        insert into gps_point (company_id, shift_id, trip_id, vehicle_id, t, lat, lon, kmh, acc, hdg)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                points.stream().map(p -> new Object[]{companyId, shift.id(), batch.tripId(), vehicleId, Sql.ms(p.t()),
                        p.lat(), p.lon(), p.kmh(), p.acc(), p.hdg()}).toList());
        jdbc.batchUpdate("""
                        insert into obd_reading (company_id, shift_id, trip_id, vehicle_id, t, rpm, kmh, coolant_c,
                                                 volts, lph, fuel_pct)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                obd.stream().map(o -> new Object[]{companyId, shift.id(), batch.tripId(), vehicleId, Sql.ms(o.t()),
                        o.rpm(), o.kmh(), o.coolantC(), o.volts(), o.lph(), o.fuelPct()}).toList());
        for (Event e : events) {
            int stored = jdbc.update("""
                            insert into driving_event (id, company_id, shift_id, trip_id, driver_id, vehicle_id, type,
                                                       t, lat, lon, value, duration_seconds, code)
                            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) on conflict (id) do nothing""",
                    e.id(), companyId, shift.id(), batch.tripId(), driver.getId(), vehicleId, e.type(), Sql.ms(e.t()),
                    e.lat(), e.lon(), e.value(), e.durationSeconds(), e.code());
            if (stored > 0) {
                alertService.fromEvent(companyId, driver.getId(), vehicleId, e.id(), e.type(),
                        Instant.ofEpochMilli(e.t()), e.lat(), e.lon(), e.value(), e.code());
            }
        }

        points.stream().max(Comparator.comparingLong(Point::t)).ifPresent(last -> {
            jdbc.update("""
                            insert into driver_live (driver_id, company_id, vehicle_id, position_at, lat, lon, kmh, hdg)
                            values (?, ?, ?, ?, ?, ?, ?, ?)
                            on conflict (driver_id) do update
                               set position_at = excluded.position_at, lat = excluded.lat, lon = excluded.lon,
                                   kmh = excluded.kmh, hdg = excluded.hdg, offline_alerted = false,
                                   vehicle_id = coalesce(excluded.vehicle_id, driver_live.vehicle_id)
                             where driver_live.position_at is null or driver_live.position_at < excluded.position_at""",
                    driver.getId(), companyId, vehicleId, Sql.ms(last.t()), last.lat(), last.lon(), last.kmh(),
                    last.hdg());
            liveService.publishDriver(companyId, driver.getId());
        });
        return Accepted.NEW;
    }

    // ---------------------------------------------------------------- fault codes

    /** Codes are kept per vehicle; a code that is new (or came back after being cleared) raises an alert. */
    @Transactional
    public Accepted dtcs(DtcReport report) {
        Driver driver = driverAppService.currentDriver();
        Long companyId = driver.getCompany().getId();
        Long vehicleId = vehicle(companyId, report.vehicleId());
        Instant t = time(report.t(), "t");
        Map<String, Boolean> clearedBefore = new HashMap<>();
        jdbc.query("select code, cleared from vehicle_dtc where vehicle_id = ?",
                rs -> {
                    clearedBefore.put(rs.getString("code"), rs.getBoolean("cleared"));
                }, vehicleId);
        for (Dtc dtc : report.codes()) {
            Instant first = dtc.firstSeenAt() != null ? time(dtc.firstSeenAt(), "firstSeenAt") : t;
            Instant last = dtc.lastSeenAt() != null ? time(dtc.lastSeenAt(), "lastSeenAt") : t;
            jdbc.update("""
                            insert into vehicle_dtc (company_id, vehicle_id, code, first_seen_at, last_seen_at, cleared,
                                                     mil)
                            values (?, ?, ?, ?, ?, ?, ?)
                            on conflict (vehicle_id, code) do update
                               set first_seen_at = least(vehicle_dtc.first_seen_at, excluded.first_seen_at),
                                   last_seen_at = greatest(vehicle_dtc.last_seen_at, excluded.last_seen_at),
                                   cleared = excluded.cleared, mil = excluded.mil""",
                    companyId, vehicleId, dtc.code(), Sql.ts(first), Sql.ts(last), dtc.cleared(), report.mil());
            Boolean wasCleared = clearedBefore.get(dtc.code());
            if (!dtc.cleared() && (wasCleared == null || wasCleared)) {
                alertService.raise(companyId, driver.getId(), vehicleId, AlertService.DTC,
                        report.mil() ? "HIGH" : "MEDIUM", last, null, null, null, dtc.code(), null);
            }
        }
        return Accepted.NEW;
    }

    // ---------------------------------------------------------------- heartbeat

    @Transactional
    public void heartbeat(Heartbeat beat) {
        Driver driver = driverAppService.currentDriver();
        Long companyId = driver.getCompany().getId();
        Instant t = time(beat.t(), "t");
        int updated = jdbc.update("""
                        insert into driver_live (driver_id, company_id, heartbeat_at, bluetooth, gps, battery_pct,
                                                 charging, app_version, queue_size)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        on conflict (driver_id) do update
                           set heartbeat_at = excluded.heartbeat_at, bluetooth = excluded.bluetooth,
                               gps = excluded.gps, battery_pct = excluded.battery_pct, charging = excluded.charging,
                               app_version = excluded.app_version, queue_size = excluded.queue_size,
                               offline_alerted = false
                         where driver_live.heartbeat_at is null or driver_live.heartbeat_at < excluded.heartbeat_at""",
                driver.getId(), companyId, Sql.ts(t), beat.bluetooth(), beat.gps(), beat.batteryPct(),
                beat.charging(), beat.appVersion(), beat.queueSize());
        if (beat.lat() != null && beat.lon() != null) {
            updated += jdbc.update("""
                            update driver_live set position_at = ?, lat = ?, lon = ?, kmh = null
                             where driver_id = ? and (position_at is null or position_at < ?)""",
                    Sql.ts(t), beat.lat(), beat.lon(), driver.getId(), Sql.ts(t));
        }
        if (updated > 0) {
            liveService.publishDriver(companyId, driver.getId());
        }
    }

    // ---------------------------------------------------------------- helpers

    private Optional<ShiftRow> shift(UUID id) {
        return jdbc.query("select id, driver_id, vehicle_id, started_at, ended_at from shift where id = ?",
                (rs, i) -> new ShiftRow(Sql.uuid(rs, "id"), rs.getLong("driver_id"), Sql.longOrNull(rs, "vehicle_id"),
                        Sql.instant(rs, "started_at"), Sql.instant(rs, "ended_at")), id).stream().findFirst();
    }

    /** The calling driver's shift; anything else (unknown, or another driver's) is UNKNOWN_SHIFT. */
    private ShiftRow ownShift(Driver driver, UUID id) {
        return shift(id).filter(s -> s.driverId() == driver.getId())
                .orElseThrow(() -> new UnprocessableException(UNKNOWN_SHIFT));
    }

    private Optional<TripRow> trip(UUID id) {
        return jdbc.query("""
                        select id, shift_id, driver_id, vehicle_id, started_at, summarized_at from trip where id = ?""",
                (rs, i) -> new TripRow(Sql.uuid(rs, "id"), Sql.uuid(rs, "shift_id"), rs.getLong("driver_id"),
                        Sql.longOrNull(rs, "vehicle_id"), Sql.instant(rs, "started_at"),
                        Sql.instant(rs, "summarized_at")), id).stream().findFirst();
    }

    /** An id the phone made that is already stored: the same driver sent it again; anyone else may not use it. */
    private static Accepted duplicateOf(long ownerDriverId, Driver driver) {
        if (ownerDriverId != driver.getId()) {
            throw new ResourceExists("ID_TAKEN");
        }
        return Accepted.DUPLICATE;
    }

    private Long vehicle(Long companyId, Long vehicleId) {
        if (vehicleId == null) {
            return null;
        }
        return vehicleDao.findByIdAndCompanyId(vehicleId, companyId)
                .orElseThrow(() -> new UnprocessableException(UNKNOWN_VEHICLE)).getId();
    }

    private boolean exists(String countSql, Object... args) {
        Long count = jdbc.queryForObject(countSql, Long.class, args);
        return count != null && count > 0;
    }

    private static Instant time(Long epochMillis, String field) {
        Instant t = Instant.ofEpochMilli(epochMillis);
        if (t.isAfter(Instant.now().plus(CLOCK_SKEW))) {
            throw new ValidationException(field + " is in the future");
        }
        if (t.isBefore(EARLIEST)) {
            throw new ValidationException(field + " is too old");
        }
        return t;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
