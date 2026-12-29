package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.PresenceDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.CategoriePiece;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.socle.service.PorteEntreeAgents;
import java.time.Clock;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accueil du module RH : les chiffres et les listes qu'un gestionnaire RH regarde chaque jour, bornés
 * à sa portée (RG-05). Rien n'est tracé : on n'y lit que des noms, pas le contenu des dossiers.
 */
@Service
public class TableauDeBordRhService {

    /** Au plus tant de lignes par liste ; le total est donné à part. */
    static final int LIGNES_MAX = 8;
    /** Horizon des prochains départs en congé. */
    static final int JOURS_A_VENIR = 14;

    private final AgentDepot agents;
    private final DemandeCongeDepot conges;
    private final PresenceDepot presences;
    private final DirectionDepot directions;
    private final EcheancesRhService echeances;
    private final CloisonnementService cloisonnement;
    private final JdbcClient jdbc;
    private final Clock horloge;
    private final PorteEntreeAgents porteEntree;

    public TableauDeBordRhService(AgentDepot agents, DemandeCongeDepot conges, PresenceDepot presences,
                                  DirectionDepot directions, EcheancesRhService echeances,
                                  CloisonnementService cloisonnement, JdbcClient jdbc, Clock horloge, PorteEntreeAgents porteEntree) {
        this.agents = agents;
        this.conges = conges;
        this.presences = presences;
        this.directions = directions;
        this.echeances = echeances;
        this.cloisonnement = cloisonnement;
        this.jdbc = jdbc;
        this.horloge = horloge;
        this.porteEntree = porteEntree;
    }

    public record Ligne(Long agentId, String nom, String detail) {
    }

    public record Liste(int total, List<Ligne> lignes) {
        static Liste de(List<Ligne> toutes) {
            return new Liste(toutes.size(), toutes.stream().limit(LIGNES_MAX).toList());
        }
    }

    public record Repartition(String cle, String libelle, int nombre) {
    }

    public record TableauDeBord(LocalDate date, int effectif, int departsEnCours, List<Repartition> parStatutEmploi,
                                List<Repartition> parSexe, List<Repartition> parEntite, int presencesSaisies,
                                Liste enCongeAujourdhui, Liste congesAVenir, int demandesEnCours,
                                Liste departs, Liste dossiersACompleter, Liste anniversaires, Liste comptesSansDossier,
                                Liste echeances) {
    }

    /** Calcule les chiffres de l'accueil RH, limités aux entités que la personne connectée peut consulter. */
    @Transactional(readOnly = true)
    public TableauDeBord calculer() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.DOSSIER_LIRE);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires RH.");
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        List<Agent> tous = agents.enActivite(p.touteLArca(), p.directions().isEmpty() ? List.of(-1L) : p.directions());
        List<Agent> actifs = tous.stream().filter(a -> a.getStatut() == StatutAgent.ACTIF).toList();
        Map<Long, Agent> parId = tous.stream().collect(Collectors.toMap(Agent::getId, Function.identity()));
        Set<Long> ids = parId.keySet();
        Map<Long, String> noms = new HashMap<>();
        directions.findAll().forEach((Direction d) -> noms.put(d.getId(), d.getLibelle()));

        // Effectif ------------------------------------------------------------------------------
        Map<StatutEmploi, Integer> statuts = new EnumMap<>(StatutEmploi.class);
        actifs.forEach(a -> statuts.merge(a.getStatutEmploi(), 1, Integer::sum));
        List<Repartition> parStatut = statuts.entrySet().stream()
                .map(e -> new Repartition(e.getKey().name(), null, e.getValue())).toList();
        Map<String, Integer> sexes = new LinkedHashMap<>();
        sexes.put("F", 0);
        sexes.put("M", 0);
        sexes.put("", 0);
        actifs.forEach(a -> sexes.merge(a.getSexe() == null ? "" : a.getSexe(), 1, Integer::sum));
        List<Repartition> parSexe = sexes.entrySet().stream().filter(e -> e.getValue() > 0)
                .map(e -> new Repartition(e.getKey(), switch (e.getKey()) {
                    case "F" -> "Femmes";
                    case "M" -> "Hommes";
                    default -> "Non renseigné";
                }, e.getValue())).toList();
        Map<Long, Integer> entites = new HashMap<>();
        actifs.forEach(a -> entites.merge(a.getDirectionId(), 1, Integer::sum));
        List<Repartition> parEntite = entites.entrySet().stream()
                .map(e -> new Repartition(String.valueOf(e.getKey()), noms.getOrDefault(e.getKey(), "?"), e.getValue()))
                .sorted(Comparator.comparingInt(Repartition::nombre).reversed().thenComparing(Repartition::libelle))
                .toList();

        // Aujourd'hui et congés -----------------------------------------------------------------
        int saisies = ids.isEmpty() ? 0 : presences.findByAgentIdInAndDateBetween(ids, aujourdhui, aujourdhui).size();
        List<DemandeConge> accordees = ids.isEmpty() ? List.of()
                : conges.accordeesSur(ids, aujourdhui, aujourdhui.plusDays(JOURS_A_VENIR));
        List<Ligne> enConge = accordees.stream()
                .filter(d -> !d.getDateDebut().isAfter(aujourdhui))
                .sorted(Comparator.comparing(DemandeConge::getDateReprise, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(d -> ligne(parId.get(d.getAgentId()), d.getType().getLibelle()
                        + (d.getDateReprise() == null ? "" : ", reprise le " + Textes.dateFr(d.getDateReprise()))))
                .toList();
        List<Ligne> aVenir = accordees.stream()
                .filter(d -> d.getDateDebut().isAfter(aujourdhui))
                .sorted(Comparator.comparing(DemandeConge::getDateDebut))
                .map(d -> ligne(parId.get(d.getAgentId()), d.getType().getLibelle() + " du "
                        + Textes.dateFr(d.getDateDebut()) + " au " + Textes.dateFr(d.getDateFin())))
                .toList();
        int enCours = (int) conges.findByStatutOrderBySoumiseLeAscIdAsc(StatutConge.EN_COURS).stream()
                .filter(d -> p.couvre(d.getDirectionId())).count();

        // Départs, dossiers à compléter, anniversaires -------------------------------------------
        List<Ligne> departs = tous.stream().filter(a -> a.getStatut() == StatutAgent.DEPART_EN_COURS)
                .sorted(Comparator.comparing(Agent::getDateDepart, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(a -> ligne(a, a.getDateDepart() == null ? null : "départ le " + Textes.dateFr(a.getDateDepart())))
                .toList();
        Set<Long> avecPhoto = idsAvec("SELECT agent_id FROM rh.agent_photo WHERE agent_id IN (:ids)", ids);
        Set<Long> avecIdentite = idsAvec("SELECT DISTINCT agent_id FROM rh.piece_jointe WHERE retiree = false "
                + "AND categorie = '" + CategoriePiece.IDENTITE.name() + "' AND agent_id IN (:ids)", ids);
        List<Ligne> aCompleter = new ArrayList<>();
        for (Agent a : actifs) {
            List<String> manque = new ArrayList<>();
            if (!avecPhoto.contains(a.getId())) manque.add("photo");
            if (a.getNinu() == null) manque.add("NINU");
            if (!avecIdentite.contains(a.getId())) manque.add("pièce d'identité");
            if (a.getDateNaissance() == null) manque.add("date de naissance");
            if (a.getBanqueCode() == null) manque.add("compte bancaire");
            if (a.getStatutEmploi() == StatutEmploi.CONTRACTUEL && a.getDateFinContrat() == null) manque.add("fin du contrat");
            if (!manque.isEmpty()) {
                aCompleter.add(ligne(a, "manque : " + String.join(", ", manque)));
            }
        }
        List<Ligne> anniversaires = actifs.stream()
                .filter(a -> a.getDateNaissance() != null && a.getDateNaissance().getMonth() == aujourdhui.getMonth())
                .sorted(Comparator.comparing(a -> MonthDay.from(a.getDateNaissance())))
                .map(a -> ligne(a, "le " + a.getDateNaissance().getDayOfMonth()
                        + (MonthDay.from(a.getDateNaissance()).equals(MonthDay.from(aujourdhui)) ? " (aujourd'hui)" : "")))
                .toList();

        // Comptes ouverts avant que le dossier soit obligatoire : la RH enregistre le dossier et le relie au compte.
        List<Ligne> sansDossier = porteEntree.comptesSansDossier(p).stream()
                .map(u -> new Ligne(null, u.getNomComplet(), u.getIdentifiant())).toList();

        List<Ligne> aEcheance = echeances.aSuivre(actifs, aujourdhui).stream()
                .map(e -> ligne(e.agent(), e.nature().libelle() + (e.depassee(aujourdhui) ? " dépassée depuis le " : " le ")
                        + Textes.dateFr(e.date())))
                .toList();

        return new TableauDeBord(aujourdhui, actifs.size(), departs.size(), parStatut, parSexe, parEntite, saisies,
                Liste.de(enConge), Liste.de(aVenir), enCours, Liste.de(departs), Liste.de(aCompleter),
                Liste.de(anniversaires), Liste.de(sansDossier), Liste.de(aEcheance));
    }

    /** Parmi ces agents, ceux que renvoie la requête (évite une requête avec une liste vide). */
    private Set<Long> idsAvec(String sql, Set<Long> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql(sql).param("ids", ids).query(Long.class).list());
    }

    private static Ligne ligne(Agent a, String detail) {
        return a == null ? new Ligne(null, "?", detail) : new Ligne(a.getId(), a.getPrenom() + " " + a.getNom(), detail);
    }
}
