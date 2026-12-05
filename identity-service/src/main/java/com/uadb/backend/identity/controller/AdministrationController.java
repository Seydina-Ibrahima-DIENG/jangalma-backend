package com.uadb.backend.identity.controller;

import com.uadb.backend.identity.dto.UtilisateurAdminResponse;
import com.uadb.backend.identity.dto.CreerAdministrateurRequest;
import com.uadb.backend.identity.service.AdministrationService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import com.uadb.backend.identity.dto.ModifierRolesRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;


@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMINISTRATEUR')")
public class AdministrationController {

    private final AdministrationService administrationService;

    public AdministrationController(
            AdministrationService administrationService) {
        this.administrationService = administrationService;
    }

    @PostMapping("/utilisateurs")
    @ResponseStatus(HttpStatus.CREATED)
    public UtilisateurAdminResponse creerUtilisateur(
            @Valid @RequestBody com.uadb.backend.identity.dto.CreerUtilisateurRequest request) {
        return administrationService.creerUtilisateur(request);
    }

    @GetMapping("/utilisateurs/{id}")
    public UtilisateurAdminResponse consulterUtilisateur(@PathVariable Long id) {
        return administrationService.consulterUtilisateur(id);
    }

    @PutMapping("/utilisateurs/{id}")
    public UtilisateurAdminResponse modifierUtilisateur(
            @PathVariable Long id,
            @Valid @RequestBody com.uadb.backend.identity.dto.ModifierUtilisateurRequest request) {
        return administrationService.modifierUtilisateur(id, request);
    }

    @DeleteMapping("/utilisateurs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerUtilisateur(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        Object adminId = jwt.getClaim("userId");
        Long adminConnecteId = adminId instanceof Number n ? n.longValue() : null;
        administrationService.supprimerUtilisateur(id, adminConnecteId);
    }

    @PostMapping("/administrateurs")
    public UtilisateurAdminResponse creerAdministrateur(
            @Valid @RequestBody CreerAdministrateurRequest request) {
        return administrationService.creerAdministrateur(request);
    }

    @PutMapping("/utilisateurs/{id}/roles")
public UtilisateurAdminResponse modifierRoles(
        @PathVariable Long id,
        @Valid @RequestBody ModifierRolesRequest request) {

    return administrationService.modifierRoles(id, request);
}
@GetMapping("/utilisateurs")
public Page<UtilisateurAdminResponse> listerUtilisateurs(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int taille) {

    Pageable pageable = PageRequest.of(page, taille);

    return administrationService.listerUtilisateurs(pageable);
}
@GetMapping("/utilisateurs/recherche")
public Page<UtilisateurAdminResponse> rechercherUtilisateurs(
        @RequestParam String recherche,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int taille) {

    Pageable pageable = PageRequest.of(page, taille);

    return administrationService.rechercherUtilisateurs(
            recherche,
            pageable
    );
}
}
