package com.example.Mech_App.controllers;


import com.example.Mech_App.models.CountsReport;
import com.example.Mech_App.services.ServiceFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/reports")
@RequiredArgsConstructor
public class ReportsController {

    private final ServiceFactory serviceFactory;

    @GetMapping("/getCounts")
    public ResponseEntity<CountsReport> getCounts() {
        return ResponseEntity.ok(serviceFactory.getReportsService().getCounts());
    }
}
