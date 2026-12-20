package com.drivefleet.api.service;

import com.drivefleet.api.dao.VehicleAssignmentDao;
import com.drivefleet.api.dao.VehicleDao;
import com.drivefleet.api.entity.Vehicle;
import com.drivefleet.api.entity.VehicleAssignment;
import com.drivefleet.api.exception.DuplicateValueException;
import com.drivefleet.api.exception.FieldValidationException;
import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.model.VehicleModel;
import com.drivefleet.api.model.VehicleRequest;
import com.drivefleet.api.security.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Add, edit and archive the company's vehicles. */
@Service
@RequiredArgsConstructor
public class VehicleService {

    public static final String UNKNOWN_ADAPTER = "UNKNOWN_ADAPTER";
    private static final Pattern BLUETOOTH_ADDRESS = Pattern.compile("^([0-9A-F]{2}:){5}[0-9A-F]{2}$");

    private final VehicleDao vehicleDao;
    private final VehicleAssignmentDao assignmentDao;
    private final CompanyService companyService;
    private final TenantService tenantService;

    @Transactional(readOnly = true)
    public List<VehicleModel> list(boolean includeArchived) {
        Long companyId = tenantService.companyId();
        List<Vehicle> vehicles = includeArchived
                ? vehicleDao.findByCompanyIdOrderByPlate(companyId)
                : vehicleDao.findByCompanyIdAndArchivedFalseOrderByPlate(companyId);
        Map<Long, VehicleAssignment> current = assignmentDao.findByCompanyIdAndToAtIsNull(companyId).stream()
                .collect(Collectors.toMap(a -> a.getVehicle().getId(), Function.identity()));
        return vehicles.stream().map(v -> toModel(v, current.get(v.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public VehicleModel get(Long id) {
        return toModel(find(id));
    }

    @Transactional
    public VehicleModel create(VehicleRequest request) {
        Long companyId = tenantService.companyId();
        String plate = normalizePlate(request.plate());
        String adapter = normalizeAdapter(request.adapterAddress());
        if (vehicleDao.existsByCompanyIdAndPlate(companyId, plate)) {
            throw duplicatePlate();
        }
        if (adapter != null && vehicleDao.existsByCompanyIdAndAdapterAddress(companyId, adapter)) {
            throw duplicateAdapter();
        }
        Vehicle vehicle = new Vehicle();
        vehicle.setCompany(companyService.current());
        apply(vehicle, request, plate, adapter);
        return toModel(vehicleDao.save(vehicle), null);
    }

    @Transactional
    public VehicleModel update(Long id, VehicleRequest request) {
        Vehicle vehicle = find(id);
        Long companyId = tenantService.companyId();
        String plate = normalizePlate(request.plate());
        String adapter = normalizeAdapter(request.adapterAddress());
        if (vehicleDao.existsByCompanyIdAndPlateAndIdNot(companyId, plate, id)) {
            throw duplicatePlate();
        }
        if (adapter != null && vehicleDao.existsByCompanyIdAndAdapterAddressAndIdNot(companyId, adapter, id)) {
            throw duplicateAdapter();
        }
        apply(vehicle, request, plate, adapter);
        return toModel(vehicleDao.save(vehicle));
    }

    /** Archived vehicles leave the map and lists but keep their history; their driver is taken off them. */
    @Transactional
    public VehicleModel setArchived(Long id, boolean archived) {
        Vehicle vehicle = find(id);
        vehicle.setArchived(archived);
        vehicleDao.save(vehicle);
        if (archived) {
            assignmentDao.closeOpen(vehicle.getCompany().getId(), -1L, vehicle.getId(), Instant.now());
        }
        return toModel(find(id));
    }

    /** The vehicle whose OBD adapter has this Bluetooth address (driver app pairing). */
    @Transactional(readOnly = true)
    public Vehicle findByAdapter(String adapterAddress) {
        String adapter;
        try {
            adapter = normalizeAdapter(adapterAddress);
        } catch (FieldValidationException ex) {
            throw new NotFoundException(UNKNOWN_ADAPTER);
        }
        return vehicleDao.findByCompanyIdAndAdapterAddressAndArchivedFalse(tenantService.companyId(), adapter)
                .orElseThrow(() -> new NotFoundException(UNKNOWN_ADAPTER));
    }

    public Vehicle find(Long id) {
        return vehicleDao.findByIdAndCompanyId(id, tenantService.companyId())
                .orElseThrow(() -> new NotFoundException("Vehicle not found with ID: " + id));
    }

    private VehicleModel toModel(Vehicle v) {
        return toModel(v, assignmentDao.findByVehicleIdAndToAtIsNull(v.getId()).orElse(null));
    }

    static VehicleModel toModel(Vehicle v, VehicleAssignment current) {
        VehicleModel.Ref driver = current == null ? null
                : new VehicleModel.Ref(current.getDriver().getId(), current.getDriver().getName());
        return new VehicleModel(v.getId(), v.getPlate(), v.getMake(), v.getModel(), v.getYear(), v.getFuelType(),
                v.getEngineLitres(), v.getTankLitres(), v.getOdometerKm(), v.getAdapterAddress(), v.isArchived(), driver);
    }

    private static void apply(Vehicle v, VehicleRequest r, String plate, String adapter) {
        v.setPlate(plate);
        v.setMake(blankToNull(r.make()));
        v.setModel(blankToNull(r.model()));
        v.setYear(r.year());
        v.setFuelType(r.fuelType());
        v.setEngineLitres(r.engineLitres());
        v.setTankLitres(r.tankLitres());
        v.setOdometerKm(r.odometerKm());
        v.setAdapterAddress(adapter);
    }

    /** Egyptian plates mix Arabic letters and digits: trim and collapse spaces; Latin letters upper-case. */
    static String normalizePlate(String plate) {
        return plate.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** 00:1d:a5:68:98:8b and 00-1D-A5-68-98-8B both become 00:1D:A5:68:98:8B. */
    static String normalizeAdapter(String address) {
        if (address == null || address.isBlank()) {
            return null;
        }
        String normalized = address.trim().toUpperCase(Locale.ROOT).replace('-', ':');
        if (!BLUETOOTH_ADDRESS.matcher(normalized).matches()) {
            throw new FieldValidationException("adapterAddress", "VALIDATION.ADAPTER_ADDRESS",
                    "Adapter address must look like 00:1D:A5:68:98:8B");
        }
        return normalized;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static DuplicateValueException duplicatePlate() {
        return new DuplicateValueException("plate", "VALIDATION.DUPLICATE_PLATE", "Another vehicle has this plate");
    }

    private static DuplicateValueException duplicateAdapter() {
        return new DuplicateValueException("adapterAddress", "VALIDATION.DUPLICATE_ADAPTER", "Another vehicle has this adapter");
    }
}
