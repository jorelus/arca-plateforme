package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.PermissionDepot;
import ht.arca.plateforme.socle.depot.RoleDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Permission;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rôles : regroupements de permissions modifiables par l'administrateur (A.4, SOC-07).
 * Les permissions elles-mêmes sont fixées par le code. Un rôle se désactive, il ne se supprime pas.
 */
@Service
public class RoleService {

    private final RoleDepot roles;
    private final PermissionDepot permissions;
    private final JournalAudit audit;

    public RoleService(RoleDepot roles, PermissionDepot permissions, JournalAudit audit) {
        this.roles = roles;
        this.permissions = permissions;
        this.audit = audit;
    }

    public record Saisie(String code, String libelle, String description, Module module,
                         Set<Long> permissionIds, Boolean exige2fa, Boolean actif) {
    }

    @Transactional(readOnly = true)
    public List<Role> lister() {
        return roles.tousAvecPermissions();
    }

    @Transactional(readOnly = true)
    public List<Permission> permissions() {
        return permissions.findAll().stream()
                .sorted((a, b) -> a.getCode().compareTo(b.getCode()))
                .toList();
    }

    /** Crée un rôle ; son code en majuscules est unique. */
    @Transactional
    public Role creer(Saisie s) {
        String code = s.code() == null ? "" : s.code().trim().toUpperCase();
        if (!code.matches("[A-Z][A-Z0-9_]{1,49}")) {
            throw new ErreurMetier("CODE_INVALIDE", "Le code s'écrit en majuscules, chiffres et _ (ex. GESTIONNAIRE_STOCK).");
        }
        if (roles.findByCode(code).isPresent()) {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        }
        Role r = new Role(code, s.libelle().trim(), s.module() == null ? Module.SOCLE : s.module());
        r.setDescription(s.description());
        r.setExige2fa(Boolean.TRUE.equals(s.exige2fa()));
        r.getPermissions().addAll(chargerPermissions(s.permissionIds()));
        roles.save(r);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.CREATION, "Création du rôle « " + r.getLibelle() + " »")
                .entite("role", r.getId())
                .apres(instantane(r))
                .construire());
        return r;
    }

    /** Modifie un rôle. Pour le rôle administrateur, seuls le libellé et la description changent. */
    @Transactional
    public Role modifier(Long id, Saisie s, Integer version) {
        Role r = roles.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Rôle introuvable."));
        OrganigrammeService.verifierVersion(r.getVersion(), version);
        Map<String, Object> avant = instantane(r);
        if (Permissions.ROLE_ADMIN.equals(r.getCode())) {
            // L'administrateur doit toujours pouvoir tout gérer : seul son libellé change.
            r.setLibelle(s.libelle().trim());
            r.setDescription(s.description());
        } else {
            r.setLibelle(s.libelle().trim());
            r.setDescription(s.description());
            if (s.exige2fa() != null) {
                r.setExige2fa(s.exige2fa());
            }
            if (s.actif() != null) {
                if (!s.actif() && r.isSysteme()) {
                    throw new ErreurMetier("ROLE_SYSTEME", "Un rôle livré avec la plateforme ne se désactive pas.");
                }
                r.setActif(s.actif());
            }
            if (s.permissionIds() != null) {
                exigerRoleNonDetenu(r, s.permissionIds());
                r.getPermissions().clear();
                r.getPermissions().addAll(chargerPermissions(s.permissionIds()));
            }
        }
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION, "Modification du rôle « " + r.getLibelle() + " »")
                .entite("role", r.getId())
                .avant(avant)
                .apres(instantane(r))
                .construire());
        return r;
    }

    /**
     * Séparation des tâches : on ne change pas les permissions d'un rôle qu'on détient soi-même,
     * sinon on s'attribuerait des droits sans passer par un autre administrateur.
     */
    private static void exigerRoleNonDetenu(Role r, Set<Long> nouvellesPermissions) {
        Set<Long> actuelles = r.getPermissions().stream().map(Permission::getId).collect(Collectors.toSet());
        if (actuelles.equals(new HashSet<>(nouvellesPermissions))) {
            return;
        }
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (moi != null && moi.attributions().stream().anyMatch(p -> r.getCode().equals(p.roleCode()))) {
            throw new ErreurMetier("SOI_MEME", "Vous détenez le rôle « " + r.getLibelle()
                    + " » : ses permissions doivent être modifiées par un autre administrateur.", HttpStatus.FORBIDDEN);
        }
    }

    /** Charge les permissions choisies ; une seule inconnue fait échouer l'enregistrement. */
    private Set<Permission> chargerPermissions(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        List<Permission> trouvees = permissions.findAllById(ids);
        if (trouvees.size() != new HashSet<>(ids).size()) {
            throw new ErreurMetier("PERMISSION_INCONNUE", "Une des permissions demandées n'existe pas.");
        }
        return new HashSet<>(trouvees);
    }

    /** État du rôle et de ses permissions gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Role r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", r.getCode());
        m.put("libelle", r.getLibelle());
        m.put("module", r.getModule().name());
        m.put("exige_2fa", r.isExige2fa());
        m.put("actif", r.isActif());
        m.put("permissions", r.getPermissions().stream().map(Permission::getCode)
                .collect(Collectors.toCollection(TreeSet::new)));
        return m;
    }
}
