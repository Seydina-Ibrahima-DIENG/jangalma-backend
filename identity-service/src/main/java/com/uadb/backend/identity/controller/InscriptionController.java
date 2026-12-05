package com.uadb.backend.identity.controller;

import com.uadb.backend.identity.dto.InscriptionRequest;
import com.uadb.backend.identity.dto.LoginRequest;
import com.uadb.backend.identity.dto.LoginResponse;
import com.uadb.backend.identity.service.AuthentificationService;
import com.uadb.backend.identity.service.UtilisateurService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class InscriptionController {

    private final UtilisateurService utilisateurService;
    private final AuthentificationService authentificationService;

    public InscriptionController(
            UtilisateurService utilisateurService,
            AuthentificationService authentificationService) {
        this.utilisateurService = utilisateurService;
        this.authentificationService = authentificationService;
    }

    @PostMapping("/inscription")
    public ResponseEntity<?> inscrire(
            @Valid @RequestBody InscriptionRequest request) {

        var utilisateur = utilisateurService.inscrire(request);

        // Compte tuteur en attente : pas de session tant que l'administration n'a pas validé.
        if (utilisateur.statut() == com.uadb.backend.identity.enums.StatutUtilisateur.EN_ATTENTE_VALIDATION) {
            return ResponseEntity
                    .status(HttpStatus.ACCEPTED)
                    .body(java.util.Map.of(
                            "message", "Ta demande de tuteur est enregistrée. Ton compte sera activé après validation par l'administration.",
                            "statut", utilisateur.statut().name()));
        }

        LoginResponse response = authentificationService.connecter(
                new LoginRequest(request.email(), request.motDePasse())
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}