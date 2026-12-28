package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.depot.CompagnieDepot;
import ht.arca.plateforme.agrement.depot.DecisionAgrementDepot;
import ht.arca.plateforme.agrement.depot.TypeCompagnieDepot;
import ht.arca.plateforme.agrement.domaine.Compagnie;
import ht.arca.plateforme.agrement.domaine.DecisionAgrement;
import ht.arca.plateforme.agrement.domaine.NatureDecision;
import ht.arca.plateforme.agrement.domaine.StatutCompagnie;
import ht.arca.plateforme.agrement.domaine.TypeCompagnie;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registre des compagnies (CER-03, section 4.4). La plateforme n'instruit pas les dossiers :
 * l'agent enregistre une approbation déjà décidée, avec sa référence et sa date, puis les
 * décisions suivantes (suspension, levée, retrait). Deux fiches ne portent jamais le même nom
 * normalisé ni le même identifiant légal (RG-08) ; une fiche suspendue ou retirée garde son nom
 * (D-26), seule une fiche annulée pour erreur de saisie le libère.
 */
@Service
public class CompagnieService {

    private final CompagnieDepot compagnies;
    private final DecisionAgrementDepot decisions;
    private final TypeCompagnieDepot types;
    private final CloisonnementService cloisonnement;
    private final OrganigrammeService organigramme;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final List<ObservateurDecision> observateurs;
    private final List<GardeAnnulationFiche> gardes;

    public CompagnieService(CompagnieDepot compagnies, DecisionAgrementDepot decisions, TypeCompagnieDepot types,
                            CloisonnementService cloisonnement, OrganigrammeService organigramme, DroitsService droits,
                            JournalAudit audit, List<ObservateurDecision> observateurs,
                            List<GardeAnnulationFiche> gardes) {
        this.compagnies = compagnies;
        this.decisions = decisions;
        this.types = types;
        this.cloisonnement = cloisonnement;
        this.organigramme = organigramme;
        this.droits = droits;
        this.audit = audit;
        this.observateurs = observateurs;
        this.gardes = gardes;
    }

    public record Saisie(String raisonSociale, String sigle, Long typeId, String identifiantLegal, String adresse,
                         String telephone, String courriel, String representant, Long directionId) {
    }

    public record SaisieDecision(NatureDecision nature, String reference, LocalDate dateDecision, String observations) {
    }

    /** Fiche déjà enregistrée sous le même nom ou le même identifiant (réponse 409). */
    public record Doublon(Long id, String raisonSociale, String typeLibelle, StatutCompagnie statut, String motif) {
    }

    // Consultation ---------------------------------------------------------------------------

    /** Recherche de compagnies par nom normalisé, limitée aux entités que l'agent connecté peut consulter. */
    @Transactional(readOnly = true)
    public Page<Compagnie> rechercher(String texte, Long typeId, StatutCompagnie statut, Boolean aControler,
                                      Pageable page) {
        Perimetre p = perimetreLecture();
        if (p.estVide()) {
            return Page.empty(page);
        }
        String t = texte == null || texte.isBlank() ? null : NormalisationNom.normaliser(texte);
        if (t != null && t.isEmpty()) {
            t = null;
        }
        return compagnies.rechercher(p.touteLArca(), p.touteLArca() ? Set.of(-1L) : p.directions(), t, typeId, statut,
                aControler, page);
    }

    /** Ouvre une fiche : consultation tracée au journal d'audit (D-16, SOC-11). */
    @Transactional
    public Compagnie consulter(Long id) {
        Compagnie c = lisible(id);
        audit.tracerConsultation(Module.AGREMENT, "compagnie", c.getId(),
                "Consultation de la fiche « " + c.getRaisonSociale() + " »");
        return c;
    }

    /** Fiche lisible par l'agent (registre ou gestion), sans trace : pour les contrôles internes. */
    @Transactional(readOnly = true)
    public Compagnie lisible(Long id) {
        Compagnie c = compagnies.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Compagnie introuvable."));
        if (!perimetreLecture().couvre(c.getDirectionId())) {
            throw ErreurMetier.introuvable("Compagnie introuvable.");
        }
        return c;
    }

    /** Fiche que l'agent peut modifier ; « introuvable » hors de son périmètre. */
    @Transactional(readOnly = true)
    public Compagnie geree(Long id) {
        Compagnie c = compagnies.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Compagnie introuvable."));
        cloisonnement.exigerAcces(PermissionsAgrement.COMPAGNIE_GERER, c.getDirectionId());
        return c;
    }

    @Transactional(readOnly = true)
    public List<DecisionAgrement> decisions(Long compagnieId) {
        return decisions.findByCompagnieIdOrderByDateDecisionDescIdDesc(compagnieId);
    }

    /**
     * Approbation en vigueur : la dernière approbation, s'il n'y a pas eu de retrait depuis.
     * C'est elle qui permet de générer un certificat (RG-09).
     */
    @Transactional(readOnly = true)
    public Optional<DecisionAgrement> approbationEnVigueur(Long compagnieId) {
        for (DecisionAgrement d : decisions(compagnieId)) {
            if (d.getNature() == NatureDecision.RETRAIT) {
                return Optional.empty();
            }
            if (d.getNature() == NatureDecision.APPROBATION) {
                return Optional.of(d);
            }
        }
        return Optional.empty();
    }

    // Enregistrement -------------------------------------------------------------------------

    /** Enregistre une compagnie approuvée, avec la décision d'approbation (CER-03, RG-09). */
    @Transactional
    public Compagnie creer(Saisie s, SaisieDecision approbation) {
        if (approbation == null || approbation.nature() != NatureDecision.APPROBATION) {
            throw new ErreurMetier("DECISION_OBLIGATOIRE",
                    "Indiquez la référence et la date de la décision d'approbation.");
        }
        verifierDecision(approbation);
        Compagnie c = nouvelleFiche(s, directionDeLaFiche(s.directionId()));
        compagnies.saveAndFlush(c);
        DecisionAgrement d = decisions.save(new DecisionAgrement(c.getId(), NatureDecision.APPROBATION,
                approbation.reference().trim(), approbation.dateDecision(),
                ParametrageService.nettoyer(approbation.observations())));
        Map<String, Object> apres = instantane(c);
        apres.put("decision_reference", d.getReference());
        apres.put("decision_date", String.valueOf(d.getDateDecision()));
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.CREATION,
                        "Enregistrement de la compagnie agréée « " + c.getRaisonSociale() + " »")
                .entite("compagnie", c.getId()).apres(apres).construire());
        return c;
    }

    /**
     * Crée une fiche sans décision : réservé à la reprise des compagnies en activité depuis
     * SYSADEC, dont l'approbation est antérieure à la plateforme.
     */
    @Transactional
    public Compagnie creerSansDecision(Saisie s, String sysadecId, boolean controlee) {
        Compagnie c = nouvelleFiche(s, directionDeLaFiche(s.directionId()));
        c.setSysadecId(sysadecId);
        c.setFicheControlee(controlee);
        compagnies.saveAndFlush(c);
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.CREATION,
                        "Reprise de la compagnie « " + c.getRaisonSociale() + " » depuis SYSADEC")
                .entite("compagnie", c.getId()).apres(instantane(c)).construire());
        return c;
    }

    /** Modifie une fiche, sauf si elle est annulée ; les doublons de nom sont vérifiés de nouveau. */
    @Transactional
    public Compagnie modifier(Long id, Saisie s, Integer version) {
        Compagnie c = geree(id);
        ParametrageService.verifierVersion(Compagnie.class, c.getVersion(), version);
        if (c.getStatut() == StatutCompagnie.ANNULEE) {
            throw new ErreurMetier("FICHE_ANNULEE", "Cette fiche est annulée : elle ne se modifie plus.");
        }
        Map<String, Object> avant = instantane(c);
        remplir(c, s);
        verifierDoublons(c);
        if (s.directionId() != null && !s.directionId().equals(c.getDirectionId())) {
            c.setDirectionId(directionDeLaFiche(s.directionId()));
        }
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                        "Modification de la fiche « " + c.getRaisonSociale() + " »")
                .entite("compagnie", c.getId()).avant(avant).apres(instantane(c)).construire());
        return c;
    }

    /** Fiche reprise de SYSADEC contrôlée par l'agent (doublons vérifiés, fiche complétée). */
    @Transactional
    public Compagnie marquerControlee(Long id, Integer version) {
        Compagnie c = geree(id);
        ParametrageService.verifierVersion(Compagnie.class, c.getVersion(), version);
        if (!c.isFicheControlee()) {
            c.setFicheControlee(true);
            audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                            "Fiche « " + c.getRaisonSociale() + " » contrôlée après reprise")
                    .entite("compagnie", c.getId()).apres(Map.of("fiche_controlee", true)).construire());
        }
        return c;
    }

    /**
     * Annule une fiche saisie par erreur (motif obligatoire) : elle reste au registre, mais son
     * nom redevient disponible. Impossible si un certificat a été délivré (voir les observateurs).
     */
    @Transactional
    public Compagnie annulerFiche(Long id, String motif, Integer version) {
        Compagnie c = geree(id);
        ParametrageService.verifierVersion(Compagnie.class, c.getVersion(), version);
        String m = ParametrageService.obligatoire(motif, "Le motif");
        if (c.getStatut() == StatutCompagnie.ANNULEE) {
            throw new ErreurMetier("DEJA_ANNULEE", "Cette fiche est déjà annulée.");
        }
        gardes.forEach(g -> g.verifierAnnulationFiche(c));
        Map<String, Object> avant = instantane(c);
        c.setStatut(StatutCompagnie.ANNULEE);
        c.setMotifAnnulation(m);
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.ANNULATION,
                        "Annulation de la fiche « " + c.getRaisonSociale() + " » : " + m)
                .entite("compagnie", c.getId()).avant(avant).apres(instantane(c)).construire());
        return c;
    }

    /**
     * Enregistre une décision de l'administration (D-26, B.12) :
     * approbation (première ou nouvel agrément après retrait), suspension, levée, retrait.
     */
    @Transactional
    public DecisionAgrement enregistrerDecision(Long compagnieId, SaisieDecision s) {
        Compagnie c = geree(compagnieId);
        if (s.nature() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "La nature de la décision est obligatoire.");
        }
        verifierDecision(s);
        StatutCompagnie avant = c.getStatut();
        StatutCompagnie apres = switch (s.nature()) {
            case APPROBATION -> {
                if (avant == StatutCompagnie.ANNULEE) {
                    throw new ErreurMetier("FICHE_ANNULEE", "Cette fiche est annulée.");
                }
                if (avant == StatutCompagnie.SUSPENDUE) {
                    throw new ErreurMetier("TRANSITION_IMPOSSIBLE",
                            "La compagnie est suspendue : enregistrez la levée de la suspension.");
                }
                if (approbationEnVigueur(c.getId()).isPresent()) {
                    throw new ErreurMetier("DEJA_AGREEE", "Cette compagnie a déjà une approbation en vigueur.");
                }
                yield StatutCompagnie.AGREEE;
            }
            case SUSPENSION -> exiger(avant, StatutCompagnie.SUSPENDUE, "Seule une compagnie agréée peut être suspendue.",
                    StatutCompagnie.AGREEE);
            case LEVEE_SUSPENSION -> exiger(avant, StatutCompagnie.AGREEE, "La compagnie n'est pas suspendue.",
                    StatutCompagnie.SUSPENDUE);
            case RETRAIT -> exiger(avant, StatutCompagnie.RETIREE, "Seule une compagnie agréée ou suspendue peut perdre son agrément.",
                    StatutCompagnie.AGREEE, StatutCompagnie.SUSPENDUE);
        };
        DecisionAgrement d = decisions.save(new DecisionAgrement(c.getId(), s.nature(), s.reference().trim(),
                s.dateDecision(), ParametrageService.nettoyer(s.observations())));
        c.setStatut(apres);
        observateurs.forEach(o -> o.decisionEnregistree(c, d));
        Map<String, Object> valeurs = new LinkedHashMap<>();
        valeurs.put("nature", d.getNature().name());
        valeurs.put("reference", d.getReference());
        valeurs.put("date_decision", String.valueOf(d.getDateDecision()));
        valeurs.put("statut", apres.name());
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                        libelle(d.getNature()) + " de « " + c.getRaisonSociale() + " » (décision " + d.getReference() + ")")
                .entite("compagnie", c.getId()).avant(Map.of("statut", avant.name())).apres(valeurs).construire());
        return d;
    }

    // Règles ----------------------------------------------------------------------------------

    /** Prépare une fiche, après contrôle du type et des doublons, sans l'enregistrer. */
    private Compagnie nouvelleFiche(Saisie s, Long directionId) {
        TypeCompagnie type = type(s.typeId());
        String raison = raisonSociale(s.raisonSociale());
        Compagnie c = new Compagnie(raison, nomNormalise(raison), type, directionId);
        remplir(c, s);
        verifierDoublons(c);
        return c;
    }

    /** Reporte la saisie sur la fiche ; le nom normalisé suit la raison sociale. */
    private void remplir(Compagnie c, Saisie s) {
        String raison = raisonSociale(s.raisonSociale());
        c.setRaisonSociale(raison, nomNormalise(raison));
        c.setSigle(ParametrageService.nettoyer(s.sigle()));
        if (!c.getType().getId().equals(s.typeId())) {
            c.setType(type(s.typeId()));
        }
        c.setIdentifiantLegal(ParametrageService.nettoyer(s.identifiantLegal()));
        c.setAdresse(ParametrageService.nettoyer(s.adresse()));
        c.setTelephone(ParametrageService.nettoyer(s.telephone()));
        c.setCourriel(ParametrageService.nettoyer(s.courriel()));
        c.setRepresentant(ParametrageService.nettoyer(s.representant()));
    }

    /** RG-08 : ni le même nom normalisé, ni le même identifiant légal qu'une autre fiche. */
    private void verifierDoublons(Compagnie c) {
        List<Doublon> doublons = new ArrayList<>();
        compagnies.bloquantLeNom(c.getNomNormalise()).stream()
                .filter(autre -> !autre.getId().equals(c.getId()))
                .forEach(autre -> doublons.add(doublon(autre, "MEME_NOM")));
        if (c.getIdentifiantLegal() != null) {
            compagnies.bloquantLIdentifiant(c.getIdentifiantLegal()).stream()
                    .filter(autre -> !autre.getId().equals(c.getId()))
                    .forEach(autre -> doublons.add(doublon(autre, "MEME_IDENTIFIANT")));
        }
        if (!doublons.isEmpty()) {
            throw new ErreurMetier("DOUBLON", doublons.getFirst().motif().equals("MEME_NOM")
                    ? "Une compagnie porte déjà ce nom (« " + doublons.getFirst().raisonSociale() + " »)."
                    : "Une compagnie porte déjà cet identifiant légal (« " + doublons.getFirst().raisonSociale() + " »).",
                    HttpStatus.CONFLICT).avec("doublons", doublons);
        }
    }

    private static Doublon doublon(Compagnie c, String motif) {
        return new Doublon(c.getId(), c.getRaisonSociale(), c.getType().getLibelle(), c.getStatut(), motif);
    }

    /** Renvoie le statut suivant si le statut actuel le permet, sinon refuse avec le message donné. */
    private StatutCompagnie exiger(StatutCompagnie actuel, StatutCompagnie suivant, String message,
                                   StatutCompagnie... permis) {
        for (StatutCompagnie p : permis) {
            if (p == actuel) {
                return suivant;
            }
        }
        throw new ErreurMetier("TRANSITION_IMPOSSIBLE", message);
    }

    /** Contrôle une décision : référence présente, date présente et pas dans le futur. */
    private void verifierDecision(SaisieDecision s) {
        ParametrageService.obligatoire(s.reference(), "La référence de la décision");
        if (s.reference().trim().length() > 100) {
            throw new ErreurMetier("REFERENCE_TROP_LONGUE", "La référence fait 100 caractères au plus.");
        }
        if (s.dateDecision() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "La date de la décision est obligatoire.");
        }
        if (s.dateDecision().isAfter(droits.aujourdhui())) {
            throw new ErreurMetier("DATE_FUTURE", "La date de la décision ne peut pas être dans le futur.");
        }
    }

    /**
     * Direction en charge de la fiche : celle choisie, sinon la direction (ou l'unité) de
     * l'agent. Elle doit être dans le périmètre de gestion de l'agent (RG-05).
     */
    private Long directionDeLaFiche(Long choisie) {
        Perimetre p = cloisonnement.perimetre(PermissionsAgrement.COMPAGNIE_GERER);
        if (choisie != null) {
            if (!p.couvre(choisie)) {
                throw ErreurMetier.interdit("Vous ne pouvez pas rattacher une compagnie à cette direction.");
            }
            return choisie;
        }
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        if (u != null && u.directionId() != null) {
            Optional<Long> rang = organigramme.entiteDeRangDirection(u.directionId()).map(Direction::getId);
            if (rang.isPresent() && p.couvre(rang.get())) {
                return rang.get();
            }
            if (p.couvre(u.directionId())) {
                return u.directionId();
            }
        }
        if (!p.touteLArca() && p.directions().size() == 1) {
            return p.directions().iterator().next();
        }
        throw new ErreurMetier("DIRECTION_A_CHOISIR", "Choisissez la direction en charge de cette compagnie.");
    }

    /** Entités visibles : consulter le registre ou gérer les compagnies suffit à lire. */
    private Perimetre perimetreLecture() {
        Perimetre lire = cloisonnement.perimetre(PermissionsAgrement.REGISTRE_CONSULTER);
        Perimetre gerer = cloisonnement.perimetre(PermissionsAgrement.COMPAGNIE_GERER);
        if (lire.touteLArca() || gerer.touteLArca()) {
            return Perimetre.TOUTE_L_ARCA;
        }
        Set<Long> d = new java.util.HashSet<>(lire.directions());
        d.addAll(gerer.directions());
        return d.isEmpty() ? Perimetre.VIDE : new Perimetre(false, Set.copyOf(d));
    }

    /** Le type de compagnie choisi, s'il est encore utilisé. */
    private TypeCompagnie type(Long typeId) {
        if (typeId == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Le type de compagnie est obligatoire.");
        }
        TypeCompagnie t = types.findById(typeId).orElseThrow(() -> ErreurMetier.introuvable("Type de compagnie introuvable."));
        if (!t.isActif()) {
            throw new ErreurMetier("TYPE_INACTIF", "Le type « " + t.getLibelle() + " » n'est plus utilisé.");
        }
        return t;
    }

    /** Raison sociale nettoyée : obligatoire, 200 caractères au plus, espaces réduits. */
    private static String raisonSociale(String s) {
        String r = ParametrageService.obligatoire(s, "La raison sociale");
        if (r.length() > 200) {
            throw new ErreurMetier("RAISON_SOCIALE_TROP_LONGUE", "La raison sociale fait 200 caractères au plus.");
        }
        return r.replaceAll("\\s+", " ");
    }

    /** Nom normalisé, qui sert à trouver les doublons ; il ne peut pas être vide. */
    private static String nomNormalise(String raison) {
        String n = NormalisationNom.normaliser(raison);
        if (n.isEmpty()) {
            throw new ErreurMetier("RAISON_SOCIALE_INVALIDE", "La raison sociale doit contenir des lettres ou des chiffres.");
        }
        return n;
    }

    /** Libellé de la décision. */
    private static String libelle(NatureDecision n) {
        return switch (n) {
            case APPROBATION -> "Approbation";
            case SUSPENSION -> "Suspension de l'agrément";
            case LEVEE_SUSPENSION -> "Levée de la suspension";
            case RETRAIT -> "Retrait de l'agrément";
        };
    }

    /** État de la fiche gardé dans le journal d'audit. */
    static Map<String, Object> instantane(Compagnie c) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("raison_sociale", c.getRaisonSociale());
        v.put("nom_normalise", c.getNomNormalise());
        v.put("sigle", c.getSigle());
        v.put("type", c.getType().getCode());
        v.put("identifiant_legal", c.getIdentifiantLegal());
        v.put("adresse", c.getAdresse());
        v.put("telephone", c.getTelephone());
        v.put("courriel", c.getCourriel());
        v.put("representant", c.getRepresentant());
        v.put("statut", c.getStatut().name());
        v.put("direction_id", c.getDirectionId());
        return v;
    }
}
