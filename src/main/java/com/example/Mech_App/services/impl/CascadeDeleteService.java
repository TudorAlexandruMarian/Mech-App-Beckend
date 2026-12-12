package com.example.Mech_App.services.impl;

import com.example.Mech_App.bo.Car;
import com.example.Mech_App.bo.CarMaintenanceEntry;
import com.example.Mech_App.bo.ServiceEntry;
import com.example.Mech_App.repositories.CarMaintenanceEntryRepository;
import com.example.Mech_App.repositories.CarRepository;
import com.example.Mech_App.repositories.ClientRepository;
import com.example.Mech_App.repositories.DocumentRepository;
import com.example.Mech_App.repositories.ReminderRepository;
import com.example.Mech_App.repositories.ServiceEntryRepository;
import com.example.Mech_App.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Single place that knows the dependency graph between tables, so that a delete never leaves orphans:
 * <pre>
 * Client ─┬─ User
 *         ├─ Reminder (clientId)
 *         └─ Car ─┬─ Reminder (carId)
 *                 ├─ CarMaintenanceEntry ── Reminder (carMaintenanceEntry)
 *                 └─ ServiceEntry ─┬─ CarMaintenanceEntry
 *                                  └─ Document (rows only; files on disk are left to the DMS)
 * DefaultMaintenanceItem ── CarMaintenanceEntry ── Reminder
 * </pre>
 * Relationships are plain Long columns without FKs, so the order below matters: children first.
 */
@Service
@RequiredArgsConstructor
public class CascadeDeleteService {

    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final CarRepository carRepository;
    private final ServiceEntryRepository serviceEntryRepository;
    private final CarMaintenanceEntryRepository carMaintenanceEntryRepository;
    private final ReminderRepository reminderRepository;
    private final DocumentRepository documentRepository;

    @Transactional
    public void deleteMaintenanceEntries(List<CarMaintenanceEntry> entries) {
        if (entries.isEmpty()) return;
        List<Long> ids = entries.stream().map(CarMaintenanceEntry::getId).toList();
        reminderRepository.deleteByCarMaintenanceEntryIn(ids);
        carMaintenanceEntryRepository.deleteAllInBatch(entries);
    }

    @Transactional
    public void deleteServiceEntries(List<Long> serviceEntryIds) {
        if (serviceEntryIds.isEmpty()) return;
        deleteMaintenanceEntries(carMaintenanceEntryRepository.findByServiceEntryIdIn(serviceEntryIds));
        documentRepository.deleteByServiceEntryIdIn(serviceEntryIds);
        serviceEntryRepository.deleteAllByIdInBatch(serviceEntryIds);
    }

    @Transactional
    public void deleteCar(Long carId) {
        List<Long> serviceEntryIds = serviceEntryRepository.findByCarId(carId).stream()
                .map(ServiceEntry::getId)
                .toList();
        deleteServiceEntries(serviceEntryIds);
        // entries linked to the car but not (or no longer) to one of its service entries
        deleteMaintenanceEntries(carMaintenanceEntryRepository.findByCarId(carId));
        reminderRepository.deleteByCarId(carId);
        carRepository.deleteById(carId);
    }

    @Transactional
    public void deleteClient(Long clientId) {
        for (Car car : carRepository.findByClientId(clientId)) {
            deleteCar(car.getId());
        }
        reminderRepository.deleteByClientId(clientId);
        userRepository.findByClientId(clientId).ifPresent(userRepository::delete);
        clientRepository.deleteById(clientId);
    }

    @Transactional
    public void deleteDefaultMaintenanceItem(Long itemId) {
        deleteMaintenanceEntries(carMaintenanceEntryRepository.findByDefaultMaintenanceItemId(itemId));
    }
}
