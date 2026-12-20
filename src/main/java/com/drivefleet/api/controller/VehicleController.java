package com.drivefleet.api.controller;

import com.drivefleet.api.model.VehicleModel;
import com.drivefleet.api.model.VehicleRequest;
import com.drivefleet.api.service.VehicleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Dashboard: the company's vehicles. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/vehicles")
@PreAuthorize("hasRole('MANAGER')")
public class VehicleController {

    private final VehicleService vehicleService;

    @GetMapping
    public List<VehicleModel> list(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return vehicleService.list(includeArchived);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleModel create(@Valid @RequestBody VehicleRequest request) {
        return vehicleService.create(request);
    }

    @GetMapping("/{id}")
    public VehicleModel get(@PathVariable Long id) {
        return vehicleService.get(id);
    }

    @PutMapping("/{id}")
    public VehicleModel update(@PathVariable Long id, @Valid @RequestBody VehicleRequest request) {
        return vehicleService.update(id, request);
    }

    @PostMapping("/{id}/archive")
    public VehicleModel archive(@PathVariable Long id) {
        return vehicleService.setArchived(id, true);
    }

    @PostMapping("/{id}/unarchive")
    public VehicleModel unarchive(@PathVariable Long id) {
        return vehicleService.setArchived(id, false);
    }
}
