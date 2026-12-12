package com.example.Mech_App.bo;

import jakarta.validation.constraints.*;
import com.example.Mech_App.utils.Audit;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
@Entity
public class CarMaintenanceEntry extends Audit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    Long carId;
    @NotNull(message = "Lucrarea este obligatorie.")
    Long serviceEntryId;
    @NotNull(message = "Elementul de mentenanță este obligatoriu.")
    Long defaultMaintenanceItemId;
    @Size(max = 255, message = "Descrierea poate avea maxim 255 de caractere.")
    String descriptions;
    Boolean remainderSent;
}
