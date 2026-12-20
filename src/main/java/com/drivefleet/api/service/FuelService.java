package com.drivefleet.api.service;

import com.drivefleet.api.dao.DriverDao;
import com.drivefleet.api.dao.VehicleAssignmentDao;
import com.drivefleet.api.dao.VehicleDao;
import com.drivefleet.api.entity.Driver;
import com.drivefleet.api.exception.FieldValidationException;
import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.exception.ResourceExists;
import com.drivefleet.api.exception.UnprocessableException;
import com.drivefleet.api.exception.ValidationException;
import com.drivefleet.api.model.FuelModels.*;
import com.drivefleet.api.model.driverapp.TrackingModels.Accepted;
import com.drivefleet.api.security.Roles;
import com.drivefleet.api.security.TenantService;
import com.drivefleet.api.util.Sql;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Fuel fill-ups and the fuel gap check.
 * <p>
 * The driver app (or a manager in the dashboard) records each fill-up, with a photo of the receipt sent as a second
 * call. The litres paid for are then compared with what the vehicle measured:
 * <ul>
 *     <li>engine: the fuel the trips measured since the previous fill-up. Filling to full each time, the litres
 *     bought should be about what the engine burned since the last fill-up;</li>
 *     <li>tank: how much the OBD fuel level rose around the fill-up, times the tank size (when the vehicle has one).</li>
 * </ul>
 * Paying for more than the company's fuel gap % above either measurement is a GAP: shown on the Fuel page, and
 * raised once as a FUEL_GAP alert a few hours after the fill-up (when the phone's queued data has arrived).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FuelService {

    public static final String FUEL_GAP = "FUEL_GAP";
    public static final String UNKNOWN_FILLUP = "UNKNOWN_FILLUP";
    public static final String RECEIPT_TOO_LARGE = "RECEIPT_TOO_LARGE";
    public static final String RECEIPT_NOT_IMAGE = "RECEIPT_NOT_IMAGE";

    static final int MAX_RECEIPT_BYTES = 5 * 1024 * 1024;
    static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    static final Instant EARLIEST = Instant.parse("2025-01-01T00:00:00Z");
    static final Duration DEFAULT_RANGE = Duration.ofDays(30);
    static final Duration MAX_RANGE = Duration.ofDays(93);
    static final int MAX_ROWS = 500;
    /** Small differences are measurement noise, not a gap. */
    static final double ENGINE_TOLERANCE_LITRES = 2;
    static final double TANK_TOLERANCE_LITRES = 3;
    /** OBD fuel level readings this far around the fill-up are used for the tank check. */
    static final Duration TANK_WINDOW = Duration.ofHours(2);
    /** The gap alert waits this long after the fill-up, so trips and readings queued on the phone are in. */
    static final Duration CHECK_AFTER = Duration.ofHours(2);

    /** A fill-up with what the check needs: the previous fill-up of the vehicle and the trips since then. */
    record Row(UUID id, long companyId, Long vehicleId, String plate, Long driverId, String driverName,
               Instant filledAt, double litres, Double amount, Integer odometerKm, boolean fullTank, String station,
               String note, Double lat, Double lon, String source, boolean hasReceipt, Instant receivedAt,
               BigDecimal tankLitres, int gapPct, Instant prevAt, Boolean prevFull, Double engineLitres,
               Double meters, int trips, int tripsWithoutFuel) {
    }

    public record Receipt(String contentType, byte[] image) {
    }

    record Reading(Instant t, double pct) {
    }

    private static final String ROW_SELECT = """
            select f.*, v.plate, v.tank_litres, d.name as driver_name, c.fuel_gap_pct,
                   exists (select 1 from fuel_receipt r where r.fillup_id = f.id) as has_receipt,
                   p.prev_at, p.prev_full, e.engine_litres, e.meters, coalesce(e.trips, 0) as trips,
                   coalesce(e.trips_without_fuel, 0) as trips_without_fuel
              from fuel_fillup f
              join vehicle v on v.id = f.vehicle_id
              join company c on c.id = f.company_id
              left join driver d on d.id = f.driver_id
              left join lateral (
                   select p.filled_at as prev_at, p.full_tank as prev_full
                     from fuel_fillup p
                    where p.vehicle_id = f.vehicle_id and p.filled_at < f.filled_at
                    order by p.filled_at desc limit 1) p on true
              left join lateral (
                   select sum(t.litres) as engine_litres, sum(t.meters) as meters, count(*) as trips,
                          count(*) filter (where t.litres is null or t.fuel_method is null
                                                 or t.fuel_method = 'NONE') as trips_without_fuel
                     from trip t
                    where t.vehicle_id = f.vehicle_id and p.prev_at is not null
                      and t.started_at >= p.prev_at and t.started_at < f.filled_at) e on true
            """;

    private static final RowMapper<Row> ROW = (rs, i) -> new Row(Sql.uuid(rs, "id"), rs.getLong("company_id"),
            Sql.longOrNull(rs, "vehicle_id"), rs.getString("plate"), Sql.longOrNull(rs, "driver_id"),
            rs.getString("driver_name"), Sql.instant(rs, "filled_at"), rs.getDouble("litres"),
            Sql.doubleOrNull(rs, "amount"), Sql.intOrNull(rs, "odometer_km"), rs.getBoolean("full_tank"),
            rs.getString("station"), rs.getString("note"), Sql.doubleOrNull(rs, "lat"), Sql.doubleOrNull(rs, "lon"),
            rs.getString("source"), rs.getBoolean("has_receipt"), Sql.instant(rs, "received_at"),
            rs.getBigDecimal("tank_litres"), rs.getInt("fuel_gap_pct"), Sql.instant(rs, "prev_at"),
            Sql.boolOrNull(rs, "prev_full"), Sql.doubleOrNull(rs, "engine_litres"), Sql.doubleOrNull(rs, "meters"),
            rs.getInt("trips"), rs.getInt("trips_without_fuel"));

    private final JdbcTemplate jdbc;
    private final TenantService tenantService;
    private final DriverAppService driverAppService;
    private final VehicleDao vehicleDao;
    private final DriverDao driverDao;
    private final VehicleAssignmentDao assignmentDao;
    private final AlertService alertService;

    // ---------------------------------------------------------------- writes (driver app and dashboard)

    @Transactional
    public Accepted save(FillupRequest r) {
        boolean fromApp = tenantService.hasRole(Roles.DRIVER);
        Long companyId = tenantService.companyId();
        Long driverId;
        Long vehicleId;
        Long userId = tenantService.principal().id();
        if (fromApp) {
            Driver driver = driverAppService.currentDriver();
            driverId = driver.getId();
            if (r.vehicleId() != null) {
                vehicleId = vehicleDao.findByIdAndCompanyId(r.vehicleId(), companyId)
                        .orElseThrow(() -> new UnprocessableException(TrackingService.UNKNOWN_VEHICLE)).getId();
            } else {
                vehicleId = assignmentDao.findByDriverIdAndToAtIsNull(driverId)
                        .map(a -> a.getVehicle().getId())
                        .orElseThrow(() -> new UnprocessableException(TrackingService.UNKNOWN_VEHICLE));
            }
        } else {
            if (r.vehicleId() == null) {
                throw new FieldValidationException("vehicleId", "VALIDATION.REQUIRED", "vehicleId is required");
            }
            vehicleId = vehicleDao.findByIdAndCompanyId(r.vehicleId(), companyId)
                    .orElseThrow(() -> new NotFoundException("Vehicle not found")).getId();
            driverId = r.driverId() == null ? null : driverDao.findByIdAndCompanyId(r.driverId(), companyId)
                    .orElseThrow(() -> new NotFoundException("Driver not found")).getId();
        }

        List<Map<String, Object>> existing = jdbc.queryForList(
                "select company_id, driver_id, source from fuel_fillup where id = ?", r.id());
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            boolean same = fromApp
                    ? "APP".equals(row.get("source")) && driverId.equals(row.get("driver_id"))
                    : companyId.equals(row.get("company_id"));
            if (!same) {
                throw new ResourceExists("ID_TAKEN");
            }
            return Accepted.DUPLICATE;
        }

        Instant filledAt = time(r.filledAt());
        int inserted = jdbc.update("""
                        insert into fuel_fillup (id, company_id, vehicle_id, driver_id, filled_at, litres, amount,
                                                 odometer_km, full_tank, station, note, lat, lon, source, created_by)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        on conflict (id) do nothing""",
                r.id(), companyId, vehicleId, driverId, Sql.ts(filledAt), r.litres(), r.amount(), r.odometerKm(),
                r.fullTank() == null || r.fullTank(), blankToNull(r.station()), blankToNull(r.note()), r.lat(),
                r.lon(), fromApp ? "APP" : "DASHBOARD", userId);
        return inserted == 0 ? Accepted.DUPLICATE : Accepted.NEW;
    }

    /** Stores (or replaces) the receipt photo of a fill-up. Only JPEG, PNG and WebP, checked by content. */
    @Transactional
    public void saveReceipt(UUID id, InputStream body, long declaredLength) throws IOException {
        Long companyId = tenantService.companyId();
        boolean fromApp = tenantService.hasRole(Roles.DRIVER);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select company_id, driver_id from fuel_fillup where id = ?", id);
        boolean visible = !rows.isEmpty() && companyId.equals(rows.get(0).get("company_id"));
        if (fromApp) {
            Long driverId = driverAppService.currentDriver().getId();
            if (!visible || !driverId.equals(rows.get(0).get("driver_id"))) {
                throw new UnprocessableException(UNKNOWN_FILLUP);
            }
        } else if (!visible) {
            throw new NotFoundException("Fill-up not found");
        }
        if (declaredLength > MAX_RECEIPT_BYTES) {
            throw new ValidationException(RECEIPT_TOO_LARGE);
        }
        byte[] image = body.readNBytes(MAX_RECEIPT_BYTES + 1);
        if (image.length > MAX_RECEIPT_BYTES) {
            throw new ValidationException(RECEIPT_TOO_LARGE);
        }
        String contentType = imageType(image);
        if (contentType == null) {
            throw new ValidationException(RECEIPT_NOT_IMAGE);
        }
        jdbc.update("""
                        insert into fuel_receipt (fillup_id, company_id, content_type, size_bytes, image)
                        values (?, ?, ?, ?, ?)
                        on conflict (fillup_id) do update
                           set content_type = excluded.content_type, size_bytes = excluded.size_bytes,
                               image = excluded.image, uploaded_at = now()""",
                id, companyId, contentType, image.length, image);
    }

    // ---------------------------------------------------------------- dashboard reads

    @Transactional(readOnly = true)
    public FuelReport report(Long vehicleId, Long driverId, Instant from, Instant to) {
        Long companyId = tenantService.companyId();
        Instant end = to != null ? to : Instant.now();
        Instant start = from != null ? from : end.minus(DEFAULT_RANGE);
        if (!start.isBefore(end)) {
            throw new ValidationException("from must be before to");
        }
        if (Duration.between(start, end).compareTo(MAX_RANGE) > 0) {
            throw new ValidationException("The range is longer than 93 days");
        }

        List<Object> args = new ArrayList<>(List.of(companyId, Sql.ts(start), Sql.ts(end)));
        StringBuilder where = new StringBuilder(" where f.company_id = ? and f.filled_at >= ? and f.filled_at < ?");
        StringBuilder tripWhere = new StringBuilder(" where t.company_id = ? and t.started_at >= ? and t.started_at < ?"
                + " and t.vehicle_id is not null");
        List<Object> tripArgs = new ArrayList<>(args);
        if (vehicleId != null) {
            where.append(" and f.vehicle_id = ?");
            args.add(vehicleId);
            tripWhere.append(" and t.vehicle_id = ?");
            tripArgs.add(vehicleId);
        }
        if (driverId != null) {
            where.append(" and f.driver_id = ?");
            args.add(driverId);
            tripWhere.append(" and t.driver_id = ?");
            tripArgs.add(driverId);
        }
        args.add(MAX_ROWS);
        List<Row> rows = jdbc.query(ROW_SELECT + where + " order by f.filled_at desc limit ?", ROW, args.toArray());
        List<Fillup> fillups = rows.stream().map(row -> toModel(row, check(row))).toList();
        int gapPct = jdbc.queryForObject("select fuel_gap_pct from company where id = ?", Integer.class, companyId);

        Map<Long, double[]> totals = new LinkedHashMap<>(); // fill-ups, litres, amount, engine litres, meters
        Map<Long, String> plates = new LinkedHashMap<>();
        for (Fillup f : fillups) {
            double[] t = totals.computeIfAbsent(f.vehicleId(), k -> new double[5]);
            plates.put(f.vehicleId(), f.plate());
            t[0]++;
            t[1] += f.litres();
            t[2] += f.amount() == null ? 0 : f.amount();
        }
        jdbc.query("""
                        select t.vehicle_id, v.plate, coalesce(sum(t.litres), 0) as litres,
                               coalesce(sum(t.meters), 0) as meters
                          from trip t join vehicle v on v.id = t.vehicle_id""" + tripWhere
                        + " group by t.vehicle_id, v.plate",
                rs -> {
                    long id = rs.getLong("vehicle_id");
                    double[] t = totals.computeIfAbsent(id, k -> new double[5]);
                    plates.put(id, rs.getString("plate"));
                    t[3] = rs.getDouble("litres");
                    t[4] = rs.getDouble("meters");
                }, tripArgs.toArray());
        List<VehicleFuel> vehicles = totals.entrySet().stream()
                .map(e -> new VehicleFuel(e.getKey(), plates.get(e.getKey()), (int) e.getValue()[0],
                        round(e.getValue()[1]), round(e.getValue()[2]), round(e.getValue()[3]),
                        round(e.getValue()[4] / 1000)))
                .sorted((a, b) -> Double.compare(b.litres(), a.litres()))
                .toList();
        return new FuelReport(gapPct, fillups, vehicles);
    }

    @Transactional(readOnly = true)
    public Receipt receipt(UUID id) {
        return jdbc.query("select content_type, image from fuel_receipt where fillup_id = ? and company_id = ?",
                        (rs, i) -> new Receipt(rs.getString("content_type"), rs.getBytes("image")),
                        id, tenantService.companyId())
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Receipt not found"));
    }

    @Transactional
    public void delete(UUID id) {
        if (jdbc.update("delete from fuel_fillup where id = ? and company_id = ?", id, tenantService.companyId()) == 0) {
            throw new NotFoundException("Fill-up not found");
        }
    }

    // ---------------------------------------------------------------- the gap alert

    @Scheduled(fixedDelay = 600_000, initialDelay = 120_000)
    public void checkGaps() {
        checkGaps(Instant.now().minus(CHECK_AFTER));
    }

    /** Checks every fill-up made before the cutoff that was not checked yet; a GAP raises one FUEL_GAP alert. */
    @Transactional
    public int checkGaps(Instant cutoff) {
        List<Row> rows = jdbc.query(ROW_SELECT + """
                 where f.gap_checked_at is null and f.filled_at < ?
                 order by f.filled_at limit 200""", ROW, Sql.ts(cutoff));
        int raised = 0;
        for (Row row : rows) {
            FuelCheck check = check(row);
            if ("GAP".equals(check.status())) {
                alertService.raise(row.companyId(), row.driverId(), row.vehicleId(), FUEL_GAP, "MEDIUM",
                        row.filledAt(), row.lat(), row.lon(), check.gapLitres(), null, row.id());
                raised++;
            }
            jdbc.update("update fuel_fillup set gap_checked_at = now() where id = ?", row.id());
        }
        if (raised > 0) {
            log.info("Fuel gap check: {} of {} fill-ups paid for more than was measured", raised, rows.size());
        }
        return raised;
    }

    // ---------------------------------------------------------------- the check

    FuelCheck check(Row row) {
        double allowed = 1 + row.gapPct() / 100.0;
        Double engine = null;
        if (row.prevAt() != null && Boolean.TRUE.equals(row.prevFull()) && row.fullTank() && row.trips() > 0
                && row.tripsWithoutFuel() == 0 && row.engineLitres() != null && row.engineLitres() > 0) {
            engine = row.engineLitres();
        }
        Double tankRise = row.tankLitres() == null ? null : tankRise(row);

        Double gap = null;
        if (engine != null && row.litres() > engine * allowed + ENGINE_TOLERANCE_LITRES) {
            gap = row.litres() - engine;
        }
        if (tankRise != null && row.litres() > tankRise * allowed + TANK_TOLERANCE_LITRES) {
            gap = Math.max(gap == null ? 0 : gap, row.litres() - tankRise);
        }
        String status = gap != null ? "GAP" : (engine != null || tankRise != null) ? "OK" : "UNKNOWN";
        return new FuelCheck(status, row.prevAt(), round(row.engineLitres()), row.meters(),
                row.prevAt() == null ? null : row.tripsWithoutFuel(), round(tankRise), round(gap));
    }

    /**
     * The biggest rise of the OBD fuel level near the fill-up, in litres. Needs a reading before the fill-up and one
     * after it (or very close), else there is nothing to compare: null.
     */
    private Double tankRise(Row row) {
        List<Reading> readings = jdbc.query("""
                        select t, fuel_pct from obd_reading
                         where vehicle_id = ? and fuel_pct is not null and t >= ? and t <= ? order by t""",
                (rs, i) -> new Reading(Sql.instant(rs, "t"), rs.getDouble("fuel_pct")),
                row.vehicleId(), Sql.ts(row.filledAt().minus(TANK_WINDOW)), Sql.ts(row.filledAt().plus(TANK_WINDOW)));
        if (readings.size() < 2 || !readings.get(0).t().isBefore(row.filledAt())
                || readings.get(readings.size() - 1).t().isBefore(row.filledAt().minus(CLOCK_SKEW))) {
            return null;
        }
        double lowest = Double.MAX_VALUE;
        double rise = 0;
        for (Reading r : readings) {
            lowest = Math.min(lowest, r.pct());
            rise = Math.max(rise, r.pct() - lowest);
        }
        return rise / 100.0 * row.tankLitres().doubleValue();
    }

    // ---------------------------------------------------------------- helpers

    private static Fillup toModel(Row r, FuelCheck check) {
        Double price = r.amount() == null || r.litres() <= 0 ? null : round(r.amount() / r.litres());
        return new Fillup(r.id(), r.vehicleId(), r.plate(), r.driverId(), r.driverName(), r.filledAt(), r.litres(),
                r.amount(), price, r.odometerKm(), r.fullTank(), r.station(), r.note(), r.lat(), r.lon(), r.source(),
                r.hasReceipt(), r.receivedAt(), check);
    }

    /** JPEG, PNG or WebP by the file's first bytes (never trust the declared type); null for anything else. */
    static String imageType(byte[] b) {
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private static Instant time(Long epochMillis) {
        Instant t = Instant.ofEpochMilli(epochMillis);
        if (t.isAfter(Instant.now().plus(CLOCK_SKEW))) {
            throw new FieldValidationException("filledAt", "VALIDATION.FUTURE", "filledAt is in the future");
        }
        if (t.isBefore(EARLIEST)) {
            throw new ValidationException("filledAt is too old");
        }
        return t;
    }

    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 100) / 100.0;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
