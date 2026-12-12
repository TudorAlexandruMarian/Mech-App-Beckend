package com.example.Mech_App.services.impl;

import com.example.Mech_App.bo.Car;
import com.example.Mech_App.bo.ServiceEntry;
import com.example.Mech_App.configs.CustomResponseStatusException;
import com.example.Mech_App.enums.ServiceStatus;
import com.example.Mech_App.models.ServiceEntryFilters;
import com.example.Mech_App.repositories.CarRepository;
import com.example.Mech_App.repositories.ServiceEntryRepository;
import com.example.Mech_App.services.ServiceEntryService;
import com.example.Mech_App.specifications.ServiceEntrySpecification;
import com.example.Mech_App.events.CarMaintenanceDataChangedEvent;
import jakarta.transaction.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ServiceEntryServiceImpl implements ServiceEntryService {

    /**
     * Allowed status changes (staying in the same status is always allowed).
     * FINALIZAT can only be reopened to IN_LUCRU, ANULAT can only be restored to NOU.
     */
    private static final Map<ServiceStatus, Set<ServiceStatus>> TRANSITIONS = Map.of(
            ServiceStatus.NOU, EnumSet.of(ServiceStatus.IN_LUCRU, ServiceStatus.FINALIZAT, ServiceStatus.ANULAT),
            ServiceStatus.IN_LUCRU, EnumSet.of(ServiceStatus.NOU, ServiceStatus.FINALIZAT, ServiceStatus.ANULAT),
            ServiceStatus.FINALIZAT, EnumSet.of(ServiceStatus.IN_LUCRU),
            ServiceStatus.ANULAT, EnumSet.of(ServiceStatus.NOU)
    );

    private final ServiceEntryRepository serviceEntryRepository;
    private final CarRepository carRepository;
    private final CascadeDeleteService cascadeDeleteService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void createServiceEntry(ServiceEntry serviceEntry) {
        serviceEntry.setId(null);
        if (serviceEntry.getStatus() == null) {
            serviceEntry.setStatus(ServiceStatus.NOU);
        }
        if (serviceEntry.getEntryDate() == null) {
            serviceEntry.setEntryDate(LocalDateTime.now());
        }
        validateAndNormalize(serviceEntry, null);
        serviceEntryRepository.save(serviceEntry);
        // a higher odometer can make other items of the car due
        eventPublisher.publishEvent(new CarMaintenanceDataChangedEvent(serviceEntry.getCarId()));
    }

    @Override
    public ServiceEntry getServiceEntry(Long id) {
        return serviceEntryRepository.findByIdRequired(id);
    }

    @Override
    @Transactional
    public void editServiceEntry(Long id, ServiceEntry newData) {
        ServiceEntry existing = serviceEntryRepository.findByIdRequired(id);

        if (newData.getCarId() != null && !Objects.equals(newData.getCarId(), existing.getCarId())) {
            throw badRequest("Mașina unei lucrări nu poate fi schimbată. Creează o lucrare nouă pentru cealaltă mașină.");
        }
        ServiceStatus from = existing.getStatus() != null ? existing.getStatus() : ServiceStatus.NOU;
        ServiceStatus to = newData.getStatus() != null ? newData.getStatus() : from;
        if (from != to && !TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw badRequest("Statusul nu poate fi schimbat din " + from + " în " + to + ".");
        }

        ServiceEntry candidate = new ServiceEntry();
        candidate.setCarId(existing.getCarId());
        candidate.setEntryDate(newData.getEntryDate() != null ? newData.getEntryDate() : existing.getEntryDate());
        candidate.setFinishDate(newData.getFinishDate());
        candidate.setStatus(to);
        candidate.setOdometer(newData.getOdometer());
        validateAndNormalize(candidate, id);

        existing.setCustomerId(candidate.getCustomerId());
        existing.setEntryDate(candidate.getEntryDate());
        existing.setFinishDate(candidate.getFinishDate());
        existing.setInitialDescription(newData.getInitialDescription());
        existing.setFinalDescription(newData.getFinalDescription());
        existing.setStatus(to);
        existing.setPartsTotalPrice(newData.getPartsTotalPrice());
        existing.setLaborTotalCost(newData.getLaborTotalCost());
        existing.setOdometer(candidate.getOdometer());
        eventPublisher.publishEvent(new CarMaintenanceDataChangedEvent(existing.getCarId()));
    }

    /**
     * Business rules shared by create and edit. Also sets customerId from the car,
     * so it can never be missing or point to another client.
     */
    private void validateAndNormalize(ServiceEntry entry, Long selfId) {
        if (entry.getCarId() == null) {
            throw badRequest("Mașina este obligatorie.");
        }
        Car car = carRepository.findById(entry.getCarId())
                .orElseThrow(() -> badRequest("Mașina selectată nu există."));
        entry.setCustomerId(car.getClientId());

        LocalDateTime latestAllowed = LocalDateTime.now().plusDays(1); // tolerance for time zones
        if (entry.getEntryDate() != null && entry.getEntryDate().isAfter(latestAllowed)) {
            throw badRequest("Data intrării nu poate fi în viitor.");
        }
        if (entry.getFinishDate() != null) {
            if (entry.getFinishDate().isAfter(latestAllowed)) {
                throw badRequest("Data finalizării nu poate fi în viitor.");
            }
            if (entry.getEntryDate() != null
                    && entry.getFinishDate().toLocalDate().isBefore(entry.getEntryDate().toLocalDate())) {
                throw badRequest("Data finalizării nu poate fi înaintea datei de intrare.");
            }
        }
        if (entry.getStatus() == ServiceStatus.FINALIZAT) {
            if (entry.getFinishDate() == null) {
                throw badRequest("O lucrare finalizată trebuie să aibă data finalizării.");
            }
            if (entry.getOdometer() == null) {
                throw badRequest("O lucrare finalizată trebuie să aibă kilometrajul.");
            }
        }
        if (entry.getOdometer() != null && entry.getStatus() != ServiceStatus.ANULAT) {
            validateOdometerOrder(entry, selfId);
        }
    }

    /** The odometer may not go backwards compared with the car's other (non-cancelled) entries, ordered by entry date. */
    private void validateOdometerOrder(ServiceEntry entry, Long selfId) {
        LocalDateTime date = entry.getEntryDate();
        for (ServiceEntry other : serviceEntryRepository.findByCarId(entry.getCarId())) {
            if (Objects.equals(other.getId(), selfId)
                    || other.getOdometer() == null
                    || other.getStatus() == ServiceStatus.ANULAT
                    || other.getEntryDate() == null
                    || date == null) {
                continue;
            }
            if (other.getEntryDate().isBefore(date) && entry.getOdometer() < other.getOdometer()) {
                throw badRequest("Kilometrajul (" + entry.getOdometer() + " km) este mai mic decât la o lucrare anterioară a mașinii ("
                        + other.getOdometer() + " km).");
            }
            if (other.getEntryDate().isAfter(date) && entry.getOdometer() > other.getOdometer()) {
                throw badRequest("Kilometrajul (" + entry.getOdometer() + " km) este mai mare decât la o lucrare ulterioară a mașinii ("
                        + other.getOdometer() + " km).");
            }
        }
    }

    private static CustomResponseStatusException badRequest(String message) {
        return new CustomResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    @Override
    @Transactional
    public void deleteServiceEntry(Long id) {
        serviceEntryRepository.findByIdRequired(id);
        cascadeDeleteService.deleteServiceEntries(List.of(id));
    }

    @Override
    public Page<ServiceEntry> getServiceEntriesForCars(List<Long> carIds, Long carId, Pageable pageable) {
        if (carIds == null || carIds.isEmpty()) {
            return Page.empty(pageable);
        }
        Pageable sortedPageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "id")
        );
        return serviceEntryRepository.findAll(
                ServiceEntrySpecification.withFilters(carId, null, null, null, null)
                        .and((root, query, cb) -> root.get("carId").in(carIds)),
                sortedPageable
        );
    }

    @Override
    public Page<ServiceEntry> getAllServiceEntries(ServiceEntryFilters filters, Pageable pageable) {
        Pageable sortedPageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "id")
        );

        return serviceEntryRepository.findAll(
                ServiceEntrySpecification.withFilters(
                        filters.getCarId(),
                        filters.getCustomerId(),
                        null,
                        null,
                        null
                ),
                sortedPageable
        );
    }

    @Override
    public ServiceEntry getLastEntryByCar(Long carId) {
        Optional<ServiceEntry> serviceEntry = serviceEntryRepository.findTopByCarIdOrderByFinishDateDesc(carId);
        return serviceEntry.orElse(null);
    }


    @Override
    public List<ServiceEntry> getByIds(List<Long> ids) {
        return serviceEntryRepository.findByIdIn(ids);
    }


}
