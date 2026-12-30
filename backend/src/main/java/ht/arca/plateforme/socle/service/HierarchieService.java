package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Qui est au-dessus de qui : « un subalterne ne peut pas autoriser un supérieur » (Orelus, 29 déc. 2026). Les circuits de
 * validation l'appliquent à toute demande personnelle.
 */
@Service
@Transactional(readOnly = true)
public class HierarchieService {

    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;
    private final AttributionRoleDepot attributions;
    private final DroitsService droits;

    public HierarchieService(DirectionDepot directions, UtilisateurDepot utilisateurs, AttributionRoleDepot attributions,
                             DroitsService droits) {
        this.directions = directions;
        this.utilisateurs = utilisateurs;
        this.attributions = attributions;
        this.droits = droits;
    }

    /**
     * Le Directeur général en titre : à la tête de la Direction générale dans l'organigramme, ou titulaire de son rôle sans
     * date de fin. Qui a ce rôle pour une période assure un intérim : il n'est pas le DG.
     */
    public boolean estLeDg(Long utilisateurId) {
        return utilisateurId != null && (directions.findByResponsableIdAndActifTrue(utilisateurId).stream()
                .anyMatch(d -> d.getType() == TypeDirection.DIRECTION_GENERALE)
                || aLeRoleSansFin(utilisateurId, Permissions.ROLE_DIRECTION_GENERALE));
    }

    /** Le DG en titre ou son adjoint. */
    public boolean estDgOuDga(Long utilisateurId) {
        return utilisateurId != null && (estLeDg(utilisateurId) || aLeRoleSansFin(utilisateurId, Permissions.ROLE_DGA)
                || directions.findByCode("DG").filter(d -> utilisateurId.equals(d.getAdjointId())).isPresent());
    }

    /**
     * Vrai si {@code personneId} est au-dessus de {@code autreId} : le DG en titre est au-dessus de tous, et chaque responsable
     * au-dessus de ceux de son entité et des entités placées dessous.
     */
    public boolean estSuperieurDe(Long personneId, Long autreId) {
        if (personneId == null || autreId == null || personneId.equals(autreId)) {
            return false;
        }
        if (estLeDg(personneId) || estLeDg(autreId)) {
            return estLeDg(personneId);
        }
        for (Direction d = utilisateurs.findById(autreId).map(Utilisateur::getDirection).orElse(null); d != null; d = d.getParent()) {
            if (personneId.equals(d.getResponsableId())) {
                return true;
            }
        }
        return false;
    }

    private boolean aLeRoleSansFin(Long utilisateurId, String role) {
        return attributions.trouverActives(utilisateurId, droits.aujourdhui()).stream()
                .anyMatch(a -> role.equals(a.getRole().getCode()) && a.getDateFin() == null);
    }
}
