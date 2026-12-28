package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.PresenceDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.Presence;
import ht.arca.plateforme.rh.domaine.SourcePresence;
import ht.arca.plateforme.rh.domaine.StatutPresence;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Présences et absences (RH-03, D-36). La RH saisit la feuille du jour ou importe l'export d'une
 * pointeuse ; les chefs de service et les directeurs consultent celle de leur périmètre. Un congé
 * accordé apparaît de lui-même sur la feuille. Une arrivée après {@code arca.rh.heure-limite-arrivee}
 * compte comme un retard.
 */
@Service
public class PresenceService {

    private final PresenceDepot presences;
    private final AgentDepot agents;
    private final DemandeCongeDepot conges;
    private final DossierService dossiers;
    private final CalendrierConges calendrier;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final LocalTime heureLimite;

    public PresenceService(PresenceDepot presences, AgentDepot agents, DemandeCongeDepot conges, DossierService dossiers,
                           CalendrierConges calendrier, CloisonnementService cloisonnement, DroitsService droits,
                           JournalAudit audit, @Value("${arca.rh.heure-limite-arrivee:08:15}") String heureLimite) {
        this.presences = presences;
        this.agents = agents;
        this.conges = conges;
        this.dossiers = dossiers;
        this.calendrier = calendrier;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.audit = audit;
        this.heureLimite = LocalTime.parse(heureLimite);
    }

    public record Saisie(Long agentId, StatutPresence statut, LocalTime heureArrivee, LocalTime heureDepart,
                         String motif) {
    }

    /** Une ligne de la feuille du jour : la présence saisie, ou le congé accordé qui couvre le jour. */
    public record Ligne(Agent agent, Presence presence, String conge) {
    }

    public record Recapitulatif(Agent agent, Map<StatutPresence, Integer> jours, int joursConge, int joursOuvrables,
                                int nonRenseignes) {
    }

    public record Import(int creees, int modifiees) {
    }

    // Feuille du jour ---------------------------------------------------------------------------

    /** Feuille de présence d'un jour : chaque agent visible, sa présence saisie et son congé éventuel. */
    @Transactional(readOnly = true)
    public List<Ligne> feuille(LocalDate date, Long directionId) {
        List<Agent> liste = agentsVisibles(directionId);
        Map<Long, Presence> parAgent = new HashMap<>();
        Map<Long, String> enConge = new HashMap<>();
        List<Long> ids = liste.stream().map(Agent::getId).toList();
        if (!ids.isEmpty()) {
            presences.findByAgentIdInAndDateBetween(ids, date, date).forEach(p -> parAgent.put(p.getAgentId(), p));
            conges.accordeesSur(ids, date, date).forEach(d -> enConge.put(d.getAgentId(), d.getType().getLibelle()));
        }
        return liste.stream().map(a -> new Ligne(a, parAgent.get(a.getId()), enConge.get(a.getId()))).toList();
    }

    /**
     * Enregistre les présences d'un jour passé ou du jour même, pour les agents que la personne connectée peut
     * saisir.
     */
    @Transactional
    public int enregistrer(LocalDate date, List<Saisie> lignes) {
        Perimetre saisir = cloisonnement.perimetre(PermissionsRh.PRESENCE_SAISIR);
        if (saisir.estVide()) {
            throw ErreurMetier.interdit("Saisie des présences réservée à la RH.");
        }
        if (date == null || date.isAfter(droits.aujourdhui())) {
            throw new ErreurMetier("DATE_INVALIDE", "On ne saisit pas les présences d'un jour à venir.");
        }
        int n = 0;
        Set<Long> vus = new HashSet<>();
        for (Saisie s : lignes == null ? List.<Saisie>of() : lignes) {
            Agent a = agents.findById(s.agentId() == null ? -1L : s.agentId())
                    .filter(x -> saisir.couvre(x.getDirectionId()))
                    .orElseThrow(DossierService::introuvable);
            if (!vus.add(a.getId())) {
                throw new ErreurMetier("AGENT_EN_DOUBLE", "Un agent apparaît deux fois.");
            }
            if (s.statut() == null) {
                continue;
            }
            appliquer(a, date, s.statut(), s.heureArrivee(), s.heureDepart(), s.motif(), SourcePresence.SAISIE);
            n++;
        }
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Présences du " + date + " : " + n + " ligne(s) saisie(s)")
                .entite("presence", date.toString()).construire());
        return n;
    }

    // Import de pointeuse -----------------------------------------------------------------------

    /**
     * Import de l'export d'une pointeuse : CSV « ; » en UTF-8, {@code matricule;date;arrivée;départ}
     * (date AAAA-MM-JJ ou JJ/MM/AAAA, heures HH:MM). En tout ou rien : la réponse liste les lignes en erreur.
     */
    @Transactional
    public Import importer(byte[] contenu) {
        Perimetre saisir = cloisonnement.perimetre(PermissionsRh.PRESENCE_SAISIR);
        if (saisir.estVide()) {
            throw ErreurMetier.interdit("Import des présences réservé à la RH.");
        }
        List<String> erreurs = new ArrayList<>();
        record Pointage(Agent agent, LocalDate date, LocalTime arrivee, LocalTime depart) {
        }
        List<Pointage> pointages = new ArrayList<>();
        Set<String> vus = new HashSet<>();
        for (LecteurCsv.Ligne l : LecteurCsv.lire(contenu, "matricule")) {
            String ou = "Ligne " + l.numero() + " : ";
            Optional<Agent> a = agents.findByMatriculeIgnoreCase(l.valeur(0)).filter(x -> saisir.couvre(x.getDirectionId()));
            if (a.isEmpty()) {
                erreurs.add(ou + "matricule « " + l.valeur(0) + " » inconnu.");
                continue;
            }
            LocalDate date = date(l.valeur(1));
            if (date == null || date.isAfter(droits.aujourdhui())) {
                erreurs.add(ou + "date « " + l.valeur(1) + " » invalide.");
                continue;
            }
            LocalTime arrivee = heure(l.valeur(2));
            LocalTime depart = heure(l.valeur(3));
            if (arrivee == null || (!l.valeur(3).isBlank() && depart == null)) {
                erreurs.add(ou + "heure invalide (format HH:MM).");
                continue;
            }
            if (depart != null && depart.isBefore(arrivee)) {
                erreurs.add(ou + "le départ précède l'arrivée.");
                continue;
            }
            if (!vus.add(a.get().getId() + "@" + date)) {
                erreurs.add(ou + "pointage en double pour cet agent et ce jour.");
                continue;
            }
            pointages.add(new Pointage(a.get(), date, arrivee, depart));
        }
        if (!erreurs.isEmpty()) {
            throw LecteurCsv.erreurs(erreurs);
        }
        int creees = 0;
        int modifiees = 0;
        for (Pointage p : pointages) {
            StatutPresence statut = p.arrivee().isAfter(heureLimite) ? StatutPresence.RETARD : StatutPresence.PRESENT;
            if (appliquer(p.agent(), p.date(), statut, p.arrivee(), p.depart(), null, SourcePresence.POINTEUSE)) {
                creees++;
            } else {
                modifiees++;
            }
        }
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION,
                        "Import de pointeuse : " + creees + " présence(s) créée(s), " + modifiees + " mise(s) à jour")
                .entite("presence", "import").construire());
        return new Import(creees, modifiees);
    }

    // Consultation ------------------------------------------------------------------------------

    /** Présences d'un agent sur une période : l'agent lui-même, la RH, son chef ou son directeur. */
    @Transactional(readOnly = true)
    public List<Presence> historique(Long agentId, LocalDate du, LocalDate au) {
        Agent a = agents.findById(agentId).orElseThrow(DossierService::introuvable);
        if (!DossierService.estLuiMeme(a, DossierService.connecte()) && !consultable(a)) {
            throw DossierService.introuvable();
        }
        return presences.findByAgentIdAndDateBetweenOrderByDateAsc(a.getId(), du, au);
    }

    /** Récapitulatif du mois par agent : présences, congés accordés et jours ouvrables. */
    @Transactional(readOnly = true)
    public List<Recapitulatif> recapitulatif(YearMonth mois, Long directionId) {
        List<Agent> liste = agentsVisibles(directionId);
        LocalDate du = mois.atDay(1);
        LocalDate au = mois.atEndOfMonth();
        int ouvrables = calendrier.joursOuvrables(du, au);
        List<Long> ids = liste.stream().map(Agent::getId).toList();
        Map<Long, List<Presence>> parAgent = new HashMap<>();
        Map<Long, Integer> joursConge = new HashMap<>();
        if (!ids.isEmpty()) {
            presences.findByAgentIdInAndDateBetween(ids, du, au)
                    .forEach(p -> parAgent.computeIfAbsent(p.getAgentId(), k -> new ArrayList<>()).add(p));
            for (DemandeConge d : conges.accordeesSur(ids, du, au)) {
                LocalDate debut = d.getDateDebut().isBefore(du) ? du : d.getDateDebut();
                LocalDate fin = d.getDateFin().isAfter(au) ? au : d.getDateFin();
                joursConge.merge(d.getAgentId(), calendrier.joursOuvrables(debut, fin), Integer::sum);
            }
        }
        List<Recapitulatif> r = new ArrayList<>();
        for (Agent a : liste) {
            Map<StatutPresence, Integer> jours = new EnumMap<>(StatutPresence.class);
            for (StatutPresence s : StatutPresence.values()) {
                jours.put(s, 0);
            }
            List<Presence> ps = parAgent.getOrDefault(a.getId(), List.of());
            ps.forEach(p -> jours.merge(p.getStatut(), 1, Integer::sum));
            int conge = joursConge.getOrDefault(a.getId(), 0);
            r.add(new Recapitulatif(a, jours, conge, ouvrables, Math.max(0, ouvrables - ps.size() - conge)));
        }
        return r;
    }

    // Outils ------------------------------------------------------------------------------------

    /** @return {@code true} si la ligne a été créée, {@code false} si elle existait déjà */
    private boolean appliquer(Agent a, LocalDate date, StatutPresence statut, LocalTime arrivee, LocalTime depart,
                              String motif, SourcePresence source) {
        boolean absence = statut == StatutPresence.ABSENCE_JUSTIFIEE || statut == StatutPresence.ABSENCE_NON_JUSTIFIEE;
        if (absence && (arrivee != null || depart != null)) {
            throw new ErreurMetier("HEURES_INCOHERENTES", "Une absence n'a pas d'heure d'arrivée ni de départ.");
        }
        if (arrivee != null && depart != null && depart.isBefore(arrivee)) {
            throw new ErreurMetier("HEURES_INCOHERENTES", "L'heure de départ précède l'heure d'arrivée.");
        }
        if (statut == StatutPresence.ABSENCE_JUSTIFIEE && Textes.nettoyer(motif) == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez le motif de l'absence justifiée.");
        }
        Optional<Presence> existante = presences.findByAgentIdAndDate(a.getId(), date);
        Presence p = existante.orElseGet(() -> new Presence(a.getId(), date));
        p.setStatut(statut);
        p.setHeureArrivee(arrivee);
        p.setHeureDepart(depart);
        p.setMotif(Textes.nettoyer(motif));
        p.setSource(source);
        presences.save(p);
        return existante.isEmpty();
    }

    /**
     * Agents en activité que la personne connectée peut consulter ou saisir, filtrés sur une entité si elle est
     * indiquée.
     */
    private List<Agent> agentsVisibles(Long directionId) {
        Perimetre p = union(cloisonnement.perimetre(PermissionsRh.PRESENCE_CONSULTER),
                cloisonnement.perimetre(PermissionsRh.PRESENCE_SAISIR));
        if (p.estVide()) {
            throw ErreurMetier.interdit("Consultation des présences réservée à la RH et aux responsables.");
        }
        List<Agent> liste = agents.enActivite(p.touteLArca(), p.directions().isEmpty() ? List.of(-1L) : p.directions());
        return directionId == null ? liste : liste.stream().filter(a -> a.getDirectionId().equals(directionId)).toList();
    }

    private boolean consultable(Agent a) {
        return cloisonnement.perimetre(PermissionsRh.PRESENCE_CONSULTER).couvre(a.getDirectionId())
                || cloisonnement.perimetre(PermissionsRh.PRESENCE_SAISIR).couvre(a.getDirectionId());
    }

    /** Réunit deux périmètres. */
    private static Perimetre union(Perimetre a, Perimetre b) {
        if (a.touteLArca() || b.touteLArca()) {
            return Perimetre.TOUTE_L_ARCA;
        }
        Set<Long> d = new HashSet<>(a.directions());
        d.addAll(b.directions());
        return new Perimetre(false, d);
    }

    /** Lit une date AAAA-MM-JJ ou JJ/MM/AAAA ; {@code null} si elle est illisible. */
    private static LocalDate date(String s) {
        for (DateTimeFormatter f : List.of(DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("dd/MM/yyyy"))) {
            try {
                return LocalDate.parse(s.trim(), f);
            } catch (DateTimeParseException e) {
                // format suivant
            }
        }
        return null;
    }

    /** Lit une heure (8:30 est accepté pour 08:30) ; {@code null} si elle est vide ou illisible. */
    private static LocalTime heure(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(s.trim().length() == 4 ? "0" + s.trim() : s.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
