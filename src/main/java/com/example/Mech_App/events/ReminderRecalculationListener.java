package com.example.Mech_App.events;

import com.example.Mech_App.services.ReminderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Recomputes the reminders of a car as soon as its service/maintenance data is saved,
 * instead of waiting for the 6-hourly scheduler (which still runs as a safety net).
 *
 * AFTER_COMMIT: the calculation sees the committed data, and a reminder problem can never
 * roll back or fail the user's save. fallbackExecution: also runs if published outside a transaction.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReminderRecalculationListener {

    private final ReminderService reminderService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCarMaintenanceDataChanged(CarMaintenanceDataChangedEvent event) {
        if (event.carId() == null) return;
        int created = reminderService.createRemindersForCar(event.carId());
        if (created > 0) {
            log.info("{} reminder(s) created for car {} after a save", created, event.carId());
        }
    }
}
