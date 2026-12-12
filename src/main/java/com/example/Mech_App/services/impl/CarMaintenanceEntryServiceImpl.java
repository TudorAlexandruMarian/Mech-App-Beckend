package com.example.Mech_App.services.impl;

import com.example.Mech_App.bo.CarMaintenanceEntry;
import com.example.Mech_App.bo.DefaultMaintenanceItem;
import com.example.Mech_App.bo.ServiceEntry;
import com.example.Mech_App.configs.CustomResponseStatusException;
import com.example.Mech_App.enums.ServiceStatus;
import com.example.Mech_App.models.CarLastChangesForRemainder;
import com.example.Mech_App.models.CarMaintenanceEntryComplete;
import com.example.Mech_App.models.CarMaintenanceEntryFilters;
import com.example.Mech_App.repositories.CarMaintenanceEntryRepository;
import com.example.Mech_App.repositories.DefaultMaintenanceItemRepository;
import com.example.Mech_App.repositories.ServiceEntryRepository;
import com.example.Mech_App.services.CarMaintenanceEntryService;
import com.example.Mech_App.specifications.CarMaintenanceEntrySpecification;
import com.example.Mech_App.events.CarMaintenanceDataChangedEvent;
import jakarta.transaction.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CarMaintenanceEntryServiceImpl implements CarMaintenanceEntryService {

    private final CarMaintenanceEntryRepository repository;
    private final ServiceEntryRepository serviceEntryRepository;
    private final DefaultMaintenanceItemRepository defaultMaintenanceItemRepository;
    private final CascadeDeleteService cascadeDeleteService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void createCarMaintenanceEntry(CarMaintenanceEntry entry) {
        entry.setId(null);
        entry.setRemainderSent(false);
        validateAndNormalize(entry);
        repository.save(entry);
        eventPublisher.publishEvent(new CarMaintenanceDataChangedEvent(entry.getCarId()));
    }

    @Override
    public CarMaintenanceEntry getCarMaintenanceEntry(Long id) {
        return repository.findByIdRequired(id);
    }

    @Override
    @Transactional
    public void editCarMaintenanceEntry(Long id, CarMaintenanceEntry newData) {
        CarMaintenanceEntry existing = repository.findByIdRequired(id);
        Long previousCarId = existing.getCarId();
        validateAndNormalize(newData);
        boolean referenceChanged = !Objects.equals(existing.getServiceEntryId(), newData.getServiceEntryId())
                || !Objects.equals(existing.getDefaultMaintenanceItemId(), newData.getDefaultMaintenanceItemId());
        existing.setCarId(newData.getCarId());
        existing.setServiceEntryId(newData.getServiceEntryId());
        existing.setDefaultMaintenanceItemId(newData.getDefaultMaintenanceItemId());
        existing.setDescriptions(newData.getDescriptions());
        if (referenceChanged) {
            // it now describes another change: let the scheduler evaluate it again
            existing.setRemainderSent(false);
        }
        eventPublisher.publishEvent(new CarMaintenanceDataChangedEvent(existing.getCarId()));
        if (!Objects.equals(previousCarId, existing.getCarId())) {
            eventPublisher.publishEvent(new CarMaintenanceDataChangedEvent(previousCarId));
        }
    }

    @Override
    @Transactional
    public void deleteCarMaintenanceEntry(Long id) {
        CarMaintenanceEntry entry = repository.findByIdRequired(id);
        cascadeDeleteService.deleteMaintenanceEntries(List.of(entry));
    }

    /** Service entry and item must exist; the car is always taken from the service entry. */
    private void validateAndNormalize(CarMaintenanceEntry entry) {
        if (entry.getServiceEntryId() == null) {
            throw badRequest("Lucrarea (service entry) este obligatorie.");
        }
        ServiceEntry serviceEntry = serviceEntryRepository.findById(entry.getServiceEntryId())
                .orElseThrow(() -> badRequest("Lucrarea selectată nu există."));
        if (entry.getCarId() != null && !Objects.equals(entry.getCarId(), serviceEntry.getCarId())) {
            throw badRequest("Mașina nu corespunde cu mașina lucrării.");
        }
        entry.setCarId(serviceEntry.getCarId());
        if (entry.getDefaultMaintenanceItemId() == null
                || !defaultMaintenanceItemRepository.existsById(entry.getDefaultMaintenanceItemId())) {
            throw badRequest("Elementul de mentenanță selectat nu există.");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // "Latest change per maintenance item" for a car.
    // Chosen by the date of the service entry (finish date, else entry date), then odometer, then id,
    // and ignoring cancelled service entries. Using MAX(id) was wrong for entries added after the fact.
    // ---------------------------------------------------------------------------------------------

    private record EntryWithService(CarMaintenanceEntry entry, ServiceEntry serviceEntry) {
    }

    private static LocalDateTime effectiveDate(ServiceEntry se) {
        return se.getFinishDate() != null ? se.getFinishDate() : se.getEntryDate();
    }

    private static final Comparator<EntryWithService> CHRONOLOGICAL = Comparator
            .comparing((EntryWithService e) -> effectiveDate(e.serviceEntry()), Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(e -> e.serviceEntry().getOdometer(), Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(e -> e.entry().getId());

    private List<EntryWithService> latestEntriesPerItem(Long carId) {
        List<CarMaintenanceEntry> entries = repository.findByCarId(carId);
        List<Long> serviceEntryIds = entries.stream()
                .map(CarMaintenanceEntry::getServiceEntryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, ServiceEntry> servicesById = serviceEntryRepository.findAllById(serviceEntryIds).stream()
                .collect(Collectors.toMap(ServiceEntry::getId, Function.identity()));

        return entries.stream()
                .filter(e -> e.getDefaultMaintenanceItemId() != null)
                .map(e -> new EntryWithService(e, servicesById.get(e.getServiceEntryId())))
                .filter(e -> e.serviceEntry() != null && e.serviceEntry().getStatus() != ServiceStatus.ANULAT)
                .collect(Collectors.groupingBy(e -> e.entry().getDefaultMaintenanceItemId()))
                .values().stream()
                .map(group -> group.stream().max(CHRONOLOGICAL).orElseThrow())
                .toList();
    }

    private Map<Long, DefaultMaintenanceItem> itemsFor(List<EntryWithService> latest) {
        List<Long> itemIds = latest.stream().map(e -> e.entry().getDefaultMaintenanceItemId()).distinct().toList();
        return defaultMaintenanceItemRepository.findAllById(itemIds).stream()
                .collect(Collectors.toMap(DefaultMaintenanceItem::getId, Function.identity()));
    }

    @Override
    public List<CarMaintenanceEntryComplete> findLatestChangesByCar(Long carId) {
        List<EntryWithService> latest = latestEntriesPerItem(carId);
        Map<Long, DefaultMaintenanceItem> itemsById = itemsFor(latest);
        List<CarMaintenanceEntryComplete> response = new ArrayList<>();
        for (EntryWithService e : latest) {
            response.add(CarMaintenanceEntryComplete.builder()
                    .carMaintenanceEntry(e.entry())
                    .defaultMaintenanceItem(itemsById.get(e.entry().getDefaultMaintenanceItemId()))
                    .serviceEntry(e.serviceEntry())
                    .build());
        }
        return response;
    }

    @Override
    public CarLastChangesForRemainder findLatestChangesByCarForReminder(Long carId) {
        List<EntryWithService> latest = latestEntriesPerItem(carId);
        Map<Long, DefaultMaintenanceItem> itemsById = itemsFor(latest);
        List<CarLastChangesForRemainder.ItemToCheck> itemsToCheck = new ArrayList<>();
        for (EntryWithService e : latest) {
            DefaultMaintenanceItem item = itemsById.get(e.entry().getDefaultMaintenanceItemId());
            if (item == null) continue;
            itemsToCheck.add(CarLastChangesForRemainder.ItemToCheck.builder()
                    .carMaintenanceEntry(e.entry())
                    .defaultMaintenanceItem(item)
                    .serviceEntry(e.serviceEntry())
                    .build());
        }
        // Current mileage = highest odometer of the car's non-cancelled service entries
        ServiceEntry highest = serviceEntryRepository.findByCarId(carId).stream()
                .filter(se -> se.getStatus() != ServiceStatus.ANULAT && se.getOdometer() != null)
                .max(Comparator.comparing(ServiceEntry::getOdometer))
                .orElse(null);

        CarLastChangesForRemainder response = new CarLastChangesForRemainder();
        response.setItemsToCheck(itemsToCheck);
        response.setLastServiceEntry(highest);
        response.setCurrentOdometer(highest != null ? highest.getOdometer() : null);
        return response;
    }

    @Override
    public Page<CarMaintenanceEntry> getAllCarMaintenanceEntries(
            CarMaintenanceEntryFilters filters,
            Pageable pageable
    ) {
        return repository.findAll(
                CarMaintenanceEntrySpecification.withFilters(
                        null,
                        filters.getServiceEntryId(),
                        null
                ),
                pageable
        );
    }

    private static CustomResponseStatusException badRequest(String message) {
        return new CustomResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
