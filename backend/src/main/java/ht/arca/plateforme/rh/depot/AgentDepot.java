package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux dossiers du personnel. */
public interface AgentDepot extends JpaRepository<Agent, Long> {

    Optional<Agent> findByUtilisateurId(Long utilisateurId);

    /** Comptes de la plateforme reliés à un dossier. */
    @Query("select a.utilisateurId from Agent a where a.utilisateurId is not null")
    java.util.Set<Long> comptesRelies();

    /** Vrai si un autre dossier que {@code saufId} porte ce matricule, sans tenir compte des majuscules. */
    @Query("select count(a) > 0 from Agent a where lower(a.matricule) = lower(?1) and (?2 is null or a.id <> ?2)")
    boolean matriculePris(String matricule, Long saufId);

    /**
     * Recherche dans les dossiers visibles : {@code toutes} lève le filtre par direction ; le texte
     * cherche dans le nom, le prénom et le matricule.
     */
    @Query("""
            select a from Agent a
            where (?1 = true or a.directionId in ?2)
              and a.statut in ?3
              and (?4 is null or a.directionId = ?4)
              and (?5 is null
                   or lower(a.nom) like ?5 or lower(a.prenom) like ?5 or lower(a.matricule) like ?5
                   or lower(concat(a.prenom, ' ', a.nom)) like ?5)
            order by lower(a.nom), lower(a.prenom), a.id
            """)
    Page<Agent> rechercher(boolean toutes, Collection<Long> directions, Collection<StatutAgent> statuts,
                           Long directionId, String texte, Pageable page);

    /** Agents en activité (ou en départ) d'un ensemble d'entités ; {@code toutes} lève le filtre. */
    @Query("""
            select a from Agent a
            where a.statut <> ht.arca.plateforme.rh.domaine.StatutAgent.SORTI
              and (?1 = true or a.directionId in ?2)
            order by lower(a.nom), lower(a.prenom), a.id
            """)
    java.util.List<Agent> enActivite(boolean toutes, Collection<Long> directions);

    /**
     * Agents partis (départ clôturé, ou date de départ passée) dont le compte n'est pas encore désactivé.
     */
    @Query("""
            select a from Agent a, Utilisateur u
            where u.id = a.utilisateurId
              and u.statut <> ht.arca.plateforme.socle.domaine.StatutUtilisateur.DESACTIVE
              and (a.statut = ht.arca.plateforme.rh.domaine.StatutAgent.SORTI
                   or (a.statut = ht.arca.plateforme.rh.domaine.StatutAgent.DEPART_EN_COURS and a.dateDepart < ?1))
            order by a.dateDepart, lower(a.nom), a.id
            """)
    java.util.List<Agent> partisAvecCompteOuvert(java.time.LocalDate jour);

    Optional<Agent> findByMatriculeIgnoreCase(String matricule);

    /** Numéro suivant de la séquence des matricules (V6_10). */
    @Query(value = "SELECT nextval('rh.matricule_seq')", nativeQuery = true)
    long prochainNumeroMatricule();
}
