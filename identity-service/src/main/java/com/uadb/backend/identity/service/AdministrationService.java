package com.uadb.backend.identity.service;

import com.uadb.backend.identity.dto.CreerAdministrateurRequest;
import com.uadb.backend.identity.dto.CreerUtilisateurRequest;
import com.uadb.backend.identity.dto.ModifierRolesRequest;
import com.uadb.backend.identity.dto.ModifierUtilisateurRequest;
import com.uadb.backend.identity.dto.UtilisateurAdminResponse;
import com.uadb.backend.identity.entity.AdministrateurEntity;
import com.uadb.backend.identity.entity.EnseignantEntity;
import com.uadb.backend.identity.entity.EtudiantEntity;
import com.uadb.backend.identity.entity.UtilisateurEntity;
import com.uadb.backend.identity.enums.Role;
import com.uadb.backend.identity.enums.StatutUtilisateur;
import com.uadb.backend.identity.repository.AdministrateurRepository;
import com.uadb.backend.identity.repository.CandidatureTuteurRepository;
import com.uadb.backend.identity.repository.EnseignantRepository;
import com.uadb.backend.identity.repository.EtudiantRepository;
import com.uadb.backend.identity.repository.UtilisateurRepository;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdministrationService {

    private final UtilisateurRepository utilisateurRepository;
    private final AdministrateurRepository administrateurRepository;
    private final EtudiantRepository etudiantRepository;
    private final EnseignantRepository enseignantRepository;
    private final CandidatureTuteurRepository candidatureRepository;
    private final PasswordEncoder passwordEncoder;

    public AdministrationService(
            UtilisateurRepository utilisateurRepository,
            AdministrateurRepository administrateurRepository,
            EtudiantRepository etudiantRepository,
            EnseignantRepository enseignantRepository,
            CandidatureTuteurRepository candidatureRepository,
            PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.administrateurRepository = administrateurRepository;
        this.etudiantRepository = etudiantRepository;
        this.enseignantRepository = enseignantRepository;
        this.candidatureRepository = candidatureRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UtilisateurAdminResponse creerAdministrateur(
            CreerAdministrateurRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (utilisateurRepository.existsByEmail(email)) {
            throw new IllegalArgumentException(
                    "Cette adresse email est déjà utilisée."
            );
        }

        UtilisateurEntity utilisateur = new UtilisateurEntity();
        utilisateur.setNom(request.nom().trim());
        utilisateur.setPrenom(request.prenom().trim());
        utilisateur.setEmail(email);
        utilisateur.setTelephone(request.telephone());
        utilisateur.setMotDePasse(passwordEncoder.encode(request.motDePasse()));
        utilisateur.setRoles(Set.of(Role.ADMINISTRATEUR));
        utilisateur.setStatut(StatutUtilisateur.ACTIF);
        UtilisateurEntity saved = utilisateurRepository.save(utilisateur);
        creerProfilAdministrateur(saved);
        return versUtilisateurAdmin(saved);
    }

    /**
     * Création d'un compte par l'administration (tout type de compte sauf tuteur :
     * le rôle tuteur s'obtient uniquement par la validation d'une candidature).
     */
    @Transactional
    public UtilisateurAdminResponse creerUtilisateur(CreerUtilisateurRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (utilisateurRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Cette adresse email est déjà utilisée.");
        }
        Set<Role> roles = request.roles();
        if (roles.contains(Role.TUTEUR)) {
            throw new IllegalArgumentException(
                    "Le rôle tuteur s'obtient par la validation d'une candidature.");
        }
        if (roles.contains(Role.ETUDIANT) && roles.contains(Role.ENSEIGNANT)) {
            throw new IllegalArgumentException(
                    "Un compte ne peut pas être à la fois étudiant et enseignant.");
        }

        UtilisateurEntity utilisateur = new UtilisateurEntity();
        utilisateur.setNom(request.nom().trim());
        utilisateur.setPrenom(request.prenom().trim());
        utilisateur.setEmail(email);
        utilisateur.setTelephone(request.telephone());
        utilisateur.setMotDePasse(passwordEncoder.encode(request.motDePasse()));
        utilisateur.setRoles(new java.util.HashSet<>(roles));
        utilisateur.setStatut(StatutUtilisateur.ACTIF);
        UtilisateurEntity saved = utilisateurRepository.save(utilisateur);

        if (roles.contains(Role.ETUDIANT)) {
            if (request.codePermanent() == null || request.codePermanent().isBlank()) {
                throw new IllegalArgumentException("Le code permanent est obligatoire pour un étudiant.");
            }
            String code = request.codePermanent().trim();
            if (etudiantRepository.existsByCodePermanent(code)) {
                throw new IllegalArgumentException("Ce code permanent est déjà utilisé.");
            }
            EtudiantEntity etudiant = new EtudiantEntity();
            etudiant.setUtilisateur(saved);
            etudiant.setCodePermanent(code);
            etudiant.setFiliereId(request.filiereId());
            etudiant.setNiveauId(request.niveauId());
            etudiantRepository.save(etudiant);
        }
        if (roles.contains(Role.ENSEIGNANT)) {
            EnseignantEntity enseignant = new EnseignantEntity();
            enseignant.setUtilisateur(saved);
            String matricule = request.matriculeProfessionnel() == null || request.matriculeProfessionnel().isBlank()
                    ? null : request.matriculeProfessionnel().trim();
            if (matricule != null && enseignantRepository.findByMatriculeProfessionnel(matricule).isPresent()) {
                throw new IllegalArgumentException("Ce matricule professionnel est déjà utilisé.");
            }
            enseignant.setMatriculeProfessionnel(matricule);
            enseignantRepository.save(enseignant);
        }
        if (roles.contains(Role.ADMINISTRATEUR)) {
            creerProfilAdministrateur(saved);
        }
        return versUtilisateurAdmin(saved);
    }

    /** Modification des informations et du statut (actif, suspendu, inactif). */
    @Transactional
    public UtilisateurAdminResponse modifierUtilisateur(Long id, ModifierUtilisateurRequest request) {
        UtilisateurEntity utilisateur = trouver(id);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (!email.equals(utilisateur.getEmail()) && utilisateurRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Cette adresse email est déjà utilisée.");
        }
        if (request.statut() == StatutUtilisateur.EN_ATTENTE_VALIDATION) {
            throw new IllegalArgumentException("Le statut « en attente de validation » n'est pas modifiable.");
        }
        if (request.statut() != StatutUtilisateur.ACTIF && estDernierAdminActif(utilisateur)) {
            throw new IllegalArgumentException("Impossible de désactiver le dernier administrateur actif.");
        }

        utilisateur.setNom(request.nom().trim());
        utilisateur.setPrenom(request.prenom().trim());
        utilisateur.setEmail(email);
        utilisateur.setTelephone(request.telephone());
        utilisateur.setStatut(request.statut());
        return versUtilisateurAdmin(utilisateurRepository.save(utilisateur));
    }

    /** Suppression du compte et de ses profils locaux (identity-service). */
    @Transactional
    public void supprimerUtilisateur(Long id, Long adminConnecteId) {
        if (id.equals(adminConnecteId)) {
            throw new IllegalArgumentException("Tu ne peux pas supprimer ton propre compte.");
        }
        UtilisateurEntity utilisateur = trouver(id);
        if (estDernierAdminActif(utilisateur)) {
            throw new IllegalArgumentException("Impossible de supprimer le dernier administrateur actif.");
        }
        etudiantRepository.findById(id).ifPresent(etudiantRepository::delete);
        enseignantRepository.findById(id).ifPresent(enseignantRepository::delete);
        administrateurRepository.findById(id).ifPresent(administrateurRepository::delete);
        candidatureRepository.deleteAll(candidatureRepository.findAllByUtilisateurIdOrderByDateCreationDesc(id));
        utilisateurRepository.delete(utilisateur);
    }

    @Transactional(readOnly = true)
    public UtilisateurAdminResponse consulterUtilisateur(Long id) {
        return versUtilisateurAdmin(trouver(id));
    }

    @Transactional
    public UtilisateurAdminResponse modifierRoles(
            Long utilisateurId,
            ModifierRolesRequest request) {
        UtilisateurEntity utilisateur = trouver(utilisateurId);

        utilisateur.setRoles(request.roles());
        UtilisateurEntity updated = utilisateurRepository.save(utilisateur);
        if (request.roles().contains(Role.ADMINISTRATEUR)
                && !administrateurRepository.existsById(updated.getId())) {
            creerProfilAdministrateur(updated);
        }
        return versUtilisateurAdmin(updated);
    }

    @Transactional(readOnly = true)
    public Page<UtilisateurAdminResponse> listerUtilisateurs(Pageable pageable) {
        return utilisateurRepository.findAll(pageable).map(this::versUtilisateurAdmin);
    }

    @Transactional(readOnly = true)
    public Page<UtilisateurAdminResponse> rechercherUtilisateurs(
            String recherche,
            Pageable pageable) {
        return utilisateurRepository.rechercher(recherche, pageable)
                .map(this::versUtilisateurAdmin);
    }

    private UtilisateurEntity trouver(Long id) {
        return utilisateurRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable."));
    }

    /** Vrai si l'utilisateur est le seul administrateur actif. */
    private boolean estDernierAdminActif(UtilisateurEntity utilisateur) {
        if (!utilisateur.getRoles().contains(Role.ADMINISTRATEUR)
                || utilisateur.getStatut() != StatutUtilisateur.ACTIF) {
            return false;
        }
        long admins = utilisateurRepository.findAllByStatut(StatutUtilisateur.ACTIF).stream()
                .filter(u -> u.getRoles().contains(Role.ADMINISTRATEUR))
                .count();
        return admins <= 1;
    }

    private void creerProfilAdministrateur(UtilisateurEntity utilisateur) {
        AdministrateurEntity profil = new AdministrateurEntity();
        profil.setUtilisateur(utilisateur);
        administrateurRepository.save(profil);
    }

    private UtilisateurAdminResponse versUtilisateurAdmin(
            UtilisateurEntity utilisateur) {
        return new UtilisateurAdminResponse(
                utilisateur.getId(),
                utilisateur.getNom(),
                utilisateur.getPrenom(),
                utilisateur.getEmail(),
                utilisateur.getTelephone(),
                utilisateur.getStatut().name(),
                utilisateur.getRoles().stream()
                        .map(Enum::name)
                        .collect(Collectors.toSet())
        );
    }
}
