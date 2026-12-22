package ht.arca.plateforme.evaluation.service;

import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import org.springframework.stereotype.Component;

/**
 * Supérieur hiérarchique immédiat d'un agent (décret, art. 73), lu dans l'organigramme : le responsable
 * de son entité ; pour ce responsable lui-même, celui de l'entité au-dessus. Un poste vacant fait
 * remonter d'un niveau. Le Conseil d'administration n'évalue pas : ses membres n'ont pas de compte (D-55).
 */
@Component
public class SuperieurHierarchique {

    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;

    public SuperieurHierarchique(DirectionDepot directions, UtilisateurDepot utilisateurs) {
        this.directions = directions;
        this.utilisateurs = utilisateurs;
    }

    /** Compte du supérieur immédiat, ou {@code null} si personne n'est désigné dans l'organigramme. */
    public Long de(Agent a) {
        for (Direction d = directions.findById(a.getDirectionId()).orElse(null); compte(d); d = d.getParent()) {
            Long r = d.getResponsableId();
            if (r != null && !r.equals(a.getUtilisateurId()) && actif(r)) {
                return r;
            }
        }
        return null;
    }

    /** Le Directeur général : personne ne l'évalue dans SIGA. */
    public boolean estDirecteurGeneral(Agent a) {
        return a.getUtilisateurId() != null && directions.findById(a.getDirectionId())
                .filter(d -> d.getType() == TypeDirection.DIRECTION_GENERALE)
                .filter(d -> a.getUtilisateurId().equals(d.getResponsableId())).isPresent();
    }

    /** Vrai si {@code superieurId} dirige l'entité {@code directionId} ou l'une de celles au-dessus. */
    public boolean dirige(Long superieurId, Long directionId) {
        if (superieurId == null || directionId == null) {
            return false;
        }
        for (Direction d = directions.findById(directionId).orElse(null); compte(d); d = d.getParent()) {
            if (superieurId.equals(d.getResponsableId())) {
                return true;
            }
        }
        return false;
    }

    private static boolean compte(Direction d) {
        return d != null && d.getType() != TypeDirection.CONSEIL_ADMINISTRATION;
    }

    private boolean actif(Long utilisateurId) {
        return utilisateurs.findById(utilisateurId).filter(u -> u.getStatut() == StatutUtilisateur.ACTIF).isPresent();
    }
}
