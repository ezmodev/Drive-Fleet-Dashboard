package com.drivefleet.api.controller;

import com.drivefleet.api.model.driverapp.DriverAppModels.Config;
import com.drivefleet.api.model.driverapp.DriverAppModels.ConsentRequest;
import com.drivefleet.api.model.driverapp.DriverAppModels.PairRequest;
import com.drivefleet.api.model.driverapp.DriverAppModels.VehicleRef;
import com.drivefleet.api.service.DriverAppService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Driver app (Bearer token from /auth/driver/login). See docs/driver-api-v1.md. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('DRIVER')")
public class DriverAppController {

    private final DriverAppService driverAppService;

    @GetMapping("/me/config")
    public Config config() {
        return driverAppService.config();
    }

    @PostMapping("/consents")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void consent(@Valid @RequestBody ConsentRequest request) {
        driverAppService.consent(request);
    }

    @PostMapping("/me/pair")
    public VehicleRef pair(@Valid @RequestBody PairRequest request) {
        return driverAppService.pair(request);
    }
}
