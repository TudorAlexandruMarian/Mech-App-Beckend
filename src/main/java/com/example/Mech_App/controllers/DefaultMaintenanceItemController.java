package com.example.Mech_App.controllers;
import com.example.Mech_App.bo.DefaultMaintenanceItem;
import com.example.Mech_App.models.DefaultMaintenanceItemFilters;
import com.example.Mech_App.services.DefaultMaintenanceItemService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/default-maintenance-items")
@RequiredArgsConstructor
public class DefaultMaintenanceItemController {

    private final DefaultMaintenanceItemService service;

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/create")
    public ResponseEntity<DefaultMaintenanceItem> create(@Valid @RequestBody DefaultMaintenanceItem item) {
        service.create(item);
        return ResponseEntity.ok(item);
    }

    @GetMapping("/get/{id}")
    public ResponseEntity<DefaultMaintenanceItem> get(@PathVariable Long id) {
        DefaultMaintenanceItem item = service.get(id);
        return ResponseEntity.ok(item);
    }

    @GetMapping("all")
    public ResponseEntity<Page<DefaultMaintenanceItem>> getAll(
            DefaultMaintenanceItemFilters filters,
            Pageable pageable
    ) {
        Page<DefaultMaintenanceItem> items = service.getAll(filters, pageable);
        return ResponseEntity.ok(items);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/edit/{id}")
    public ResponseEntity<Void> edit(@PathVariable Long id, @Valid @RequestBody DefaultMaintenanceItem newData) {
        service.edit(id, newData);
        return ResponseEntity.ok().build();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.ok().build();
    }

}
