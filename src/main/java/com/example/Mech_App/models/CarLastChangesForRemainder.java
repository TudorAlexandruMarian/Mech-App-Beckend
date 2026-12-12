package com.example.Mech_App.models;


import com.example.Mech_App.bo.CarMaintenanceEntry;
import com.example.Mech_App.bo.DefaultMaintenanceItem;
import com.example.Mech_App.bo.ServiceEntry;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CarLastChangesForRemainder {

    List<ItemToCheck> itemsToCheck;

    /** Service entry with the highest odometer (non-cancelled), may be null. */
    ServiceEntry lastServiceEntry;
    /** Current mileage of the car, null when no service entry has an odometer. */
    Long currentOdometer;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class ItemToCheck{
        CarMaintenanceEntry carMaintenanceEntry;
        DefaultMaintenanceItem defaultMaintenanceItem;
        /** Service entry in which this item was last changed. */
        ServiceEntry serviceEntry;
    }
}
