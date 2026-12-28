package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mode « Voir comme cet agent » : un administrateur voit la plateforme exactement comme un agent
 * (menus, données, périmètre), sans son mot de passe, pour vérifier ses rôles. Strictement en
 * lecture seule : toute requête d'écriture est refusée par {@code ApercuLectureSeuleFiltre}.
 * Le début et la fin sont inscrits au journal au nom de l'administrateur, comme toute consultation
 * faite pendant l'aperçu.
 */
@Service
public class ApercuService {

    private final UtilisateurDepot utilisateurs;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final Clock horloge;

    public ApercuService(UtilisateurDepot utilisateurs, CloisonnementService cloisonnement, DroitsService droits,
                         JournalAudit audit, Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** Droits de l'agent, marqués « aperçu » au nom de l'administrateur connecté. */
    @Transactional
    public UtilisateurConnecte commencer(Long agentId) {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (moi == null || moi.enApercu()) {
            throw ErreurMetier.interdit("Revenez d'abord à votre propre compte.");
        }
        Utilisateur agent = utilisateurs.findById(agentId)
                .orElseThrow(() -> ErreurMetier.introuvable("Compte introuvable."));
        cloisonnement.exigerAcces(Permissions.UTILISATEUR_GERER,
                agent.getDirection() == null ? null : agent.getDirection().getId());
        if (agent.getId().equals(moi.id())) {
            throw new ErreurMetier("SOI_MEME", "C'est votre propre compte.", HttpStatus.FORBIDDEN);
        }
        if (agent.getStatut() != StatutUtilisateur.ACTIF) {
            throw new ErreurMetier("COMPTE_INACTIF", "On ne voit la plateforme que comme un agent dont le compte est actif.");
        }
        UtilisateurConnecte vue = droits.charger(agent)
                .avecApercu(new UtilisateurConnecte.Apercu(moi.id(), moi.identifiant(), horloge.instant()));
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.DEBUT_APERCU,
                        "Début de l'aperçu comme « " + agent.getIdentifiant() + " » (" + agent.getNomComplet()
                                + "), en lecture seule")
                .entite("utilisateur", agent.getId())
                .auteur(moi.id(), moi.identifiant())
                .apres(Map.of("roles", vue.attributions().stream().map(UtilisateurConnecte.Portee::roleCode)
                        .distinct().sorted().toList()))
                .construire());
        return vue;
    }

    /**
     * Fin de l'aperçu : les droits de l'administrateur, recalculés. Vide si son compte n'est plus
     * actif (la session est alors fermée).
     */
    @Transactional
    public Optional<UtilisateurConnecte> terminer(UtilisateurConnecte vue) {
        tracerFin(vue, "");
        return utilisateurs.findById(vue.apercu().administrateurId())
                .filter(u -> u.getStatut() == StatutUtilisateur.ACTIF)
                .map(droits::charger);
    }

    /** Déconnexion pendant un aperçu : fin de l'aperçu, puis déconnexion de l'administrateur. */
    @Transactional
    public void terminerParDeconnexion(UtilisateurConnecte vue) {
        tracerFin(vue, " (déconnexion)");
        UtilisateurConnecte.Apercu a = vue.apercu();
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.DECONNEXION,
                        "Déconnexion de " + a.administrateurIdentifiant())
                .entite("utilisateur", a.administrateurId())
                .auteur(a.administrateurId(), a.administrateurIdentifiant())
                .construire());
    }

    /** Trace la fin de l'aperçu, avec sa durée, au nom de l'administrateur. */
    private void tracerFin(UtilisateurConnecte vue, String precision) {
        UtilisateurConnecte.Apercu a = vue.apercu();
        long minutes = Duration.between(a.debut(), horloge.instant()).toMinutes();
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.FIN_APERCU,
                        "Fin de l'aperçu comme « " + vue.identifiant() + " » après " + minutes + " min" + precision)
                .entite("utilisateur", vue.id())
                .auteur(a.administrateurId(), a.administrateurIdentifiant())
                .construire());
    }
}
