package com.example.Mech_App.events;

/**
 * Published when data that drives reminders changes for a car (service entry or maintenance entry
 * created/edited). Handled after the transaction commits, see {@link ReminderRecalculationListener}.
 */
public record CarMaintenanceDataChangedEvent(Long carId) {
}
