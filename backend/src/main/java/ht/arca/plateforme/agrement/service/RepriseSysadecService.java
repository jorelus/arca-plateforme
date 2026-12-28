package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.depot.CompagnieDepot;
import ht.arca.plateforme.agrement.depot.EcartSysadecDepot;
import ht.arca.plateforme.agrement.depot.ImportSysadecDepot;
import ht.arca.plateforme.agrement.depot.TypeCompagnieDepot;
import ht.arca.plateforme.agrement.domaine.Compagnie;
import ht.arca.plateforme.agrement.domaine.EcartSysadec;
import ht.arca.plateforme.agrement.domaine.ImportSysadec;
import ht.arca.plateforme.agrement.domaine.StatutCompagnie;
import ht.arca.plateforme.agrement.domaine.TypeCompagnie;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reprise des compagnies depuis SYSADEC (CER-01, section 8.4). Chaque nuit, et à la demande d'un
 * agent, la liste de SYSADEC est comparée au registre. Les nouveautés, les changements (nom,
 * coordonnées, type) et les compagnies disparues deviennent des écarts : rien n'est écrit dans le
 * registre sans l'accord d'un agent habilité, et chaque import comme chaque décision est tracé.
 */
@Service
public class RepriseSysadecService {

    private static final Logger LOG = LoggerFactory.getLogger(RepriseSysadecService.class);
    static final String NOTIF_ECARTS = "ECARTS_SYSADEC";

    private final SourceCompagnies source;
    private final ImportSysadecDepot imports;
    private final EcartSysadecDepot ecarts;
    private final CompagnieDepot compagniesDepot;
    private final TypeCompagnieDepot types;
    private final CompagnieService compagnies;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final JdbcClient jdbc;
    private final Clock horloge;
    private final TransactionTemplate transaction;

    public RepriseSysadecService(SourceCompagnies source, ImportSysadecDepot imports, EcartSysadecDepot ecarts,
                                 CompagnieDepot compagniesDepot, TypeCompagnieDepot types, CompagnieService compagnies,
                                 DroitsService droits, NotificationService notifications, JournalAudit audit,
                                 JdbcClient jdbc, Clock horloge, PlatformTransactionManager tm) {
        this.source = source;
        this.imports = imports;
        this.ecarts = ecarts;
        this.compagniesDepot = compagniesDepot;
        this.types = types;
        this.compagnies = compagnies;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.jdbc = jdbc;
        this.horloge = horloge;
        this.transaction = new TransactionTemplate(tm);
    }

    public record Acceptation(Long typeId, Long rattacherA, Boolean controlee) {
    }

    public record ResultatGroupe(int acceptes, Map<Long, String> refus) {
    }

    // Import ---------------------------------------------------------------------------------

    /** Import de la nuit (2 h 30, heure d'Haïti), sans utilisateur connecté. */
    @Scheduled(cron = "${arca.agrement.sysadec.planification:0 30 2 * * *}", zone = "America/Port-au-Prince")
    public void importNocturne() {
        lancer();
    }

    /**
     * Lit SYSADEC et met à jour les écarts. Un échec (SYSADEC injoignable, réponse illisible) est
     * inscrit dans le lot avec son message, pour la supervision, sans rien changer d'autre.
     */
    public ImportSysadec lancer() {
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        Long lanceur = u == null ? null : u.id();
        ImportSysadec lot = transaction.execute(t -> imports.save(new ImportSysadec(source.description(),
                horloge.instant(), lanceur)));
        try {
            List<CompagnieSysadec> lues = source.lire();
            return transaction.execute(t -> comparer(lot.getId(), lues));
        } catch (RuntimeException e) {
            LOG.warn("Import SYSADEC en échec : {}", e.getMessage());
            return transaction.execute(t -> {
                ImportSysadec l = imports.findById(lot.getId()).orElseThrow();
                l.terminer(ImportSysadec.ECHEC, horloge.instant(), "SYSADEC n'a pas pu être lu : " + e.getMessage());
                audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.CREATION,
                                "Import SYSADEC en échec : " + l.getMessage())
                        .entite("import_sysadec", l.getId()).echec().construire());
                return l;
            });
        }
    }

    /**
     * Compare les compagnies lues dans SYSADEC au registre et enregistre les écarts : nouvelles, changées, disparues.
     */
    private ImportSysadec comparer(Long lotId, List<CompagnieSysadec> lues) {
        ImportSysadec lot = imports.findById(lotId).orElseThrow();
        Instant maintenant = horloge.instant();
        int nouveautes = 0, changements = 0, disparues = 0, crees = 0;
        Set<String> vues = new TreeSet<>();
        for (CompagnieSysadec s : lues) {
            vues.add(s.id());
            Optional<Compagnie> fiche = compagniesDepot.findBySysadecId(s.id());
            EcartSysadec.Nature nature = null;
            Map<String, Object> differences = null;
            if (fiche.isEmpty() || fiche.get().getStatut() == StatutCompagnie.ANNULEE) {
                if (s.active()) {
                    nature = EcartSysadec.Nature.NOUVELLE;
                    differences = new LinkedHashMap<>();
                    String normalise = NormalisationNom.normaliser(s.raisonSociale());
                    Optional<Compagnie> homonyme = compagniesDepot.bloquantLeNom(normalise).stream().findFirst();
                    differences.put("fiche_du_meme_nom", homonyme.map(Compagnie::getId).orElse(null));
                    differences.put("type_reconnu", typeDe(s.type()).map(TypeCompagnie::getCode).orElse(null));
                }
            } else {
                Compagnie c = fiche.get();
                if (!s.active()) {
                    if (c.getStatut() != StatutCompagnie.RETIREE) {
                        nature = EcartSysadec.Nature.DISPARUE;
                        differences = Map.of("motif", "Inactive dans SYSADEC");
                    }
                } else {
                    differences = differences(c, s);
                    if (!differences.isEmpty()) {
                        nature = EcartSysadec.Nature.CHANGEMENT;
                    }
                }
            }
            switch (enregistrer(lotId, s.id(), nature, fiche.map(Compagnie::getId).orElse(null), s.versDonnees(),
                    differences, maintenant)) {
                case CREE -> {
                    crees++;
                    if (nature == EcartSysadec.Nature.NOUVELLE) nouveautes++;
                    else if (nature == EcartSysadec.Nature.CHANGEMENT) changements++;
                    else disparues++;
                }
                case ACTUALISE, AUCUN -> { }
            }
        }
        // Fiches reprises de SYSADEC qui n'y figurent plus.
        for (Compagnie c : compagniesDepot.findAll()) {
            if (c.getSysadecId() != null && !vues.contains(c.getSysadecId())
                    && c.getStatut() != StatutCompagnie.ANNULEE && c.getStatut() != StatutCompagnie.RETIREE) {
                Map<String, Object> donnees = new LinkedHashMap<>();
                donnees.put("raison_sociale", c.getRaisonSociale());
                if (enregistrer(lotId, c.getSysadecId(), EcartSysadec.Nature.DISPARUE, c.getId(), donnees,
                        Map.of("motif", "Absente de SYSADEC"), maintenant) == Suite.CREE) {
                    crees++;
                    disparues++;
                }
            }
        }
        lot.compter(lues.size(), nouveautes, changements, disparues);
        lot.terminer(ImportSysadec.REUSSI, horloge.instant(), null);
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.CREATION,
                        "Import SYSADEC : " + lues.size() + " compagnies lues, " + crees + " écart(s) nouveau(x)")
                .entite("import_sysadec", lot.getId())
                .apres(Map.of("lues", lues.size(), "nouveautes", nouveautes, "changements", changements,
                        "disparues", disparues))
                .construire());
        if (crees > 0) {
            prevenir(crees);
        }
        return lot;
    }

    private enum Suite { CREE, ACTUALISE, AUCUN }

    /** Crée ou actualise l'écart d'une compagnie ; un écart en attente qui n'existe plus est clos. */
    private Suite enregistrer(Long lotId, String sysadecId, EcartSysadec.Nature nature, Long compagnieId,
                              Map<String, Object> donnees, Map<String, Object> differences, Instant le) {
        Optional<EcartSysadec> enAttente = ecarts.findBySysadecIdAndStatut(sysadecId, EcartSysadec.Statut.EN_ATTENTE);
        if (nature == null) {
            enAttente.ifPresent(e -> e.traiter(EcartSysadec.Statut.DEPASSE, "Plus d'écart avec SYSADEC", le, null));
            return Suite.AUCUN;
        }
        if (enAttente.isPresent()) {
            enAttente.get().actualiser(lotId, nature, compagnieId, donnees, differences, le);
            return Suite.ACTUALISE;
        }
        // Un écart déjà rejeté avec les mêmes données ne revient pas chaque nuit.
        boolean dejaRejete = jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM agrement.ecart_sysadec WHERE sysadec_id = ? AND statut = 'REJETE'
                          AND nature = ? AND donnees = ?::jsonb)""")
                .params(sysadecId, nature.name(), json(donnees)).query(Boolean.class).single();
        if (dejaRejete) {
            return Suite.AUCUN;
        }
        ecarts.save(new EcartSysadec(lotId, sysadecId, nature, compagnieId, donnees, differences, le));
        return Suite.CREE;
    }

    /** Champs qui diffèrent entre la fiche du registre et SYSADEC. */
    private Map<String, Object> differences(Compagnie c, CompagnieSysadec s) {
        Map<String, Object> d = new LinkedHashMap<>();
        comparer(d, "raison_sociale", c.getRaisonSociale(), s.raisonSociale());
        comparer(d, "sigle", c.getSigle(), s.sigle());
        comparer(d, "identifiant_legal", c.getIdentifiantLegal(), s.identifiantLegal());
        comparer(d, "adresse", c.getAdresse(), s.adresse());
        comparer(d, "telephone", c.getTelephone(), s.telephone());
        comparer(d, "courriel", c.getCourriel(), s.courriel());
        typeDe(s.type()).filter(t -> !t.getId().equals(c.getType().getId()))
                .ifPresent(t -> d.put("type", Map.of("registre", c.getType().getCode(), "sysadec", t.getCode())));
        return d;
    }

    /** Note l'écart d'un champ, espaces mis à part ; une valeur absente de SYSADEC n'en est pas un. */
    private static void comparer(Map<String, Object> d, String champ, String registre, String sysadec) {
        String a = registre == null ? null : registre.trim().replaceAll("\\s+", " ");
        String b = sysadec == null ? null : sysadec.trim().replaceAll("\\s+", " ");
        if (b != null && !Objects.equals(a, b)) {
            Map<String, Object> v = new HashMap<>();
            v.put("registre", a);
            v.put("sysadec", b);
            d.put(champ, v);
        }
    }

    /** Reconnaît le type de compagnie donné par SYSADEC (code ou libellé). */
    Optional<TypeCompagnie> typeDe(String type) {
        if (type == null || type.isBlank()) {
            return Optional.empty();
        }
        Optional<TypeCompagnie> exact = types.trouverParCode(type.trim().replace(' ', '_'));
        if (exact.isPresent()) {
            return exact;
        }
        String n = NormalisationNom.normaliser(type);
        String code = n.contains("REASSUR") ? "REASSUREUR" : n.contains("COURT") ? "COURTIER"
                : n.contains("AGENT") ? "AGENT_GENERAL" : n.contains("ASSUR") ? "ASSUREUR" : null;
        return code == null ? Optional.empty() : types.trouverParCode(code);
    }

    /** Prévient les agents qui gèrent déjà des compagnies (leur direction est connue par le registre). */
    private void prevenir(int nombre) {
        Set<Long> destinataires = new TreeSet<>();
        jdbc.sql("SELECT DISTINCT direction_id FROM agrement.compagnie").query(Long.class).list()
                .forEach(d -> destinataires.addAll(droits.titulaires(PermissionsAgrement.COMPAGNIE_GERER, d)));
        notifications.notifierTous(destinataires, Module.AGREMENT, NOTIF_ECARTS, "Écarts avec SYSADEC",
                nombre + " écart(s) entre SYSADEC et le registre sont à examiner.", "/agrement/sysadec");
    }

    // Écarts ---------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<EcartSysadec> ecarts(EcartSysadec.Statut statut, Pageable page) {
        return ecarts.findByStatutOrderByNatureAscDetecteLeDesc(statut == null ? EcartSysadec.Statut.EN_ATTENTE : statut,
                page);
    }

    @Transactional(readOnly = true)
    public List<ImportSysadec> derniersImports() {
        return imports.findTop20ByOrderByDebutDesc();
    }

    public String source() {
        return source.description();
    }

    /**
     * Accepte un écart. NOUVELLE : crée la fiche (sans décision : l'approbation est antérieure à la
     * plateforme), ou la rattache à une fiche existante du même nom. CHANGEMENT : applique les données
     * de SYSADEC à la fiche, avec les contrôles de doublon. DISPARUE : pris en compte ; un retrait
     * d'agrément s'enregistre à part, avec sa décision.
     */
    @Transactional
    public EcartSysadec accepter(Long id, Acceptation a, Integer version) {
        EcartSysadec e = enAttente(id, version);
        Map<String, Object> d = e.getDonnees();
        Long compagnieId = e.getCompagnieId();
        switch (e.getNature()) {
            case NOUVELLE -> {
                if (a != null && a.rattacherA() != null) {
                    Compagnie c = compagnies.geree(a.rattacherA());
                    if (c.getSysadecId() != null) {
                        throw new ErreurMetier("DEJA_RATTACHEE", "Cette fiche est déjà rattachée à SYSADEC.");
                    }
                    c.setSysadecId(e.getSysadecId());
                    compagnieId = c.getId();
                    audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                                    "Fiche « " + c.getRaisonSociale() + " » rattachée à SYSADEC (" + e.getSysadecId() + ")")
                            .entite("compagnie", c.getId()).apres(Map.of("sysadec_id", e.getSysadecId())).construire());
                } else {
                    Long typeId = a != null && a.typeId() != null ? a.typeId()
                            : typeDe((String) d.get("type")).map(TypeCompagnie::getId).orElseThrow(() -> new ErreurMetier(
                                    "TYPE_A_CHOISIR", "SYSADEC ne donne pas de type reconnu : choisissez-le."));
                    compagnieId = compagnies.creerSansDecision(saisie(d, typeId), e.getSysadecId(),
                            a == null || a.controlee() == null || a.controlee()).getId();
                }
            }
            case CHANGEMENT -> {
                Compagnie c = compagnies.geree(compagnieId);
                Long typeId = typeDe((String) d.get("type")).map(TypeCompagnie::getId).orElse(c.getType().getId());
                Compagnie apres = compagnies.modifier(c.getId(), fusion(c, d, typeId), null);
                compagnieId = apres.getId();
            }
            case DISPARUE -> compagnies.geree(compagnieId);
        }
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        e.traiter(EcartSysadec.Statut.ACCEPTE, null, horloge.instant(), u == null ? null : u.id());
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                        "Écart SYSADEC accepté (" + e.getNature() + ", " + e.getSysadecId() + ")")
                .entite("ecart_sysadec", e.getId()).apres(Map.of("compagnie_id", String.valueOf(compagnieId)))
                .construire());
        return e;
    }

    /** Rejette un écart, avec un motif : la fiche du registre ne change pas. */
    @Transactional
    public EcartSysadec rejeter(Long id, String motif, Integer version) {
        EcartSysadec e = enAttente(id, version);
        String m = ParametrageService.obligatoire(motif, "Le motif");
        if (e.getCompagnieId() != null) {
            compagnies.geree(e.getCompagnieId());
        }
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        e.traiter(EcartSysadec.Statut.REJETE, m, horloge.instant(), u == null ? null : u.id());
        audit.enregistrer(EvenementAudit.de(Module.AGREMENT, ActionAudit.MODIFICATION,
                        "Écart SYSADEC rejeté (" + e.getNature() + ", " + e.getSysadecId() + ") : " + m)
                .entite("ecart_sysadec", e.getId()).construire());
        return e;
    }

    /**
     * Reprise initiale : accepte en une fois les nouveautés choisies. Les fiches créées restent
     * « à contrôler » une par une ; celles qui posent problème (doublon, type inconnu) sont listées.
     */
    public ResultatGroupe accepterNouveautes(List<Long> ids) {
        int acceptes = 0;
        Map<Long, String> refus = new LinkedHashMap<>();
        for (Long id : ids) {
            try {
                transaction.executeWithoutResult(t -> {
                    EcartSysadec e = ecarts.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Écart introuvable."));
                    if (e.getNature() != EcartSysadec.Nature.NOUVELLE) {
                        throw new ErreurMetier("NATURE", "Seules les nouveautés s'acceptent en groupe.");
                    }
                    accepter(id, new Acceptation(null, null, false), null);
                });
                acceptes++;
            } catch (ErreurMetier ex) {
                refus.put(id, ex.getMessage());
            } catch (org.springframework.dao.DataIntegrityViolationException ex) {
                refus.put(id, "Contredit une règle du registre (doublon).");
            }
        }
        return new ResultatGroupe(acceptes, refus);
    }

    /** L'écart demandé, s'il attend encore une décision. */
    private EcartSysadec enAttente(Long id, Integer version) {
        EcartSysadec e = ecarts.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Écart introuvable."));
        ParametrageService.verifierVersion(EcartSysadec.class, e.getVersion(), version);
        if (e.getStatut() != EcartSysadec.Statut.EN_ATTENTE) {
            throw new ErreurMetier("DEJA_TRAITE", "Cet écart a déjà été traité.");
        }
        return e;
    }

    private static CompagnieService.Saisie saisie(Map<String, Object> d, Long typeId) {
        return new CompagnieService.Saisie((String) d.get("raison_sociale"), (String) d.get("sigle"), typeId,
                (String) d.get("identifiant_legal"), (String) d.get("adresse"), (String) d.get("telephone"),
                (String) d.get("courriel"), null, null);
    }

    /** Données de SYSADEC appliquées à la fiche ; un champ vide dans SYSADEC ne vide pas la fiche. */
    private static CompagnieService.Saisie fusion(Compagnie c, Map<String, Object> d, Long typeId) {
        return new CompagnieService.Saisie(ou(d.get("raison_sociale"), c.getRaisonSociale()), ou(d.get("sigle"), c.getSigle()),
                typeId, ou(d.get("identifiant_legal"), c.getIdentifiantLegal()), ou(d.get("adresse"), c.getAdresse()),
                ou(d.get("telephone"), c.getTelephone()), ou(d.get("courriel"), c.getCourriel()), c.getRepresentant(), null);
    }

    private static String ou(Object sysadec, String registre) {
        return sysadec instanceof String s && !s.isBlank() ? s : registre;
    }

    private static String json(Map<String, Object> m) {
        return tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(m);
    }
}
