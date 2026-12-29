package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.AutorisationDgaDepot;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.DroitsService;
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
 * Décision de la Direction générale, la même règle pour toute demande qui finit chez le DG (congés, prêts internes…).
 * Le DG décide. Le DGA ne décide que si le DG l'y autorise, pour ce type de décision (Orelus, 29 déc. 2026, voir
 * {@link ht.arca.plateforme.socle.service.AutorisationDgaService}) ; sans autorisation en cours, il n'a aucun pouvoir.
 * Quand il est autorisé, ils partagent la même file (Orelus, 22 déc. 2026) :
 * <ol>
 *   <li>le DG et le DGA voient la demande et sont notifiés ;</li>
 *   <li>le premier qui accorde ou refuse décide, à son titre ; l'autre est notifié ;</li>
 *   <li>le DG peut se réserver une demande : le DGA la voit encore, mais ne décide plus ;</li>
 *   <li>personne ne décide de sa propre demande (celle du DGA va au DG) ;</li>
 *   <li>seul le DG revient sur une décision du DGA, avec un motif écrit.</li>
 * </ol>
 * L'intérim reste possible : qui reçoit le rôle Direction générale pour une période agit comme DG.
 *
 * <p>La classe ne connaît aucune demande : elle reçoit des valeurs simples (permission de décider, compte du demandeur,
 * compte qui a réservé, titre de la décision) ; le module garde ses propres contrôles (périmètre, dates…).
 */
@Component
public class DecisionDirectionGenerale {

    /** À quel titre une décision est prise. */
    public enum Titre { DG, DGA }

    private final AttributionRoleDepot attributions;
    private final AutorisationDgaDepot autorisations;
    private final DroitsService droits;
    private final NotificationService notifications;

    public DecisionDirectionGenerale(AttributionRoleDepot attributions, AutorisationDgaDepot autorisations, DroitsService droits,
                                     NotificationService notifications) {
        this.attributions = attributions;
        this.autorisations = autorisations;
        this.droits = droits;
        this.notifications = notifications;
    }

    /**
     * À quel titre l'utilisateur décide : DG s'il a aujourd'hui le rôle Direction générale (intérim compris), DGA s'il en a
     * le rôle et que le DG l'autorise pour ce pouvoir ; vide sinon.
     *
     * @param pouvoir permission de décider, par exemple {@code RH_CONGE_DECIDER} ; les droits du DGA ne la contiennent que
     *                si l'autorisation est en vigueur (DroitsService)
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
     * Peut décider : le DG ou le DGA autorisé, pas sur sa propre demande, et pas le DGA quand le DG s'est réservé la
     * demande.
     *
     * @param pouvoir permission de décider
     * @param demandeurId compte de l'agent concerné (vide pour un agent sans compte)
     * @param reserveePar compte du DG qui s'est réservé la demande, vide sinon
     */
    public boolean peutDecider(UtilisateurConnecte moi, String pouvoir, Long demandeurId, Long reserveePar) {
        Optional<Titre> t = titre(moi, pouvoir);
        if (t.isEmpty() || moi.id().equals(demandeurId)) {
            return false;
        }
        return t.get() == Titre.DG || reserveePar == null;
    }

    /**
     * Peut se réserver la demande : un DG, sur la demande d'un autre, pas encore réservée. Inutile quand le DGA n'est pas
     * autorisé : le DG décide déjà seul.
     */
    public boolean peutReserver(UtilisateurConnecte moi, String pouvoir, Long demandeurId, Long reserveePar) {
        return reserveePar == null && estDg(moi) && !moi.id().equals(demandeurId)
                && autorisations.autorise(pouvoir, droits.aujourdhui());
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

    /** Tous les décideurs du jour (DG, intérimaires compris, et DGA s'il est autorisé), sauf le demandeur : à notifier à l'arrivée. */
    @Transactional(readOnly = true)
    public List<Long> decideurs(String pouvoir, Long demandeurId) {
        Set<Long> ids = new LinkedHashSet<>(attributions.titulairesActifs(Permissions.ROLE_DIRECTION_GENERALE, droits.aujourdhui()));
        if (autorisations.autorise(pouvoir, droits.aujourdhui())) {
            ids.addAll(attributions.titulairesActifs(Permissions.ROLE_DGA, droits.aujourdhui()));
        }
        ids.remove(demandeurId);
        return List.copyOf(ids);
    }

    /** Les autres décideurs, à prévenir quand la demande se ferme (ni le demandeur, ni celui qui a décidé). */
    @Transactional(readOnly = true)
    public List<Long> autresDecideurs(String pouvoir, Long demandeurId, Long decideurId) {
        return decideurs(pouvoir, demandeurId).stream().filter(i -> !Objects.equals(i, decideurId)).toList();
    }

    /**
     * Le DG fait une demande et n'a autorisé aucun DGA : personne ne peut y répondre, puisque nul ne décide de sa propre
     * demande. SIGA le lui dit au lieu de laisser la demande attendre sans bruit.
     */
    @Transactional
    public void prevenirSansDecideur(Long demandeurId, String demande) {
        if (demandeurId != null) {
            notifications.notifier(demandeurId, Module.SOCLE, "SANS_DECIDEUR", "Personne ne peut décider de votre demande",
                    "Aucune autre personne ne peut décider : " + demande + ". Pour qu'elle avance, autorisez le DGA à décider.",
                    "/pouvoirs-dga");
        }
    }

    private static boolean estDg(UtilisateurConnecte moi) {
        return moi.attributions().stream().anyMatch(p -> Permissions.ROLE_DIRECTION_GENERALE.equals(p.roleCode()));
    }
}
