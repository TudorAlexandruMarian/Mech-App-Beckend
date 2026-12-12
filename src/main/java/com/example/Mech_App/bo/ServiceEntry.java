package com.example.Mech_App.bo;

import com.example.Mech_App.enums.ServiceStatus;
import com.example.Mech_App.utils.Audit;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@EqualsAndHashCode(callSuper = true)
@Data
@Entity
public class ServiceEntry extends Audit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @NotNull(message = "Mașina este obligatorie.")
    Long carId;
    Long customerId;
    LocalDateTime entryDate;
    LocalDateTime finishDate;
    @Column(columnDefinition = "TEXT")
    String initialDescription;
    @Column(columnDefinition = "TEXT")
    String finalDescription;
    @Enumerated(EnumType.STRING)
    ServiceStatus status;
    @PositiveOrZero(message = "Costul pieselor nu poate fi negativ.")
    Long partsTotalPrice;
    @PositiveOrZero(message = "Costul manoperei nu poate fi negativ.")
    Long laborTotalCost;
    @PositiveOrZero(message = "Kilometrajul nu poate fi negativ.")
    Long odometer;

}
