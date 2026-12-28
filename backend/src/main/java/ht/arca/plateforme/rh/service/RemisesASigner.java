package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.socle.domaine.Module;
import java.util.Collection;
import java.util.Optional;

/**
 * Remises d'un module dont la réception se signe (Orelus, 28 déc. 2026). Le module dit ce qui est remis et ce que l'agent
 * connecté peut faire ; {@link ReceptionService} s'occupe de la signature. RH ne dépend ainsi d'aucun de ces modules.
 */
public interface RemisesASigner {

    /** Sorte de remise, dans l'adresse et en base : « affectations », « services », « distributions ». */
    String objet();

    /** La remise, avec les droits de l'agent connecté ; vide si elle n'existe pas ou ne se signe pas. */
    Optional<Remise> trouver(Long id);

    /**
     * @param contenu      ce qui est remis, lu avant de signer et recopié sur le reçu
     * @param agentId      dossier de la personne attendue ; vide pour un service ou une direction
     * @param remisParId   compte qui a enregistré la remise : il ne signe jamais la réception
     * @param enCours      faux quand il n'y a plus rien à signer (bien restitué)
     * @param remettre     l'agent connecté gère la remise et peut faire signer sur son écran
     * @param destinataire l'agent connecté est la personne attendue et peut confirmer depuis sa session
     * @param consulter    l'agent connecté suit ces remises et peut lire le reçu
     * @param directeurs   directeurs dont relève celui qui remet, prévenus en cas de doute
     */
    record Remise(Module module, String beneficiaire, String contenu, Long agentId, Long remisParId, boolean enCours,
                  boolean remettre, boolean destinataire, boolean consulter, Collection<Long> directeurs) {
    }
}
