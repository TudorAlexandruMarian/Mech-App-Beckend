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
public class DefaultMaintenanceItem extends Audit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @NotBlank(message = "Numele este obligatoriu.")
    @Size(max = 255, message = "Numele poate avea maxim 255 de caractere.")
    String name;
    @Positive(message = "Durata minimă (zile) trebuie să fie pozitivă.")
    Integer minLifeTime;
    @Positive(message = "Durata maximă (zile) trebuie să fie pozitivă.")
    Integer maxLifeTime;
    @Positive(message = "Kilometrajul minim trebuie să fie pozitiv.")
    Long minLifeKm;
    @Positive(message = "Kilometrajul maxim trebuie să fie pozitiv.")
    Long maxLifeKm;
}
