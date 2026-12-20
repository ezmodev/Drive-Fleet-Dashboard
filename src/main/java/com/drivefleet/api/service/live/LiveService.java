package com.drivefleet.api.service.live;

import com.drivefleet.api.model.LiveModels.LiveDriver;
import com.drivefleet.api.model.LiveModels.LiveStatus;
import com.drivefleet.api.util.Sql;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The live map: where each driver of the company is now, and pushing changes to open dashboards. */
@Service
@RequiredArgsConstructor
public class LiveService {

    /** No heartbeat or position for this long during an open shift = OFFLINE. */
    public static final Duration OFFLINE_AFTER = Duration.ofMinutes(5);
    /** A trip with no position for this long shows as ON_SHIFT instead of DRIVING. */
    static final Duration DRIVING_FRESH = Duration.ofMinutes(2);

    private static final String SELECT = """
            select l.*, d.name as driver_name, v.plate
              from driver_live l
              join driver d on d.id = l.driver_id
              left join vehicle v on v.id = l.vehicle_id
            """;

    private final JdbcTemplate jdbc;
    private final LiveHub hub;

    public List<LiveDriver> snapshot(Long companyId) {
        return jdbc.query(SELECT + " where l.company_id = ? order by d.name", mapper(Instant.now()), companyId);
    }

    /** Tells the company's open dashboards that this driver moved or changed state (read after the commit). */
    public void publishDriver(Long companyId, Long driverId) {
        if (hub.hasListeners(companyId)) {
            hub.publish(companyId, "driver", () -> one(companyId, driverId));
        }
    }

    public LiveDriver one(Long companyId, Long driverId) {
        List<LiveDriver> rows = jdbc.query(SELECT + " where l.company_id = ? and l.driver_id = ?",
                mapper(Instant.now()), companyId, driverId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static RowMapper<LiveDriver> mapper(Instant now) {
        return (rs, i) -> {
            UUID shiftId = Sql.uuid(rs, "shift_id");
            UUID tripId = Sql.uuid(rs, "trip_id");
            Instant positionAt = Sql.instant(rs, "position_at");
            Instant heartbeatAt = Sql.instant(rs, "heartbeat_at");
            Instant lastSeen = latest(positionAt, heartbeatAt);
            LiveStatus status;
            if (shiftId == null) {
                status = LiveStatus.OFF_SHIFT;
            } else if (lastSeen == null || lastSeen.isBefore(now.minus(OFFLINE_AFTER))) {
                status = LiveStatus.OFFLINE;
            } else if (tripId != null && positionAt != null && positionAt.isAfter(now.minus(DRIVING_FRESH))) {
                status = LiveStatus.DRIVING;
            } else {
                status = LiveStatus.ON_SHIFT;
            }
            return new LiveDriver(rs.getLong("driver_id"), rs.getString("driver_name"),
                    Sql.longOrNull(rs, "vehicle_id"), rs.getString("plate"), shiftId, tripId, status, positionAt,
                    Sql.doubleOrNull(rs, "lat"), Sql.doubleOrNull(rs, "lon"), Sql.floatOrNull(rs, "kmh"),
                    Sql.floatOrNull(rs, "hdg"), heartbeatAt, rs.getString("bluetooth"), rs.getString("gps"),
                    Sql.intOrNull(rs, "battery_pct"), Sql.boolOrNull(rs, "charging"), rs.getString("app_version"),
                    Sql.intOrNull(rs, "queue_size"));
        };
    }

    private static Instant latest(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }
}
