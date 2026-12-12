package com.example.Mech_App.controllers;

import com.example.Mech_App.configs.AccessGuard;
import java.util.List;

import com.example.Mech_App.bo.ServiceEntry;
import com.example.Mech_App.models.ServiceEntryFilters;
import com.example.Mech_App.services.ServiceFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/service-entry")
@RequiredArgsConstructor
public class ServiceEntryController {

    private final ServiceFactory serviceFactory;
    private final AccessGuard access;

    @PreAuthorize("@access.canAccessServiceEntry(#id)")
    @GetMapping("/get/{id}")
    public ResponseEntity<ServiceEntry> getServiceEntry(@PathVariable Long id) {
        return ResponseEntity.ok(
                serviceFactory.getServiceEntryService().getServiceEntry(id)
        );
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/create")
    public ResponseEntity<String> createServiceEntry(@Valid @RequestBody ServiceEntry serviceEntry) {
        serviceFactory.getServiceEntryService().createServiceEntry(serviceEntry);
        return ResponseEntity.ok("Service entry created successfully!");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/edit/{id}")
    public ResponseEntity<String> editServiceEntry(
            @PathVariable Long id,
            @Valid @RequestBody ServiceEntry serviceEntry
    ) {
        serviceFactory.getServiceEntryService().editServiceEntry(id, serviceEntry);
        return ResponseEntity.ok("Service entry updated successfully!");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> deleteServiceEntry(@PathVariable Long id) {
        serviceFactory.getServiceEntryService().deleteServiceEntry(id);
        return ResponseEntity.ok("Service entry deleted successfully!");
    }

    @PostMapping("/all")
    public ResponseEntity<Page<ServiceEntry>> getAllServiceEntries(
            @RequestBody ServiceEntryFilters filters,
            Pageable pageable
    ) {
        if (!access.isAdmin()) {
            // CLIENT: restrict to entries of its own cars
            List<Long> ownCarIds = access.currentClientCarIds();
            if (filters.getCarId() != null && !ownCarIds.contains(filters.getCarId())) {
                return ResponseEntity.ok(Page.empty(pageable));
            }
            return ResponseEntity.ok(serviceFactory.getServiceEntryService()
                    .getServiceEntriesForCars(ownCarIds, filters.getCarId(), pageable));
        }
        Page<ServiceEntry> result = serviceFactory.getServiceEntryService().getAllServiceEntries(filters, pageable);
        return ResponseEntity.ok(result);
    }

}
