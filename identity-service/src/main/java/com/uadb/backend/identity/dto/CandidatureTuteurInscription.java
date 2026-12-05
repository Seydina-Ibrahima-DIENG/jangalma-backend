package com.uadb.backend.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Demande de tuteur déposée avec l'inscription (matières choisies dans la liste déroulante). */
public record CandidatureTuteurInscription(
        @NotBlank @Size(max = 2000) String description,
        @NotBlank @Size(max = 2000) String motivation,
        @NotEmpty @Size(max = 20) List<@NotNull @Positive Long> coursIds
) {}
