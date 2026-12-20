package com.drivefleet.api.controller;

import com.drivefleet.api.model.driverapp.TrackingModels.*;
import com.drivefleet.api.service.TrackingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Driver app tracking writes (see docs/driver-api-v1.md). All answer 202: the phone may send each one again, and a
 * repeat answers {"accepted":true,"duplicate":true}. 422 means "do not send this again" (message says why).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('DRIVER')")
public class TrackingController {

    private final TrackingService trackingService;

    @PostMapping("/shifts")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted startShift(@Valid @RequestBody ShiftStart request) {
        return trackingService.startShift(request);
    }

    @PatchMapping("/shifts/{id}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted endShift(@PathVariable UUID id, @Valid @RequestBody ShiftEnd request) {
        return trackingService.endShift(id, request);
    }

    @PostMapping("/trips")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted startTrip(@Valid @RequestBody TripStart request) {
        return trackingService.startTrip(request);
    }

    @PatchMapping("/trips/{id}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted endTrip(@PathVariable UUID id, @Valid @RequestBody TripEnd request) {
        return trackingService.endTrip(id, request);
    }

    @PostMapping("/telemetry/batch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted batch(@Valid @RequestBody Batch request) {
        return trackingService.batch(request);
    }

    @PostMapping("/dtcs")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted dtcs(@Valid @RequestBody DtcReport request) {
        return trackingService.dtcs(request);
    }

    @PostMapping("/heartbeat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void heartbeat(@Valid @RequestBody Heartbeat request) {
        trackingService.heartbeat(request);
    }
}
