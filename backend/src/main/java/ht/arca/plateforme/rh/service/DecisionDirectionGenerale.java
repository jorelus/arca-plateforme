package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.Permissions;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * File commune de décision de la Direction générale (Orelus, 22 déc. 2026), la même pour toute demande
 * qui finit chez le DG (congés, prêts internes…) :
 * <ol>
 *   <li>le DG et le DGA voient la demande et sont notifiés ;</li>
 *   <li>le premier qui accorde ou refuse décide, à son titre ; l'autre est notifié ;</li>
 *   <li>le DG peut se réserver une demande : le DGA la voit encore, mais ne décide plus ;</li>
 *   <li>personne ne décide de sa propre demande (celle du DGA va au DG) ;</li>
 *   <li>seul le DG revient sur une décision du DGA, avec un motif écrit.</li>
 * </ol>
 * L'intérim reste possible : qui reçoit le rôle Direction générale pour une période agit comme DG.
 *
 * <p>La classe ne connaît aucune demande : elle reçoit des valeurs simples (compte du demandeur, compte
 * qui a réservé, titre de la décision) ; le module garde ses propres contrôles (périmètre, dates…).
 */
@Component
public class DecisionDirectionGenerale {

    /** Rôle du directeur général adjoint (V6_04). */
    public static final String ROLE_DGA = "DGA";

    /** À quel titre une décision est prise. */
    public enum Titre { DG, DGA }

    private final AttributionRoleDepot attributions;
    private final DroitsService droits;

    public DecisionDirectionGenerale(AttributionRoleDepot attributions, DroitsService droits) {
        this.attributions = attributions;
        this.droits = droits;
    }

    /** DG si l'utilisateur a aujourd'hui le rôle Direction générale (intérim compris), sinon DGA s'il en a le rôle. */
    public Optional<Titre> titre(UtilisateurConnecte moi) {
        if (aLeRole(moi, Permissions.ROLE_DIRECTION_GENERALE)) {
            return Optional.of(Titre.DG);
        }
        return aLeRole(moi, ROLE_DGA) ? Optional.of(Titre.DGA) : Optional.empty();
    }

    /**
     * Peut décider : DG ou DGA, pas sur sa propre demande, et pas le DGA quand le DG s'est réservé la demande.
     *
     * @param demandeurId compte de l'agent concerné (vide pour un agent sans compte)
     * @param reserveePar compte du DG qui s'est réservé la demande, vide sinon
     */
    public boolean peutDecider(UtilisateurConnecte moi, Long demandeurId, Long reserveePar) {
        Optional<Titre> t = titre(moi);
        if (t.isEmpty() || moi.id().equals(demandeurId)) {
            return false;
        }
        return t.get() == Titre.DG || reserveePar == null;
    }

    /** Peut se réserver la demande : un DG, sur la demande d'un autre, pas encore réservée. */
    public boolean peutReserver(UtilisateurConnecte moi, Long demandeurId, Long reserveePar) {
        return reserveePar == null && titre(moi).orElse(null) == Titre.DG && !moi.id().equals(demandeurId);
    }

    /** Peut rendre la demande à la file commune : un DG, quand elle est réservée. */
    public boolean peutLeverReserve(UtilisateurConnecte moi, Long demandeurId, Long reserveePar) {
        return reserveePar != null && titre(moi).orElse(null) == Titre.DG && !moi.id().equals(demandeurId);
    }

    /**
     * Peut revenir sur la décision : un DG, sur une décision prise au titre de DGA, pas sur sa propre demande.
     * Le motif écrit est exigé par l'appelant.
     */
    public boolean peutReviser(UtilisateurConnecte moi, Long demandeurId, Titre decideeA) {
        return decideeA == Titre.DGA && titre(moi).orElse(null) == Titre.DG && !moi.id().equals(demandeurId);
    }

    /** Tous les décideurs du jour (DG, intérimaires compris, et DGA), sauf le demandeur : à notifier à l'arrivée. */
    @Transactional(readOnly = true)
    public List<Long> decideurs(Long demandeurId) {
        Set<Long> ids = new LinkedHashSet<>(attributions.titulairesActifs(Permissions.ROLE_DIRECTION_GENERALE, droits.aujourdhui()));
        ids.addAll(attributions.titulairesActifs(ROLE_DGA, droits.aujourdhui()));
        ids.remove(demandeurId);
        return List.copyOf(ids);
    }

    /** Les autres décideurs, à prévenir quand la demande se ferme (ni le demandeur, ni celui qui a décidé). */
    @Transactional(readOnly = true)
    public List<Long> autresDecideurs(Long demandeurId, Long decideurId) {
        return decideurs(demandeurId).stream().filter(i -> !Objects.equals(i, decideurId)).toList();
    }

    private static boolean aLeRole(UtilisateurConnecte moi, String role) {
        return moi.attributions().stream().anyMatch(p -> role.equals(p.roleCode()));
    }
}
