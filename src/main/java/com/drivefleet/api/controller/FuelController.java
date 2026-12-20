package com.drivefleet.api.controller;

import com.drivefleet.api.model.FuelModels.FillupRequest;
import com.drivefleet.api.model.FuelModels.FuelReport;
import com.drivefleet.api.model.driverapp.TrackingModels.Accepted;
import com.drivefleet.api.service.FuelService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

/**
 * Fuel fill-ups with a receipt photo. The driver app and the dashboard both write them (the same calls); only the
 * dashboard reads them. See docs/driver-api-v1.md, "Fuel fill-ups".
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/fuel-fillups")
public class FuelController {

    private final FuelService fuelService;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAnyRole('DRIVER','MANAGER')")
    public Accepted save(@Valid @RequestBody FillupRequest request) {
        return fuelService.save(request);
    }

    /** The receipt photo as the request body (image/jpeg, image/png or image/webp, at most 5 MB). Replaces any. */
    @PutMapping(value = "/{id}/receipt", consumes = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('DRIVER','MANAGER')")
    public void receipt(@PathVariable UUID id, HttpServletRequest request) throws IOException {
        fuelService.saveReceipt(id, request.getInputStream(), request.getContentLengthLong());
    }

    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    public FuelReport list(@RequestParam(required = false) Long vehicleId,
                           @RequestParam(required = false) Long driverId,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return fuelService.report(vehicleId, driverId, from, to);
    }

    @GetMapping("/{id}/receipt")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        FuelService.Receipt receipt = fuelService.receipt(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(receipt.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(receipt.image());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MANAGER')")
    public void delete(@PathVariable UUID id) {
        fuelService.delete(id);
    }
}
