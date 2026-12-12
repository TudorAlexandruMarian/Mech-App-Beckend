package com.example.Mech_App.services.impl;

import com.example.Mech_App.configs.CustomResponseStatusException;
import org.springframework.http.HttpStatus;
import com.example.Mech_App.services.DefaultMaintenanceItemService;

import com.example.Mech_App.bo.DefaultMaintenanceItem;
import com.example.Mech_App.models.DefaultMaintenanceItemFilters;
import com.example.Mech_App.repositories.CarMaintenanceEntryRepository;
import com.example.Mech_App.repositories.DefaultMaintenanceItemRepository;
import com.example.Mech_App.specifications.DefaultMaintenanceItemSpecification;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DefaultMaintenanceItemServiceImpl implements DefaultMaintenanceItemService {


    private final DefaultMaintenanceItemRepository repository;
    private final CarMaintenanceEntryRepository carMaintenanceEntryRepository;
    private final CascadeDeleteService cascadeDeleteService;

    @Override
    public void create(DefaultMaintenanceItem item) {
        item.setId(null);
        validateRanges(item);
        repository.save(item);
    }

    @Override
    public List<DefaultMaintenanceItem> getAll() {
        return repository.findAll();
    }

    @Override
    public DefaultMaintenanceItem get(Long id) {
        return repository.findByIdRequired(id);
    }

    @Override
    @Transactional
    public void edit(Long id, DefaultMaintenanceItem newData) {

        DefaultMaintenanceItem existing = repository.findByIdRequired(id);
        validateRanges(newData);
        existing.setName(newData.getName());
        existing.setMinLifeTime(newData.getMinLifeTime());
        existing.setMaxLifeTime(newData.getMaxLifeTime());
        existing.setMinLifeKm(newData.getMinLifeKm());
        existing.setMaxLifeKm(newData.getMaxLifeKm());
    }

    @Override
    @Transactional
    public void delete(Long id) {
        repository.findByIdRequired(id);
        // maintenance entries using this item + their reminders
        cascadeDeleteService.deleteDefaultMaintenanceItem(id);
        repository.deleteById(id);
    }

    @Override
    public Page<DefaultMaintenanceItem> getAll(
            DefaultMaintenanceItemFilters filters,
            Pageable pageable
    ) {
        return repository.findAll(
                DefaultMaintenanceItemSpecification.withFilters(
                        null,
                        null,
                        null
                ),
                pageable
        );
    }


    @Override
    public List<DefaultMaintenanceItem> findByIdIn(List<Long> ids) {
        return repository.findByIdIn(ids);
    }



    /** min must not exceed max, and at least one limit (days or km) must exist, otherwise no reminder can ever fire. */
    private static void validateRanges(DefaultMaintenanceItem item) {
        if (item.getMinLifeTime() != null && item.getMaxLifeTime() != null && item.getMinLifeTime() > item.getMaxLifeTime()) {
            throw new CustomResponseStatusException(HttpStatus.BAD_REQUEST, "Durata minimă (zile) nu poate fi mai mare decât durata maximă.");
        }
        if (item.getMinLifeKm() != null && item.getMaxLifeKm() != null && item.getMinLifeKm() > item.getMaxLifeKm()) {
            throw new CustomResponseStatusException(HttpStatus.BAD_REQUEST, "Kilometrajul minim nu poate fi mai mare decât cel maxim.");
        }
        if (item.getMaxLifeTime() == null && item.getMaxLifeKm() == null) {
            throw new CustomResponseStatusException(HttpStatus.BAD_REQUEST, "Completează cel puțin durata maximă în zile sau în kilometri.");
        }
    }
}
