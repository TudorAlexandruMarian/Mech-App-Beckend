package com.example.Mech_App.services.impl;

import com.example.Mech_App.bo.Car;
import com.example.Mech_App.models.CarFilters;
import com.example.Mech_App.repositories.CarMaintenanceEntryRepository;
import com.example.Mech_App.repositories.CarRepository;
import com.example.Mech_App.repositories.ClientRepository;
import com.example.Mech_App.configs.CustomResponseStatusException;
import org.springframework.http.HttpStatus;
import com.example.Mech_App.repositories.ReminderRepository;
import com.example.Mech_App.repositories.ServiceEntryRepository;
import com.example.Mech_App.services.CarService;
import com.example.Mech_App.specifications.CarSpecification;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CarServiceImpl implements CarService {

    private final CarRepository carRepository;
    private final ClientRepository clientRepository;
    private final ServiceEntryRepository serviceEntryRepository;
    private final CarMaintenanceEntryRepository carMaintenanceEntryRepository;
    private final ReminderRepository reminderRepository;
    private final CascadeDeleteService cascadeDeleteService;

    @Override
    @Transactional
    public void createCar(Car car) {
        car.setId(null);
        normalizeAndValidate(car, null);
        carRepository.save(car);
    }

    @Override
    public Car getCar(Long id) {
        return carRepository.findByIdRequired(id);
    }

    @Override
    @Transactional
    public void editCar(Long id, Car newCarData) {
        Car existingCar = carRepository.findByIdRequired(id);
        normalizeAndValidate(newCarData, id);

        existingCar.setClientId(newCarData.getClientId());
        existingCar.setMark(newCarData.getMark());
        existingCar.setModel(newCarData.getModel());
        existingCar.setYear(newCarData.getYear());
        existingCar.setLicenseNo(newCarData.getLicenseNo());
        existingCar.setVin(newCarData.getVin());
        existingCar.setFuel(newCarData.getFuel());
        existingCar.setCarossery(newCarData.getCarossery());
        existingCar.setEngine(newCarData.getEngine());
        existingCar.setColor(newCarData.getColor());
        existingCar.setTransmission(newCarData.getTransmission());
        existingCar.setCarType(newCarData.getCarType());
    }

    @Override
    @Transactional
    public void deleteCar(Long id) {
        carRepository.findByIdRequired(id);
        cascadeDeleteService.deleteCar(id);
    }

    @Override
    public Page<Car> getAllCars(CarFilters filters, Pageable pageable) {
        return carRepository.findAll(
                CarSpecification.withFilters(
                        null,
                        null,
                        filters.getLicenseNo(),
                        null
                ),
                pageable
        );
    }

    @Override
    public List<Car> getAll() {
        return carRepository.findAll();
    }


    @Override
    public List<Car> getAllCarsByCustomer(Long clientId) {
        return carRepository.findByClientId(clientId);
    }



    /** "b 123  abc" -> "B 123 ABC". Blank -> null. */
    static String normalizeLicenseNo(String licenseNo) {
        if (licenseNo == null || licenseNo.isBlank()) return null;
        return licenseNo.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** VINs never contain spaces: " wvw zzz1jz... " -> "WVWZZZ1JZ...". Blank -> null. */
    static String normalizeVin(String vin) {
        if (vin == null || vin.isBlank()) return null;
        return vin.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /** Upper-cases plate/VIN and enforces: owner exists, plate required and unique, VIN unique (case-insensitive). */
    private void normalizeAndValidate(Car car, Long selfId) {
        car.setLicenseNo(normalizeLicenseNo(car.getLicenseNo()));
        car.setVin(normalizeVin(car.getVin()));

        if (car.getClientId() == null || !clientRepository.existsById(car.getClientId())) {
            throw new CustomResponseStatusException(HttpStatus.BAD_REQUEST, "Clientul selectat nu există.");
        }
        if (car.getLicenseNo() == null) {
            throw new CustomResponseStatusException(HttpStatus.BAD_REQUEST, "Numărul de înmatriculare este obligatoriu.");
        }
        boolean plateTaken = selfId == null
                ? carRepository.existsByLicenseNoIgnoreCase(car.getLicenseNo())
                : carRepository.existsByLicenseNoIgnoreCaseAndIdNot(car.getLicenseNo(), selfId);
        if (plateTaken) {
            throw new CustomResponseStatusException(HttpStatus.CONFLICT,
                    "Există deja o mașină cu numărul de înmatriculare " + car.getLicenseNo() + ".");
        }
        if (car.getVin() != null) {
            boolean vinTaken = selfId == null
                    ? carRepository.existsByVinIgnoreCase(car.getVin())
                    : carRepository.existsByVinIgnoreCaseAndIdNot(car.getVin(), selfId);
            if (vinTaken) {
                throw new CustomResponseStatusException(HttpStatus.CONFLICT,
                        "Există deja o mașină cu VIN-ul " + car.getVin() + ".");
            }
        }
    }
}
