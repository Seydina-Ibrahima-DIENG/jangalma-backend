package com.uadb.backend.identity.dto;

import com.uadb.backend.identity.enums.StatutUtilisateur;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Modification d'un compte par l'administration (y compris suspension). */
public record ModifierUtilisateurRequest(
        @NotBlank @Size(max = 100) String nom,
        @NotBlank @Size(max = 100) String prenom,
        @NotBlank @Email @Size(max = 150) String email,
        @Size(max = 20) String telephone,
        @NotNull StatutUtilisateur statut
) {}
