package com.movingservice.fleet;

import com.movingservice.common.ApiResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff")
@RequiredArgsConstructor
public class StaffFleetController {

    private final FleetService fleetService;

    @GetMapping("/vehicles/available")
    public ApiResponse<List<VehicleResponse>> availableVehicles(@RequestParam(required = false) Long vehicleTypeId) {
        return ApiResponse.ok(fleetService.listAvailableVehicles(vehicleTypeId));
    }

    @GetMapping("/workers/available")
    public ApiResponse<List<WorkerResponse>> availableWorkers() {
        return ApiResponse.ok(fleetService.listAvailableWorkers());
    }
}
