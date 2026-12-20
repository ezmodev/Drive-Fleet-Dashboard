package com.drivefleet.api.service;

import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.exception.ValidationException;
import com.drivefleet.api.model.LiveModels.*;
import com.drivefleet.api.security.TenantService;
import com.drivefleet.api.util.Sql;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Dashboard history: shifts, trips with their route and events, and each vehicle's fault codes. */
@Service
@RequiredArgsConstructor
public class ActivityService {

    static final Duration DEFAULT_RANGE = Duration.ofDays(7);
    static final Duration MAX_RANGE = Duration.ofDays(93);
    static final int MAX_ROWS = 1000;
    /** Points of one trip's route sent to the map at most (evenly thinned when the trip has more). */
    static final int MAX_ROUTE_POINTS = 5000;

    private static final RowMapper<Trip> TRIP = (rs, i) -> new Trip(Sql.uuid(rs, "id"), Sql.uuid(rs, "shift_id"),
            rs.getLong("driver_id"), rs.getString("driver_name"), Sql.longOrNull(rs, "vehicle_id"),
            rs.getString("plate"), Sql.instant(rs, "started_at"), Sql.instant(rs, "ended_at"),
            Sql.doubleOrNull(rs, "meters"), Sql.doubleOrNull(rs, "litres"), rs.getString("fuel_method"),
            Sql.intOrNull(rs, "max_kmh"), Sql.intOrNull(rs, "harsh_brakes"), Sql.intOrNull(rs, "harsh_accels"),
            Sql.intOrNull(rs, "over_speed_count"), Sql.intOrNull(rs, "over_speed_seconds"),
            Sql.intOrNull(rs, "idle_seconds"), Sql.intOrNull(rs, "score"));

    private static final String TRIP_SELECT = """
            select t.*, d.name as driver_name, v.plate
              from trip t
              join driver d on d.id = t.driver_id
              left join vehicle v on v.id = t.vehicle_id
            """;

    private final JdbcTemplate jdbc;
    private final TenantService tenantService;

    @Transactional(readOnly = true)
    public List<Shift> shifts(Long driverId, Instant from, Instant to) {
        Range range = range(from, to);
        List<Object> args = new ArrayList<>(List.of(tenantService.companyId(), Sql.ts(range.from()), Sql.ts(range.to())));
        String byDriver = "";
        if (driverId != null) {
            byDriver = " and s.driver_id = ?";
            args.add(driverId);
        }
        args.add(MAX_ROWS);
        return jdbc.query("""
                        select s.*, d.name as driver_name, v.plate,
                               (select count(*) from trip t where t.shift_id = s.id) as trips,
                               (select coalesce(sum(t.meters), 0) from trip t where t.shift_id = s.id) as meters
                          from shift s
                          join driver d on d.id = s.driver_id
                          left join vehicle v on v.id = s.vehicle_id
                         where s.company_id = ? and s.started_at >= ? and s.started_at < ?""" + byDriver
                        + " order by s.started_at desc limit ?",
                (rs, i) -> new Shift(Sql.uuid(rs, "id"), rs.getLong("driver_id"), rs.getString("driver_name"),
                        Sql.longOrNull(rs, "vehicle_id"), rs.getString("plate"), Sql.instant(rs, "started_at"),
                        Sql.instant(rs, "ended_at"), rs.getInt("trips"), rs.getDouble("meters")),
                args.toArray());
    }

    @Transactional(readOnly = true)
    public List<Trip> trips(Long driverId, Long vehicleId, Instant from, Instant to) {
        Range range = range(from, to);
        List<Object> args = new ArrayList<>(List.of(tenantService.companyId(), Sql.ts(range.from()), Sql.ts(range.to())));
        StringBuilder where = new StringBuilder(" where t.company_id = ? and t.started_at >= ? and t.started_at < ?");
        if (driverId != null) {
            where.append(" and t.driver_id = ?");
            args.add(driverId);
        }
        if (vehicleId != null) {
            where.append(" and t.vehicle_id = ?");
            args.add(vehicleId);
        }
        args.add(MAX_ROWS);
        return jdbc.query(TRIP_SELECT + where + " order by t.started_at desc limit ?", TRIP, args.toArray());
    }

    @Transactional(readOnly = true)
    public TripDetail trip(UUID id) {
        Long companyId = tenantService.companyId();
        Trip trip = jdbc.query(TRIP_SELECT + " where t.company_id = ? and t.id = ?", TRIP, companyId, id)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Trip not found"));
        Long count = jdbc.queryForObject("select count(*) from gps_point where trip_id = ?", Long.class, id);
        long step = Math.max(1, ((count == null ? 0 : count) + MAX_ROUTE_POINTS - 1) / MAX_ROUTE_POINTS);
        List<RoutePoint> route = jdbc.query("""
                        select t, lat, lon, kmh from (
                            select t, lat, lon, kmh, row_number() over (order by t) as n
                              from gps_point where trip_id = ? and company_id = ?) p
                         where (n - 1) % ? = 0 order by t""",
                (rs, i) -> new RoutePoint(Sql.instant(rs, "t"), rs.getDouble("lat"), rs.getDouble("lon"),
                        Sql.floatOrNull(rs, "kmh")), id, companyId, step);
        List<TripEvent> events = jdbc.query("""
                        select * from driving_event where trip_id = ? and company_id = ? order by t""",
                (rs, i) -> new TripEvent(Sql.uuid(rs, "id"), rs.getString("type"), Sql.instant(rs, "t"),
                        Sql.doubleOrNull(rs, "lat"), Sql.doubleOrNull(rs, "lon"), Sql.doubleOrNull(rs, "value"),
                        Sql.intOrNull(rs, "duration_seconds"), rs.getString("code")), id, companyId);
        return new TripDetail(trip, route, events);
    }

    @Transactional(readOnly = true)
    public List<VehicleDtc> dtcs(Long vehicleId) {
        return jdbc.query("""
                        select * from vehicle_dtc where vehicle_id = ? and company_id = ?
                         order by cleared, last_seen_at desc""",
                (rs, i) -> new VehicleDtc(rs.getString("code"), Sql.instant(rs, "first_seen_at"),
                        Sql.instant(rs, "last_seen_at"), rs.getBoolean("cleared"), rs.getBoolean("mil")),
                vehicleId, tenantService.companyId());
    }

    record Range(Instant from, Instant to) {
    }

    private static Range range(Instant from, Instant to) {
        Instant end = to != null ? to : Instant.now();
        Instant start = from != null ? from : end.minus(DEFAULT_RANGE);
        if (!start.isBefore(end)) {
            throw new ValidationException("from must be before to");
        }
        if (Duration.between(start, end).compareTo(MAX_RANGE) > 0) {
            throw new ValidationException("The range is longer than 93 days");
        }
        return new Range(start, end);
    }
}
