package com.example.Mech_App.bo;

import com.example.Mech_App.utils.Audit;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
@Entity
public class Client extends Audit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @NotBlank(message = "Numele este obligatoriu.")
    @Size(max = 100, message = "Numele poate avea maxim 100 de caractere.")
    String name;
    @NotBlank(message = "Numărul de telefon este obligatoriu.")
    @Pattern(regexp = "^\\+?[0-9 ]{6,20}$", message = "Telefonul poate conține doar cifre, spații și + la început.")
    @Column(unique = true)
    String phoneNumber;
    /** Auto-generated in AAAA1111 format (4 letters A–Z, 4 digits 0–9). */
    @Column(unique = true)
    String identifier;
    @Email(message = "Adresa de email nu este validă.")
    String email;
    /** Never serialized to/from JSON: generated server-side, returned only by /client/reset-password. */
    @JsonIgnore
    String password;

}
