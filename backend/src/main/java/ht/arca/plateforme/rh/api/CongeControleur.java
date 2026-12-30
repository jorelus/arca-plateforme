package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.Avis;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.DroitConge;
import ht.arca.plateforme.rh.domaine.EtapeCircuitConge;
import ht.arca.plateforme.rh.domaine.HistoriqueConge;
import ht.arca.plateforme.rh.domaine.JourFerie;
import ht.arca.plateforme.rh.domaine.NatureEtapeCircuit;
import ht.arca.plateforme.rh.domaine.NatureHistorique;
import ht.arca.plateforme.rh.domaine.PorteeEtape;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeConge;
import ht.arca.plateforme.rh.service.AbsencesService;
import ht.arca.plateforme.rh.service.Anciennete;
import ht.arca.plateforme.rh.service.CalendrierConges;
import ht.arca.plateforme.rh.service.CongeService;
import ht.arca.plateforme.rh.service.DecisionPapierService;
import ht.arca.plateforme.rh.service.InterimService;
import ht.arca.plateforme.rh.service.ParametresCongeService;
import ht.arca.plateforme.rh.service.SoldeService;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.ConnexionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Congés : demandes, circuit d'avis, soldes et paramètres (RH-02, RG-18, D-41). */
@RestController
@RequestMapping("/api/rh")
public class CongeControleur {

    private final CongeService conges;
    private final AbsencesService absences;
    private final SoldeService soldes;
    private final ParametresCongeService parametres;
    private final CalendrierConges calendrier;
    private final UtilisateurDepot utilisateurs;
    private final DirectionDepot directions;
    private final ConnexionService connexion;
    private final InterimService interims;
    private final Clock horloge;
    private final DecisionPapierService papiers;

    public CongeControleur(CongeService conges, AbsencesService absences, SoldeService soldes,
                           ParametresCongeService parametres,
                           CalendrierConges calendrier, UtilisateurDepot utilisateurs, DirectionDepot directions,
                           ConnexionService connexion, InterimService interims, Clock horloge,
                           DecisionPapierService papiers) {
        this.papiers = papiers;
        this.interims = interims;
        this.horloge = horloge;
        this.connexion = connexion;
        this.conges = conges;
        this.absences = absences;
        this.soldes = soldes;
        this.parametres = parametres;
        this.calendrier = calendrier;
        this.utilisateurs = utilisateurs;
        this.directions = directions;
    }

    // Demandes ----------------------------------------------------------------------------------

    /**
     * Signature électronique (Orelus, 21 déc. 2026) : confirmer son identité par son mot de passe ou son
     * code de double authentification, dans une transaction à part pour que les échecs soient comptés.
     */
    private void signer(String signature) {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (moi == null) {
            throw ErreurMetier.interdit("Connexion requise.");
        }
        connexion.confirmerIdentite(moi.id(), signature);
    }

    @GetMapping("/conges")
    public List<DemandeResume> lister(@RequestParam(defaultValue = "MES_DEMANDES") CongeService.Vue vue) {
        return conges.lister(vue).stream().map(this::resume).toList();
    }

    @PostMapping("/conges/simulation")
    public CongeService.Simulation simuler(@Valid @RequestBody SaisieDemande s,
                                           @RequestParam(required = false) Long demande) {
        return conges.simuler(s.versService(), demande);
    }

    @PostMapping("/conges")
    @ResponseStatus(HttpStatus.CREATED)
    public DemandeDetail soumettre(@Valid @RequestBody SaisieDemande s) {
        signer(s.signature());
        return detail(conges.soumettre(s.versService()));
    }

    /** Calendrier des absences d'un mois (AAAA-MM), pour ceux qui traitent les demandes. */
    @GetMapping("/conges/calendrier")
    public AbsencesService.Absences calendrier(@RequestParam YearMonth mois,
                                               @RequestParam(required = false) Long directionId) {
        return absences.duMois(mois, directionId);
    }

    /** Collègues de la même entité absents pendant cette demande. */
    @GetMapping("/conges/{id}/absences")
    public AbsencesService.Absences absencesPendant(@PathVariable Long id) {
        return absences.pendant(id);
    }

    @GetMapping("/conges/{id}")
    public DemandeDetail consulter(@PathVariable Long id) {
        return detail(conges.consulter(id));
    }

    /** Feuille de congé imprimable : demande, avis du circuit, état de carrière de l'agent. */
    @GetMapping("/conges/{id}/feuille")
    public FeuilleVue feuille(@PathVariable Long id) {
        CongeService.Feuille f = conges.feuille(id);
        List<EtapeVue> etapes = parametres.circuit().stream()
                .filter(e -> e.isActif() || f.demande().getHistorique().stream().anyMatch(h -> e.getCode().equals(h.getEtapeCode())))
                .map(EtapeVue::de).toList();
        return new FeuilleVue(detail(f.demande()), f.demande().getType().getCode(), f.agent().getStatutEmploi(),
                f.agent().getDateEntree(),
                f.carriere().stream().map(p -> new PeriodeCarriere(p.getStatutEmploi(), p.getDateDebut(), p.getDateFin())).toList(),
                f.anciennete(), etapes);
    }

    /** Avis, contrôle ou décision de l'étape en attente. */
    @PostMapping("/conges/{id}/traitement")
    public DemandeDetail traiter(@PathVariable Long id, @Valid @RequestBody SaisieAvis s) {
        signer(s.signature());
        return detail(conges.traiter(id, s.avis(), s.commentaire(), s.derogation()));
    }

    /** Décision signée sur papier par l'intérimaire extérieur du DG, avec le document. */
    @PostMapping(path = "/conges/{id}/decision-papier", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DemandeDetail enregistrerDecisionPapier(@PathVariable Long id, @ModelAttribute SaisieDecisionPapier s) throws IOException {
        return detail(conges.enregistrerDecisionPapier(id, s.accorder() ? Avis.FAVORABLE : Avis.DEFAVORABLE, s.motif(),
                s.derogation(), s.document()));
    }

    @GetMapping("/conges/{id}/decision-papier")
    public ResponseEntity<Resource> decisionPapier(@PathVariable Long id) {
        return SaisieDecisionPapier.afficher(conges.decisionPapier(id));
    }

    /** File commune DG/DGA : le DG se réserve la décision, ou la rend à la file commune. */
    @PostMapping("/conges/{id}/reservation")
    public DemandeDetail reserver(@PathVariable Long id, @RequestBody Reservation r) {
        return detail(conges.reserver(id, r.reserver()));
    }

    /** Le DG revient sur la décision du DGA, avec un motif écrit et sa signature. */
    @PostMapping("/conges/{id}/revision")
    public DemandeDetail reviser(@PathVariable Long id, @Valid @RequestBody SaisieRevision s) {
        signer(s.signature());
        return detail(conges.reviser(id, s.motif(), s.derogation()));
    }

    /** La Direction générale rétablit le congé annulé d'un directeur, motif écrit et signature. */
    @PostMapping("/conges/{id}/retablissement")
    public DemandeDetail retablir(@PathVariable Long id, @Valid @RequestBody SaisieRevision s) {
        signer(s.signature());
        return detail(conges.retablir(id, s.motif(), s.derogation()));
    }

    /** Le responsable propose ou change son remplaçant après coup, tant que personne n'est désigné. */
    @PutMapping("/conges/{id}/remplacant")
    public DemandeDetail proposerRemplacant(@PathVariable Long id, @Valid @RequestBody SaisieRemplacant s) {
        interims.proposer(id, s.remplacantId());
        return detail(conges.consulter(id));
    }

    /** Qui l'agent connecté peut proposer pour le remplacer du {@code du} au {@code au} inclus. */
    @GetMapping("/conges/remplacants")
    public InterimService.Remplacants remplacants(@RequestParam LocalDate du, @RequestParam LocalDate au) {
        return interims.remplacantsPossibles(du, au);
    }

    public record SaisieRemplacant(@NotNull(message = "Choisissez votre remplaçant.") Long remplacantId) {
    }

    public record Reservation(boolean reserver) {
    }

    public record SaisieRevision(@Size(max = 500) String motif, @Size(max = 500) String derogation, String signature) {
    }

    /** Modification par le demandeur, tant qu'aucun supérieur n'a réagi. */
    @PutMapping("/conges/{id}")
    public DemandeDetail modifier(@PathVariable Long id, @Valid @RequestBody SaisieDemande s) {
        return detail(conges.modifier(id, s.versService()));
    }

    /** Correction par la DRH d'une erreur du demandeur, raison obligatoire. */
    @PutMapping("/conges/{id}/correction")
    public DemandeDetail corriger(@PathVariable Long id, @Valid @RequestBody SaisieCorrection c) {
        return detail(conges.corriger(id, new CongeService.Saisie(null, c.typeId(), c.dateDebut(), c.dateFin(), c.motif(),
                null, null), c.raison()));
    }

    public record SaisieCorrection(@NotNull(message = "Le type de congé est obligatoire.") Long typeId,
                                   @NotNull LocalDate dateDebut, @NotNull LocalDate dateFin,
                                   @Size(max = 500) String motif, @Size(max = 500) String raison) {
    }

    /** Suppression par le demandeur, tant qu'aucun supérieur n'a réagi. */
    @DeleteMapping("/conges/{id}")
    public DemandeDetail supprimer(@PathVariable Long id) {
        return detail(conges.supprimer(id));
    }

    @PostMapping("/conges/{id}/annulation")
    public DemandeDetail annuler(@PathVariable Long id, @RequestBody(required = false) Commentaire c) {
        return detail(conges.annuler(id, c == null ? null : c.texte()));
    }

    /** Dépose un justificatif (formulaire signé, certificat) à joindre ensuite à une demande. */
    @PostMapping(path = "/conges/justificatifs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DossierControleur.PieceVue deposerJustificatif(@RequestParam(required = false) Long agentId,
                                                         @RequestPart("fichier") MultipartFile fichier)
            throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return DossierControleur.PieceVue.de(conges.deposerJustificatif(agentId, fichier.getOriginalFilename(),
                    fichier.getContentType(), in));
        }
    }

    @GetMapping("/conges/{id}/justificatif")
    public ResponseEntity<Resource> justificatif(@PathVariable Long id) {
        return DossierControleur.telecharger(conges.justificatif(id));
    }

    @GetMapping("/conges/agents-sans-compte")
    @PreAuthorize("hasAuthority('RH_CONGE_SAISIR_POUR_AUTRUI')")
    public List<AgentCourt> agentsSansCompte() {
        return conges.agentsSansCompte().stream()
                .map(a -> new AgentCourt(a.getId(), a.getMatricule(), a.getNomComplet(), a.getUtilisateurId() != null)).toList();
    }

    public record AgentCourt(Long id, String matricule, String nomComplet, boolean avecCompte) {
    }

    // Soldes ------------------------------------------------------------------------------------

    @GetMapping("/agents/{id}/soldes")
    public List<SoldeService.Solde> soldes(@PathVariable Long id, @RequestParam(required = false) Integer exercice) {
        return soldes.soldes(id, exercice);
    }

    @PutMapping("/agents/{id}/soldes")
    @PreAuthorize("hasAuthority('RH_DOSSIER_MODIFIER')")
    public SoldeService.Solde ajusterSolde(@PathVariable Long id, @Valid @RequestBody SaisieSolde s) {
        return soldes.ajuster(id, s.typeId(), s.exercice(), s.joursAcquis(), s.joursReport(), s.joursPrisHorsSiga(),
                s.observations());
    }

    /** Reprise des soldes de congé annuel des agents en poste avant SIGA (une fois, par la DRH). */
    @GetMapping("/soldes/reprise")
    @PreAuthorize("hasAuthority('RH_DOSSIER_MODIFIER')")
    public List<SoldeService.LigneReprise> reprise(@RequestParam(required = false) Integer exercice) {
        return soldes.reprise(exercice);
    }

    @PutMapping("/soldes/reprise")
    @PreAuthorize("hasAuthority('RH_DOSSIER_MODIFIER')")
    public List<SoldeService.LigneReprise> enregistrerReprise(@Valid @RequestBody SaisieRepriseSoldes s) {
        return soldes.enregistrerReprise(s.exercice(), s.lignes(), s.observations());
    }

    // Paramètres --------------------------------------------------------------------------------

    @GetMapping("/conges/types")
    public List<TypeVue> types() {
        return parametres.types().stream().map(TypeVue::de).toList();
    }

    @PostMapping("/conges/types")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER')")
    public TypeVue creerType(@Valid @RequestBody SaisieType s) {
        return TypeVue.de(parametres.creerType(s.libelle(), s.justificatifRequis(), s.plafondJours(),
                s.plafondParExercice()));
    }

    @PutMapping("/conges/types/{id}")
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER')")
    public TypeVue modifierType(@PathVariable Long id, @Valid @RequestBody SaisieType s) {
        return TypeVue.de(parametres.modifierType(id, s.libelle(), s.joursParExercice(), s.justificatifRequis(), s.actif(),
                s.plafondJours(), s.plafondParExercice()));
    }

    /** Échelle des droits par statut et ancienneté (décret de 2005, art. 110). */
    @GetMapping("/conges/droits")
    public List<DroitVue> droits() {
        return parametres.droits().stream().map(DroitVue::de).toList();
    }

    @PutMapping("/conges/droits")
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER')")
    public DroitVue fixerDroit(@Valid @RequestBody SaisieDroit s) {
        return DroitVue.de(parametres.fixerDroit(s.typeId(), s.statutEmploi(), s.anneesMin(), s.jours()));
    }

    @PutMapping("/conges/droits/{id}")
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER')")
    public DroitVue modifierDroit(@PathVariable Long id, @Valid @RequestBody SaisieDroit s) {
        return DroitVue.de(parametres.modifierDroit(id, s.statutEmploi(), s.anneesMin(), s.jours()));
    }

    @DeleteMapping("/conges/droits/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER') and hasAuthority('RH_DOSSIER_SUPPRIMER')")
    public void retirerDroit(@PathVariable Long id) {
        parametres.retirerDroit(id);
    }

    @GetMapping("/conges/jours-feries")
    public List<FerieVue> feries(@RequestParam(required = false) Integer annee) {
        int a = annee != null ? annee : LocalDate.now(horloge).getYear();
        return parametres.feries(a).stream().map(FerieVue::de).toList();
    }

    @PostMapping("/conges/jours-feries")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER')")
    public FerieVue ajouterFerie(@Valid @RequestBody SaisieFerie s) {
        return FerieVue.de(parametres.ajouterFerie(s.date(), s.libelle()));
    }

    @PutMapping("/conges/jours-feries/{id}")
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER')")
    public FerieVue modifierFerie(@PathVariable Long id, @Valid @RequestBody SaisieFerie s) {
        return FerieVue.de(parametres.modifierFerie(id, s.date(), s.libelle()));
    }

    @DeleteMapping("/conges/jours-feries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER') and hasAuthority('RH_DOSSIER_SUPPRIMER')")
    public void retirerFerie(@PathVariable Long id) {
        parametres.retirerFerie(id);
    }

    @GetMapping("/conges/circuit")
    public List<EtapeVue> circuit() {
        return parametres.circuit().stream().map(EtapeVue::de).toList();
    }

    @PutMapping("/conges/circuit/{id}")
    @PreAuthorize("hasAuthority('RH_CONGE_PARAMETRER')")
    public EtapeVue activerEtape(@PathVariable Long id, @RequestBody Activation a) {
        return EtapeVue.de(parametres.activerEtape(id, a != null && a.actif()));
    }

    // Vues --------------------------------------------------------------------------------------

    public record SaisieDemande(Long agentId, @NotNull(message = "Le type de congé est obligatoire.") Long typeId,
                                @NotNull(message = "La date de début est obligatoire.") LocalDate dateDebut,
                                @NotNull(message = "La date de fin est obligatoire.") LocalDate dateFin,
                                @Size(max = 500) String motif, Long pieceJointeId, String signature,
                                Long remplacantId) {
        CongeService.Saisie versService() {
            return new CongeService.Saisie(agentId, typeId, dateDebut, dateFin, motif, pieceJointeId, remplacantId);
        }
    }

    public record SaisieAvis(@NotNull(message = "Indiquez votre avis.") Avis avis, @Size(max = 500) String commentaire,
                             @Size(max = 500) String derogation, String signature) {
    }

    public record Commentaire(@Size(max = 500) String texte) {
    }

    public record SaisieSolde(@NotNull Long typeId, @NotNull Integer exercice, int joursAcquis, int joursReport,
                              @Size(max = 500) String observations, Integer joursPrisHorsSiga) {
    }

    public record SaisieRepriseSoldes(@NotNull Integer exercice, @NotNull List<SoldeService.SaisieReprise> lignes,
                                      @Size(max = 500) String observations) {
    }

    public record SaisieType(@NotNull @Size(max = 100) String libelle, Integer joursParExercice,
                             boolean justificatifRequis, boolean actif, Integer plafondJours,
                             boolean plafondParExercice) {
    }

    public record SaisieDroit(@NotNull Long typeId, @NotNull StatutEmploi statutEmploi, int anneesMin, int jours) {
    }

    public record DroitVue(Long id, Long typeId, StatutEmploi statutEmploi, int anneesMin, int jours) {
        static DroitVue de(DroitConge d) {
            return new DroitVue(d.getId(), d.getTypeCongeId(), d.getStatutEmploi(), d.getAnneesMin(), d.getJours());
        }
    }

    public record SaisieFerie(@NotNull LocalDate date, @NotNull @Size(max = 100) String libelle) {
    }

    public record Activation(boolean actif) {
    }

    public record TypeVue(Long id, String code, String libelle, boolean decompteSolde, Integer joursParExercice,
                          boolean justificatifRequis, boolean actif, String imputeSur, Integer plafondJours,
                          boolean plafondParExercice) {
        static TypeVue de(TypeConge t) {
            return new TypeVue(t.getId(), t.getCode(), t.getLibelle(), t.isDecompteSolde(), t.getJoursParExercice(),
                    t.isJustificatifRequis(), t.isActif(), t.getImputeSur() == null ? null : t.getImputeSur().getLibelle(),
                    t.getPlafondJours(), t.isPlafondParExercice());
        }
    }

    public record FerieVue(Long id, LocalDate date, String libelle) {
        static FerieVue de(JourFerie j) {
            return new FerieVue(j.getId(), j.getDate(), j.getLibelle());
        }
    }

    public record EtapeVue(Long id, int ordre, String code, String libelle, NatureEtapeCircuit nature,
                           PorteeEtape portee, boolean actif) {
        static EtapeVue de(EtapeCircuitConge e) {
            return new EtapeVue(e.getId(), e.getOrdre(), e.getCode(), e.getLibelle(), e.getNature(), e.getPortee(),
                    e.isActif());
        }
    }

    public record DemandeResume(Long id, Long agentId, String agent, String matricule, String poste, String direction,
                                Long typeId, String type, LocalDate dateDebut, LocalDate dateFin, LocalDate dateReprise,
                                int joursOuvrables, String exercice, StatutConge statut, String etapeEnAttente,
                                boolean pourLeCompte, Instant soumiseLe, CalendrierConges.Chevauchement chevauchement) {
    }

    public record HistoriqueVue(String etapeCode, String etape, NatureHistorique nature, Avis avis, String auteur, Instant date,
                                String commentaire, String signataire, String codeVerification) {
    }

    public record PeriodeCarriere(StatutEmploi statutEmploi, LocalDate debut, LocalDate fin) {
    }

    public record FeuilleVue(DemandeDetail detail, String codeType, StatutEmploi statutEmploi, LocalDate dateEntree,
                             List<PeriodeCarriere> carriere, Anciennete anciennete, List<EtapeVue> etapes) {
    }

    public record DemandeDetail(DemandeResume demande, String motif, String derogation, Long pieceJointeId,
                                String saisiePar, List<HistoriqueVue> historique, SoldeService.Solde solde,
                                CongeService.Actions actions, String reserveePar, String decisionTitre,
                                InterimService.Proposition interim, DecisionPapierService.Vue papier) {
    }

    /** Une ligne de la liste des demandes. */
    private DemandeResume resume(DemandeConge d) {
        Agent a = conges.agent(d);
        return new DemandeResume(d.getId(), a.getId(), a.getNomComplet(), a.getMatricule(), a.getPoste(),
                directions.findById(d.getDirectionId()).map(x -> x.getLibelle()).orElse("—"),
                d.getType().getId(), d.getType().getLibelle(), d.getDateDebut(), d.getDateFin(), d.getDateReprise(), d.getJoursOuvrables(),
                calendrier.libelleExercice(d.getExercice()), d.getStatut(),
                conges.etapeEnAttente(d).map(EtapeCircuitConge::getLibelle).orElse(null), d.isPourLeCompte(),
                d.getSoumiseLe(), conges.repartition(d));
    }

    /** Le détail d'une demande : noms des auteurs, historique et solde de l'agent. */
    private DemandeDetail detail(DemandeConge d) {
        Map<String, String> libelles = new HashMap<>();
        parametres.circuit().forEach(e -> libelles.put(e.getCode(), e.getLibelle()));
        Map<Long, String> noms = new HashMap<>();
        List<Long> ids = new java.util.ArrayList<>(d.getHistorique().stream().map(HistoriqueConge::getAuteurId).toList());
        ids.add(d.getSaisiePar());
        if (d.getReserveePar() != null) {
            ids.add(d.getReserveePar());
        }
        utilisateurs.findAllById(ids).forEach((Utilisateur u) -> noms.put(u.getId(), u.getNomComplet()));
        Agent a = conges.agent(d);
        SoldeService.Solde solde = d.getType().typeSolde() != null ? soldes.calculer(a, d.getType().typeSolde(), d.getExercice()) : null;
        return new DemandeDetail(resume(d), d.getMotif(), d.getDerogation(), d.getPieceJointeId(),
                noms.getOrDefault(d.getSaisiePar(), "—"),
                d.getHistorique().stream().map(h -> new HistoriqueVue(h.getEtapeCode(),
                        h.getEtapeCode() == null ? null : libelles.getOrDefault(h.getEtapeCode(), h.getEtapeCode()),
                        h.getNature(), h.getAvis(), noms.getOrDefault(h.getAuteurId(), "—"), h.getDate(),
                        h.getCommentaire(), h.getSignataire(), h.getCodeVerification())).toList(),
                solde, conges.actions(d), d.getReserveePar() == null ? null : noms.getOrDefault(d.getReserveePar(), "—"),
                d.getDecisionTitre(), interims.proposition(d, a),
                papiers.vue(DecisionPapier.Objet.CONGE, d.getId(), d.getDecisionTitre()));
    }
}
