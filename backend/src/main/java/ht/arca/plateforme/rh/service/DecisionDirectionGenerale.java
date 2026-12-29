package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DelegationSignatureDepot;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.HierarchieService;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Permissions;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Décision du DG, la même règle pour toute demande qui finit chez lui (congés, prêts internes, postes, réparations…). Texte
 * suivi : décret du 17 mai 2005 portant organisation de l'administration centrale de l'État (Orelus, 29 déc. 2026).
 * <ol>
 *   <li>le DG décide ; le DGA ne décide rien en son nom ;</li>
 *   <li>pendant une absence, le DGA signe à sa place les affaires courantes que le DG lui a déléguées
 *       ({@link ht.arca.plateforme.socle.service.DelegationSignatureService}) ; le DG peut toujours signer lui-même
 *       (art. 168), se réserver une demande, ou revenir avec un motif sur ce que le DGA a signé ;</li>
 *   <li>personne ne décide de sa propre demande, sauf le DG pour une affaire de service, puisqu'il n'a personne au-dessus de
 *       lui dans SIGA ;</li>
 *   <li>un subalterne n'autorise pas un supérieur : aucune demande personnelle du DG (congé, prêt) n'est décidée ici, ni
 *       par le DGA, ni par un DG par intérim ;</li>
 *   <li>l'intérimaire venu d'une autre institution n'a pas de compte : il signe sur papier et le service concerné enregistre
 *       sa décision ({@link DecisionPapierService}).</li>
 * </ol>
 * Qui reçoit le rôle Direction générale pour une période (intérim, art. 172) agit comme DG pour tout le reste.
 *
 * <p>La classe ne connaît aucune demande : elle reçoit des valeurs simples (permission de décider, compte du demandeur,
 * compte qui a réservé, titre de la décision) ; le module garde ses propres contrôles (périmètre, dates…).
 */
@Component
public class DecisionDirectionGenerale {

    /**
     * À quel titre une décision est prise : DGA veut dire « par délégation de signature du DG », INTERIM « sur papier, par
     * l'intérimaire extérieur du DG ».
     */
    public enum Titre {
        DG("le DG"), DGA("le DGA"), INTERIM("l'intérimaire du DG");

        private final String libelle;

        Titre(String libelle) {
            this.libelle = libelle;
        }

        /** « Décision prise par le DG », pour les notifications ; {@code titre} : le nom gardé en base. */
        public static String decisionPrise(String titre) {
            return "Décision prise par " + valueOf(titre).libelle;
        }
    }

    /** Décisions qui portent sur la personne du demandeur, et non sur le service. */
    private static final Set<String> PERSONNELLES = Set.of(PermissionsRh.CONGE_DECIDER, PermissionsRh.PRET_DECIDER);

    private final AttributionRoleDepot attributions;
    private final DelegationSignatureDepot delegations;
    private final DroitsService droits;
    private final HierarchieService hierarchie;
    private final NotificationService notifications;

    public DecisionDirectionGenerale(AttributionRoleDepot attributions, DelegationSignatureDepot delegations, DroitsService droits,
                                     HierarchieService hierarchie, NotificationService notifications) {
        this.attributions = attributions;
        this.delegations = delegations;
        this.hierarchie = hierarchie;
        this.droits = droits;
        this.notifications = notifications;
    }

    /**
     * À quel titre l'utilisateur décide : DG s'il a aujourd'hui le rôle Direction générale (intérim compris), DGA si le DG
     * lui a délégué sa signature pour cette affaire ; vide sinon.
     *
     * @param pouvoir permission de décider, par exemple {@code RH_CONGE_DECIDER} ; les droits du DGA ne la contiennent que
     *                sous une délégation en cours (DroitsService)
     */
    public Optional<Titre> titre(UtilisateurConnecte moi, String pouvoir) {
        if (estDg(moi)) {
            return Optional.of(Titre.DG);
        }
        return moi.attributions().stream()
                .anyMatch(p -> Permissions.ROLE_DGA.equals(p.roleCode()) && p.permissions().contains(pouvoir))
                ? Optional.of(Titre.DGA) : Optional.empty();
    }

    /**
     * Peut décider : le DG, ou le DGA qui a sa signature et tant que le DG ne s'est pas réservé la demande.
     *
     * @param pouvoir permission de décider
     * @param demandeurId compte de l'agent concerné (vide pour un agent sans compte)
     * @param reserveePar compte du DG qui s'est réservé la demande, vide sinon
     */
    public boolean peutDecider(UtilisateurConnecte moi, String pouvoir, Long demandeurId, Long reserveePar) {
        Titre t = titre(moi, pouvoir).orElse(null);
        if (t == null || sansDecideur(pouvoir, demandeurId)) {
            return false;
        }
        if (hierarchie.estLeDg(demandeurId)) {
            return t == Titre.DG;
        }
        return !moi.id().equals(demandeurId) && (t == Titre.DG || reserveePar == null);
    }

    /** Vrai pour une décision qui porte sur la personne du demandeur (congé, prêt), et non sur le service. */
    static boolean estPersonnelle(String pouvoir) {
        return PERSONNELLES.contains(pouvoir);
    }

    /** Demande personnelle du DG : aucun subalterne n'en décide, et SIGA ne connaît personne au-dessus de lui. */
    public boolean sansDecideur(String pouvoir, Long demandeurId) {
        return estPersonnelle(pouvoir) && hierarchie.estLeDg(demandeurId);
    }

    /**
     * Peut se réserver la demande : un DG, sur la demande d'un autre, pas encore réservée. Inutile sans délégation de
     * signature : le DG décide déjà seul.
     */
    public boolean peutReserver(UtilisateurConnecte moi, String pouvoir, Long demandeurId, Long reserveePar) {
        return reserveePar == null && estDg(moi) && !moi.id().equals(demandeurId)
                && !delegations.delegataires(pouvoir, droits.aujourdhui()).isEmpty();
    }

    /** Peut rendre la demande à la file commune : un DG, quand elle est réservée. */
    public boolean peutLeverReserve(UtilisateurConnecte moi, Long demandeurId, Long reserveePar) {
        return reserveePar != null && estDg(moi) && !moi.id().equals(demandeurId);
    }

    /**
     * Peut revenir sur la décision : un DG, sur une décision prise au titre de DGA, pas sur sa propre demande.
     * Le motif écrit est exigé par l'appelant.
     */
    public boolean peutReviser(UtilisateurConnecte moi, Long demandeurId, Titre decideeA) {
        return decideeA == Titre.DGA && estDg(moi) && !moi.id().equals(demandeurId);
    }

    /**
     * À notifier à l'arrivée d'une demande : le DG, intérimaires compris, et le DGA qui a sa signature, sauf le demandeur.
     * Vide pour une demande personnelle du DG.
     */
    @Transactional(readOnly = true)
    public List<Long> decideurs(String pouvoir, Long demandeurId) {
        if (sansDecideur(pouvoir, demandeurId)) {
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>(attributions.titulairesActifs(Permissions.ROLE_DIRECTION_GENERALE, droits.aujourdhui()));
        if (hierarchie.estLeDg(demandeurId)) {
            return List.copyOf(ids);
        }
        List<Long> dga = attributions.titulairesActifs(Permissions.ROLE_DGA, droits.aujourdhui());
        delegations.delegataires(pouvoir, droits.aujourdhui()).stream().filter(dga::contains).forEach(ids::add);
        ids.remove(demandeurId);
        return List.copyOf(ids);
    }

    /** Les autres décideurs, à prévenir quand la demande se ferme (ni le demandeur, ni celui qui a décidé). */
    @Transactional(readOnly = true)
    public List<Long> autresDecideurs(String pouvoir, Long demandeurId, Long decideurId) {
        return decideurs(pouvoir, demandeurId).stream().filter(i -> !Objects.equals(i, decideurId)).toList();
    }

    /** Dit au demandeur que personne ne peut répondre dans SIGA, au lieu de laisser la demande attendre sans bruit. */
    @Transactional
    public void prevenirSansDecideur(Long demandeurId, String demande) {
        if (demandeurId != null) {
            notifications.notifier(demandeurId, Module.SOCLE, "SANS_DECIDEUR", "Aucune décision dans SIGA pour votre demande",
                    "Un subalterne ne décide pas pour son supérieur : " + demande + " reste enregistrée, sans décision.", null);
        }
    }

    private static boolean estDg(UtilisateurConnecte moi) {
        return moi.attributions().stream().anyMatch(p -> Permissions.ROLE_DIRECTION_GENERALE.equals(p.roleCode()));
    }
}
