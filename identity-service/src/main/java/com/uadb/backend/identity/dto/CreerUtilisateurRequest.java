package com.uadb.backend.identity.dto;

import com.uadb.backend.identity.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** Création d'un compte par l'administration. */
public record CreerUtilisateurRequest(
        @NotBlank @Size(max = 100) String nom,
        @NotBlank @Size(max = 100) String prenom,
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(min = 8) String motDePasse,
        @Size(max = 20) String telephone,
        @NotEmpty Set<Role> roles,
        @Size(max = 50) String codePermanent,
        Long filiereId,
        Long niveauId,
        @Size(max = 50) String matriculeProfessionnel
) {}
