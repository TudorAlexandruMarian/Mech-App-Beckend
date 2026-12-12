package com.example.Mech_App.bo;

import com.example.Mech_App.enums.FuelType;
import com.example.Mech_App.enums.TransmissionType;
import com.example.Mech_App.utils.Audit;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;


@EqualsAndHashCode(callSuper = true)
@Data
@Entity
public class Car extends Audit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @NotNull(message = "Clientul este obligatoriu.")
    Long clientId;
    String mark;
    String model;
    @Pattern(regexp = "^$|^(19|20)\\d{2}$", message = "Anul trebuie să fie de forma 2015.")
    String year;
    @NotBlank(message = "Numărul de înmatriculare este obligatoriu.")
    @Pattern(regexp = "^[A-Za-z0-9 -]{2,20}$", message = "Numărul de înmatriculare poate conține doar litere, cifre, spații și cratimă (maxim 20).")
    @Column(unique = true)
    String licenseNo;
    @Pattern(regexp = "^\\s*$|^\\s*([A-HJ-NPR-Za-hj-npr-z0-9]\\s*){17}$", message = "VIN-ul trebuie să aibă 17 caractere (litere și cifre, fără I, O, Q).")
    @Column(unique = true)
    String vin;
    @Enumerated(EnumType.STRING)
    FuelType fuel;
    String carossery;
    String engine;
    String color;
    @Enumerated(EnumType.STRING)
    TransmissionType transmission;
    @Enumerated(EnumType.STRING)
    TransmissionType carType;


}
