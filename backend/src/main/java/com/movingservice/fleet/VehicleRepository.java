package com.movingservice.fleet;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    @EntityGraph(attributePaths = "vehicleType")
    List<Vehicle> findAllByOrderByIdAsc();

    @EntityGraph(attributePaths = "vehicleType")
    List<Vehicle> findByStatusOrderByIdAsc(Vehicle.Status status);

    @EntityGraph(attributePaths = "vehicleType")
    List<Vehicle> findByStatusAndVehicleTypeIdOrderByIdAsc(Vehicle.Status status, Long vehicleTypeId);

    boolean existsByLicensePlateIgnoreCase(String licensePlate);

    boolean existsByLicensePlateIgnoreCaseAndIdNot(String licensePlate, Long id);
}
