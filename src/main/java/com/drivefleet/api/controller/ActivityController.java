package com.drivefleet.api.controller;

import com.drivefleet.api.model.LiveModels.*;
import com.drivefleet.api.security.TenantService;
import com.drivefleet.api.service.ActivityService;
import com.drivefleet.api.service.AlertService;
import com.drivefleet.api.service.live.LiveHub;
import com.drivefleet.api.service.live.LiveService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Dashboard: live map (snapshot + server-sent events), alerts, shifts, trips and fault codes. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('MANAGER')")
public class ActivityController {

    private final LiveService liveService;
    private final LiveHub liveHub;
    private final AlertService alertService;
    private final ActivityService activityService;
    private final TenantService tenantService;

    /** Every driver of the company that has been tracked, with status and last position. */
    @GetMapping("/live")
    public List<LiveDriver> live() {
        return liveService.snapshot(tenantService.companyId());
    }

    /**
     * Server-sent events for the open dashboard: "driver" (a LiveDriver changed) and "alert" (new or acknowledged).
     * Read /live first, then apply the events.
     */
    @GetMapping(value = "/live/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return liveHub.subscribe(tenantService.companyId());
    }

    @GetMapping("/alerts")
    public List<Alert> alerts(@RequestParam(defaultValue = "false") boolean open,
                              @RequestParam(defaultValue = "100") int limit) {
        return alertService.list(open, limit);
    }

    @PostMapping("/alerts/{id}/ack")
    public Alert acknowledge(@PathVariable Long id) {
        return alertService.acknowledge(id);
    }

    @GetMapping("/shifts")
    public List<Shift> shifts(@RequestParam(required = false) Long driverId,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return activityService.shifts(driverId, from, to);
    }

    @GetMapping("/trips")
    public List<Trip> trips(@RequestParam(required = false) Long driverId,
                            @RequestParam(required = false) Long vehicleId,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return activityService.trips(driverId, vehicleId, from, to);
    }

    @GetMapping("/trips/{id}")
    public TripDetail trip(@PathVariable UUID id) {
        return activityService.trip(id);
    }

    @GetMapping("/vehicles/{id}/dtcs")
    public List<VehicleDtc> dtcs(@PathVariable Long id) {
        return activityService.dtcs(id);
    }
}
