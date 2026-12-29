package ht.arca.plateforme.rh.domaine;

import java.util.List;

/** Avancement d'une demande de poste : la direction demande, la RH vérifie, le DG ou le DGA décide, la RH pourvoit. */
public enum EtatDemandePoste {
    DEMANDEE, VERIFIEE, ACCORDEE, REFUSEE, POURVUE;

    /** Demandes qui attendent encore quelque chose. */
    public static final List<EtatDemandePoste> OUVERTES = List.of(DEMANDEE, VERIFIEE, ACCORDEE);
}
