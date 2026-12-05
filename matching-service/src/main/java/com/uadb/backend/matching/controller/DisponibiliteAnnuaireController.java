package com.uadb.backend.matching.controller;

import com.uadb.backend.matching.dto.DisponibiliteResponse;
import com.uadb.backend.matching.service.DisponibiliteService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Disponibilités publiques d'un tuteur (lecture seule), pour que l'étudiant choisisse un créneau. */
@RestController
@RequestMapping("/api/v1/matching/tuteurs/{id}/disponibilites")
public class DisponibiliteAnnuaireController {

    private final DisponibiliteService service;

    public DisponibiliteAnnuaireController(DisponibiliteService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ETUDIANT','ENSEIGNANT','TUTEUR','ADMINISTRATEUR')")
    public List<DisponibiliteResponse> consulter(@PathVariable Long id) {
        return service.listerOuvertesDuTuteur(id);
    }
}
