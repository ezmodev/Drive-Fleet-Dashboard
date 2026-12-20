package com.drivefleet.api.service;

import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.model.LiveModels.Alert;
import com.drivefleet.api.security.TenantService;
import com.drivefleet.api.service.live.LiveHub;
import com.drivefleet.api.service.live.LiveService;
import com.drivefleet.api.util.Sql;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Alerts for the dashboard: made from the phone's driving events (crash, speeding, harsh driving, faults, tracking
 * gaps), from new fault codes, and by the server when a phone goes quiet during a shift. Each is pushed live.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertService {

    public static final String OFFLINE = "OFFLINE";
    public static final String DTC = "DTC";

    /** Event type -> severity. Types not listed (IDLING) make no alert. */
    static final Map<String, String> EVENT_SEVERITY = Map.of(
            "CRASH", "HIGH",
            "SPEEDING", "MEDIUM",
            "FAULT", "MEDIUM",
            "HARSH_BRAKE", "LOW",
            "HARSH_ACCEL", "LOW",
            "TRACKING_GAP", "LOW");

    private static final String SELECT = """
            select a.*, d.name as driver_name, v.plate
              from alert a
              left join driver d on d.id = a.driver_id
              left join vehicle v on v.id = a.vehicle_id
            """;

    private static final RowMapper<Alert> MAPPER = (rs, i) -> new Alert(rs.getLong("id"), rs.getString("type"),
            rs.getString("severity"), Sql.instant(rs, "t"), Sql.longOrNull(rs, "driver_id"),
            rs.getString("driver_name"), Sql.longOrNull(rs, "vehicle_id"), rs.getString("plate"),
            Sql.doubleOrNull(rs, "lat"), Sql.doubleOrNull(rs, "lon"), Sql.doubleOrNull(rs, "value"),
            rs.getString("code"), Sql.instant(rs, "acknowledged_at"));

    private final JdbcTemplate jdbc;
    private final LiveHub hub;
    private final TenantService tenantService;
    private final LiveService liveService;

    /** An alert for a driving event, once per event id (a repeated batch makes none). */
    public void fromEvent(Long companyId, Long driverId, Long vehicleId, UUID eventId, String type, Instant t,
                          Double lat, Double lon, Double value, String code) {
        String severity = EVENT_SEVERITY.get(type);
        if (severity != null) {
            raise(companyId, driverId, vehicleId, type, severity, t, lat, lon, value, code, eventId);
        }
    }

    public void raise(Long companyId, Long driverId, Long vehicleId, String type, String severity, Instant t,
                      Double lat, Double lon, Double value, String code, UUID eventId) {
        List<Long> ids = jdbc.queryForList("""
                        insert into alert (company_id, driver_id, vehicle_id, type, severity, t, lat, lon, value, code,
                                           event_id)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        on conflict (event_id) do nothing
                        returning id""", Long.class,
                companyId, driverId, vehicleId, type, severity, Sql.ts(t), lat, lon, value, code, eventId);
        if (!ids.isEmpty() && hub.hasListeners(companyId)) {
            Long id = ids.get(0);
            hub.publish(companyId, "alert", () -> find(companyId, id));
        }
    }

    /** Newest first; openOnly = not yet acknowledged. */
    @Transactional(readOnly = true)
    public List<Alert> list(boolean openOnly, int limit) {
        Long companyId = tenantService.companyId();
        String where = openOnly ? " where a.company_id = ? and a.acknowledged_at is null" : " where a.company_id = ?";
        return jdbc.query(SELECT + where + " order by a.t desc, a.id desc limit ?", MAPPER, companyId,
                Math.clamp(limit, 1, 500));
    }

    @Transactional
    public Alert acknowledge(Long id) {
        Long companyId = tenantService.companyId();
        int updated = jdbc.update("""
                        update alert set acknowledged_at = coalesce(acknowledged_at, now()),
                                         acknowledged_by = coalesce(acknowledged_by, ?)
                         where id = ? and company_id = ?""",
                tenantService.principal().id(), id, companyId);
        if (updated == 0) {
            throw new NotFoundException("Alert not found");
        }
        Alert alert = find(companyId, id);
        hub.publish(companyId, "alert", () -> alert);
        return alert;
    }

    Alert find(Long companyId, Long id) {
        return jdbc.query(SELECT + " where a.company_id = ? and a.id = ?", MAPPER, companyId, id)
                .stream().findFirst().orElse(null);
    }

    /**
     * A driver whose shift is open but whose phone sent nothing for {@link LiveService#OFFLINE_AFTER}: one OFFLINE
     * alert, until the phone is heard from again.
     */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    @Transactional
    public void raiseOffline() {
        Instant cutoff = Instant.now().minus(LiveService.OFFLINE_AFTER);
        List<Map<String, Object>> quiet = jdbc.queryForList("""
                update driver_live set offline_alerted = true
                 where shift_id is not null and not offline_alerted
                   and coalesce(greatest(heartbeat_at, position_at), '-infinity') < ?
                returning company_id, driver_id, vehicle_id, lat, lon""", Sql.ts(cutoff));
        for (Map<String, Object> row : quiet) {
            Long companyId = (Long) row.get("company_id");
            raise(companyId, (Long) row.get("driver_id"), (Long) row.get("vehicle_id"), OFFLINE, "MEDIUM",
                    Instant.now(), (Double) row.get("lat"), (Double) row.get("lon"), null, null, null);
            liveService.publishDriver(companyId, (Long) row.get("driver_id"));
        }
        if (!quiet.isEmpty()) {
            log.info("{} driver(s) went offline during a shift", quiet.size());
        }
    }
}
