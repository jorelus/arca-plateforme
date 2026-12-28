package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Le dossier du personnel est la porte d'entrée de tout agent (Orelus, 28 déc. 2026) : sans dossier enregistré par
 * la RH, pas de compte, pas de nouveau rôle, pas de responsabilité dans l'organigramme.
 *
 * <p>Les comptes ouverts avant cette règle continuent de fonctionner avec les rôles qu'ils ont ; ils sont listés pour
 * que la RH les relie à un dossier. Deux exceptions : les comptes techniques (premier administrateur et comptes
 * {@code demo.*}), et la mise en service, tant que personne ne peut encore enregistrer de dossier.
 */
@Service
public class PorteEntreeAgents {

    /** Début de l'identifiant des comptes de démonstration, qui n'existent qu'avec le profil demo. */
    static final String PREFIXE_DEMO = "demo.";

    private final List<FicheTenueAilleurs> dossiers;
    private final UtilisateurDepot utilisateurs;
    private final String identifiantAdminInitial;

    public PorteEntreeAgents(List<FicheTenueAilleurs> dossiers, UtilisateurDepot utilisateurs,
                             @Value("${arca.admin-initial.identifiant:admin}") String identifiantAdminInitial) {
        this.dossiers = dossiers;
        this.utilisateurs = utilisateurs;
        this.identifiantAdminInitial = identifiantAdminInitial;
    }

    /**
     * Vrai pendant la mise en service : aucun dossier n'existe et personne ne peut en créer. L'administrateur ouvre
     * alors le compte de la RH sans dossier ; sans cela, le premier dossier ne pourrait jamais être enregistré.
     */
    @Transactional(readOnly = true)
    public boolean miseEnService() {
        return dossiers.stream().noneMatch(FicheTenueAilleurs::enService);
    }

    /** Refuse l'ouverture d'un compte qui ne part pas d'un dossier, sauf pendant la mise en service. */
    @Transactional(readOnly = true)
    public void exigerOuvertureDepuisDossier() {
        if (!miseEnService()) {
            throw new ErreurMetier("DOSSIER_REQUIS", "Un compte s'ouvre à partir du dossier du personnel. "
                    + "Demandez d'abord à la RH d'enregistrer le dossier de cet agent.");
        }
    }

    /** Refuse de confier un rôle ou une entité à un compte qui n'est relié à aucun dossier du personnel. */
    @Transactional(readOnly = true)
    public void exigerDossier(Utilisateur u) {
        if (estTechnique(u) || dossiers.stream().anyMatch(d -> d.referenceDe(u.getId()).isPresent()) || miseEnService()) {
            return;
        }
        throw new ErreurMetier("DOSSIER_REQUIS", "Le compte « " + u.getIdentifiant() + " » n'est relié à aucun dossier "
                + "du personnel. La RH doit d'abord enregistrer le dossier de cet agent et le relier à son compte.");
    }

    /** Comptes actifs du périmètre sans dossier du personnel, à régulariser par la RH (comptes techniques exclus). */
    @Transactional(readOnly = true)
    public List<Utilisateur> comptesSansDossier(Perimetre perimetre) {
        Set<Long> relies = new HashSet<>();
        dossiers.forEach(d -> relies.addAll(d.comptesTenus()));
        return utilisateurs.findAll().stream()
                .filter(u -> u.getStatut() == StatutUtilisateur.ACTIF && !relies.contains(u.getId()) && !estTechnique(u))
                .filter(u -> perimetre.touteLArca()
                        || u.getDirection() != null && perimetre.couvre(u.getDirection().getId()))
                .sorted(java.util.Comparator.comparing(Utilisateur::getNomComplet, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Premier administrateur ou compte de démonstration : ils ne représentent pas un agent. */
    private boolean estTechnique(Utilisateur u) {
        String identifiant = u.getIdentifiant().toLowerCase(Locale.ROOT);
        return identifiant.startsWith(PREFIXE_DEMO) || identifiant.equalsIgnoreCase(identifiantAdminInitial);
    }
}
