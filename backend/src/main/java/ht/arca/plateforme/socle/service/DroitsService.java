package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DelegationSignatureDepot;
import ht.arca.plateforme.socle.depot.OrganigrammeRequetes;
import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Permission;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Calcule les droits du jour d'un utilisateur à partir de ses attributions de rôle actives. */
@Service
public class DroitsService {

    private final AttributionRoleDepot attributions;
    private final DelegationSignatureDepot delegations;
    private final OrganigrammeRequetes organigramme;
    private final Clock horloge;
    private final ZoneId fuseau;

    public DroitsService(AttributionRoleDepot attributions, DelegationSignatureDepot delegations,
                         OrganigrammeRequetes organigramme, Clock horloge,
                         @Value("${arca.fuseau-affichage}") String fuseau) {
        this.attributions = attributions;
        this.delegations = delegations;
        this.organigramme = organigramme;
        this.horloge = horloge;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** Date du jour à l'heure d'Haïti : c'est elle qui fait commencer ou finir un intérim. */
    public LocalDate aujourdhui() {
        return LocalDate.now(horloge.withZone(fuseau));
    }

    @Transactional(readOnly = true)
    public List<AttributionRole> attributionsActives(Long utilisateurId) {
        return attributions.trouverActives(utilisateurId, aujourdhui());
    }

    /** Vrai si l'un des rôles actifs de l'utilisateur exige la double authentification (D-18). */
    @Transactional(readOnly = true)
    public boolean exige2fa(Long utilisateurId) {
        return attributionsActives(utilisateurId).stream().anyMatch(a -> a.getRole().isExige2fa());
    }

    /**
     * Rassemble les droits d'un compte au jour courant : rôles en vigueur, portée de chacun et permissions réunies.
     */
    @Transactional(readOnly = true)
    public UtilisateurConnecte charger(Utilisateur u) {
        LocalDate jour = aujourdhui();
        List<AttributionRole> actives = attributions.trouverActives(u.getId(), jour);
        List<UtilisateurConnecte.Portee> portees = actives.stream()
                .map(a -> new UtilisateurConnecte.Portee(a.getRole().getCode(),
                        a.getDirection() == null ? null : a.getDirection().getId(),
                        a.isInclutSousDirections(),
                        permissionsExercees(a.getRole(), u.getId(), jour)))
                .toList();
        Set<String> permissions = new TreeSet<>();
        portees.forEach(p -> permissions.addAll(p.permissions()));
        boolean exige2fa = actives.stream().anyMatch(a -> a.getRole().isExige2fa());
        return new UtilisateurConnecte(u.getId(), u.getIdentifiant(), u.getNomComplet(),
                u.getDirection() == null ? null : u.getDirection().getId(),
                portees, Set.copyOf(permissions), exige2fa, horloge.instant(), jour, null);
    }

    /**
     * Permissions que le rôle exerce ce jour. Le DGA n'a celles que le DG peut lui faire signer que sous une
     * délégation de signature en cours (V1_12) ; tout le reste de SIGA (menus, pages, circuits) suit donc de lui-même.
     */
    private Set<String> permissionsExercees(Role role, Long utilisateurId, LocalDate jour) {
        Set<Long> deleguees = Permissions.ROLE_DGA.equals(role.getCode()) ? delegations.permissionsDeleguees(utilisateurId, jour) : null;
        return role.getPermissions().stream()
                .filter(p -> deleguees == null || p.getSignatureDeleguee() == null || deleguees.contains(p.getId()))
                .map(Permission::getCode).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Agents qui ont aujourd'hui la permission sur cette direction, par un rôle limité à une
     * direction (chef de service, directeur, gestionnaire…). Sert aux circuits de validation et
     * aux alertes des modules.
     */
    @Transactional(readOnly = true)
    public List<Long> titulaires(String permission, Long directionId) {
        return directionId == null ? List.of() : organigramme.titulaires(permission, directionId, aujourdhui());
    }
}
