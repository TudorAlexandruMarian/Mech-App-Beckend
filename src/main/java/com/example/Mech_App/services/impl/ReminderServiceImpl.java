package com.example.Mech_App.services.impl;

import com.example.Mech_App.bo.DefaultMaintenanceItem;
import com.example.Mech_App.repositories.CarRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import com.example.Mech_App.bo.*;
import com.example.Mech_App.models.CarLastChangesForRemainder;
import com.example.Mech_App.repositories.CarMaintenanceEntryRepository;
import com.example.Mech_App.repositories.ReminderRepository;
import com.example.Mech_App.services.ReminderService;
import com.example.Mech_App.services.ServiceFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderServiceImpl implements ReminderService {

    private final ReminderRepository reminderRepository;
    private final CarMaintenanceEntryRepository carMaintenanceEntryRepository;
    private final ServiceFactory serviceFactory;
    private final CarRepository carRepository;
    private final PlatformTransactionManager transactionManager;

    private static final ZoneId ZONE = ZoneId.of("Europe/Bucharest");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    /**
     * Runs for every car; each car is evaluated in its own transaction, so a failure on one car
     * neither stops the others nor leaves a reminder saved without its entry being marked.
     */
    @Override
    public void createReminders() {
        int created = 0;
        for (Car car : carRepository.findAll()) {
            created += createRemindersForCar(car);
        }
        log.info("Reminder check finished, {} reminder(s) created", created);
    }

    @Override
    public int createRemindersForCar(Long carId) {
        return carRepository.findById(carId).map(this::createRemindersForCar).orElse(0);
    }

    /**
     * Evaluates one car in its own (new) transaction. REQUIRES_NEW matters: this is also called
     * right after another transaction commits, where joining the finished one would lose the writes.
     * Never throws: a failing car is logged and skipped.
     */
    private int createRemindersForCar(Car car) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            Integer n = tx.execute(status -> checkCarItemsAndNotify(
                    serviceFactory.getCarMaintenanceEntryService().findLatestChangesByCarForReminder(car.getId()), car));
            return n != null ? n : 0;
        } catch (Exception e) {
            log.error("Reminder check failed for car {}", car.getId(), e);
            return 0;
        }
    }

    /** @return number of reminders created for this car */
    public int checkCarItemsAndNotify(CarLastChangesForRemainder elementToCheck, Car car) {
        Long currentOdometer = elementToCheck.getCurrentOdometer();
        LocalDate today = LocalDate.now(ZONE);
        int created = 0;

        for (CarLastChangesForRemainder.ItemToCheck itemCheck : elementToCheck.getItemsToCheck()) {
            CarMaintenanceEntry entry = itemCheck.getCarMaintenanceEntry();
            DefaultMaintenanceItem item = itemCheck.getDefaultMaintenanceItem();
            ServiceEntry changedIn = itemCheck.getServiceEntry();
            if (entry == null || item == null || changedIn == null) continue;
            if (Boolean.TRUE.equals(entry.getRemainderSent())) continue;
            // idempotency: never two reminders for the same change
            if (reminderRepository.existsByCarMaintenanceEntry(entry.getId())) {
                markSent(entry);
                continue;
            }

            String message = null;

            Long changedAtKm = changedIn.getOdometer();
            if (item.getMaxLifeKm() != null && changedAtKm != null && currentOdometer != null
                    && currentOdometer >= changedAtKm + item.getMaxLifeKm()) {
                message = "Mașina cu numărul de înmatriculare " + car.getLicenseNo()
                        + " a depășit durata de viață a elementului de mentenanță " + item.getName()
                        + " (maxim " + item.getMaxLifeKm() + " km). Ultima schimbare a fost la " + changedAtKm
                        + " km, iar mașina are acum " + currentOdometer + " km.";
            }

            LocalDateTime changedAt = changedIn.getFinishDate() != null ? changedIn.getFinishDate() : changedIn.getEntryDate();
            if (message == null && item.getMaxLifeTime() != null && changedAt != null) {
                LocalDate dueDate = changedAt.toLocalDate().plusDays(item.getMaxLifeTime());
                if (!today.isBefore(dueDate)) {
                    message = "Mașina cu numărul de înmatriculare " + car.getLicenseNo()
                            + " a depășit durata de viață a elementului de mentenanță " + item.getName()
                            + " (maxim " + item.getMaxLifeTime() + " zile). Ultima schimbare a fost pe data de "
                            + changedAt.toLocalDate().format(DATE_FORMAT) + ".";
                }
            }

            if (message != null) {
                reminderRepository.save(Remainder.builder()
                        .carId(car.getId())
                        .carMaintenanceEntry(entry.getId())
                        .clientId(car.getClientId())
                        .sawByAdmin(false)
                        .sawByClient(false)
                        .message(message)
                        .build());
                markSent(entry);
                created++;
            }
        }
        return created;
    }

    private void markSent(CarMaintenanceEntry entry) {
        entry.setRemainderSent(true);
        carMaintenanceEntryRepository.save(entry);
    }

    @Override
    public Page<Remainder> findAllRemindersByClientId(Long clientId, Pageable pageable) {
        return reminderRepository.findAllByClientIdOrderByIdDesc(clientId, pageable);
    }
    @Override
    public Page<Remainder> findAllRemindersForAdmin(Pageable pageable) {
        return reminderRepository.findAllByOrderByIdDesc(pageable);
    }
    @Override
    public Page<Remainder> findAllRemindersForAdminNew(Pageable pageable) {
        return reminderRepository.findAllBySawByAdminOrderByIdDesc(false, pageable);
    }
    @Override
    public void updateReminderStatusByAdmin(Long reminderId){
        Remainder existingReminder= reminderRepository.findByIdRequired(reminderId);
        existingReminder.setSawByAdmin(true);
        reminderRepository.save(existingReminder);
    }

    @Override
    public void updateReminderStatusByClient(Long reminderId){
        Remainder existingReminder= reminderRepository.findByIdRequired(reminderId);
        existingReminder.setSawByClient(true);
        reminderRepository.save(existingReminder);
    }
}
