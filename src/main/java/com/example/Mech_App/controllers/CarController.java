package com.example.Mech_App.controllers;

import com.example.Mech_App.bo.Car;
import com.example.Mech_App.configs.AccessGuard;
import com.example.Mech_App.models.CarFilters;
import com.example.Mech_App.services.ServiceFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/car")
@RequiredArgsConstructor
public class CarController {

    private final ServiceFactory serviceFactory;
    private final AccessGuard access;

    @PreAuthorize("@access.canAccessCar(#id)")
    @GetMapping("/get/{id}")
    public ResponseEntity<Car> getCar(@PathVariable Long id) {
        return ResponseEntity.ok(
                serviceFactory.getCarService().getCar(id)
        );
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/create")
    public ResponseEntity<String> createCar(@Valid @RequestBody Car car) {
        serviceFactory.getCarService().createCar(car);
        return ResponseEntity.ok("Car created successfully!");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/edit/{id}")
    public ResponseEntity<String> editCar(
            @PathVariable Long id,
            @Valid @RequestBody Car car
    ) {
        serviceFactory.getCarService().editCar(id, car);
        return ResponseEntity.ok("Car updated successfully!");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> deleteCar(@PathVariable Long id) {
        serviceFactory.getCarService().deleteCar(id);
        return ResponseEntity.ok("Car deleted successfully!");
    }

    @PostMapping("/all")
    public ResponseEntity<Page<Car>> getAllCars(
            @RequestBody CarFilters filters,
            Pageable pageable
    ) {
        Long ownClientId = access.currentClientId();
        if (!access.isAdmin()) {
            // CLIENT: only its own cars, whatever filters were sent
            List<Car> own = ownClientId == null ? List.of()
                    : serviceFactory.getCarService().getAllCarsByCustomer(ownClientId);
            return ResponseEntity.ok(new PageImpl<>(own, pageable, own.size()));
        }
        Page<Car> cars = serviceFactory
                .getCarService()
                .getAllCars(filters, pageable);

        return ResponseEntity.ok(cars);
    }

    @PreAuthorize("@access.isClient(#clientId)")
    @PostMapping("/allByClient/{clientId}")
    public ResponseEntity<List<Car>> getAllCarsByClient(@PathVariable("clientId") Long clientId) {
        List<Car> cars = serviceFactory.getCarService().getAllCarsByCustomer(clientId);
        return ResponseEntity.ok(cars);
    }

}
