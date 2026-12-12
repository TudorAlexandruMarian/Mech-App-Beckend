package com.example.Mech_App.configs;

import com.example.Mech_App.bo.Car;
import com.example.Mech_App.enums.UserRole;
import com.example.Mech_App.repositories.CarMaintenanceEntryRepository;
import com.example.Mech_App.repositories.CarRepository;
import com.example.Mech_App.repositories.DocumentRepository;
import com.example.Mech_App.repositories.ReminderRepository;
import com.example.Mech_App.repositories.ServiceEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Ownership checks used from {@code @PreAuthorize("@access.xxx(...)")}.
 * ADMIN can access everything; CLIENT only the data linked to its own clientId.
 * Every method returns false (=> 403) when the resource does not exist or belongs to someone else.
 */
@Component("access")
@RequiredArgsConstructor
public class AccessGuard {

    private final CarRepository carRepository;
    private final ServiceEntryRepository serviceEntryRepository;
    private final CarMaintenanceEntryRepository carMaintenanceEntryRepository;
    private final ReminderRepository reminderRepository;
    private final DocumentRepository documentRepository;

    public JwtPrincipal principal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof JwtPrincipal p) {
            return p;
        }
        return null;
    }

    public boolean isAdmin() {
        JwtPrincipal p = principal();
        return p != null && UserRole.ADMIN.name().equals(p.getRole());
    }

    /** clientId of the logged-in CLIENT, or null for ADMIN / anonymous. */
    public Long currentClientId() {
        JwtPrincipal p = principal();
        if (p == null || !UserRole.CLIENT.name().equals(p.getRole())) return null;
        return p.getClientId();
    }

    public boolean isClient(Long clientId) {
        if (isAdmin()) return true;
        Long own = currentClientId();
        return own != null && Objects.equals(own, clientId);
    }

    public boolean canAccessCar(Long carId) {
        if (isAdmin()) return true;
        if (carId == null) return false;
        return carRepository.findById(carId)
                .map(Car::getClientId)
                .map(this::isClient)
                .orElse(false);
    }

    public boolean canAccessServiceEntry(Long serviceEntryId) {
        if (isAdmin()) return true;
        if (serviceEntryId == null) return false;
        return serviceEntryRepository.findById(serviceEntryId)
                .map(se -> canAccessCar(se.getCarId()))
                .orElse(false);
    }

    public boolean canAccessMaintenanceEntry(Long entryId) {
        if (isAdmin()) return true;
        if (entryId == null) return false;
        return carMaintenanceEntryRepository.findById(entryId)
                .map(e -> canAccessCar(e.getCarId()))
                .orElse(false);
    }

    public boolean canAccessReminder(Long reminderId) {
        if (isAdmin()) return true;
        if (reminderId == null) return false;
        return reminderRepository.findById(reminderId)
                .map(r -> isClient(r.getClientId()))
                .orElse(false);
    }

    public boolean canAccessDocument(Long documentId) {
        if (isAdmin()) return true;
        if (documentId == null) return false;
        return documentRepository.findById(documentId)
                .map(d -> canAccessServiceEntry(d.getServiceEntryId()))
                .orElse(false);
    }

    /** Ids of the cars owned by the logged-in CLIENT (empty for others). */
    public List<Long> currentClientCarIds() {
        Long clientId = currentClientId();
        if (clientId == null) return List.of();
        return carRepository.findByClientId(clientId).stream().map(Car::getId).toList();
    }
}
