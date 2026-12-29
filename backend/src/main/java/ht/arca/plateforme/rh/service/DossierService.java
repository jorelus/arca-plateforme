package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.BanqueDepot;
import ht.arca.plateforme.rh.depot.CommuneDepot;
import ht.arca.plateforme.rh.depot.PeriodeServiceDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.Banque;
import ht.arca.plateforme.rh.domaine.EtatCivil;
import ht.arca.plateforme.rh.domaine.ModePaiement;
import ht.arca.plateforme.rh.domaine.NiveauEtude;
import ht.arca.plateforme.rh.domaine.PeriodeService;
import ht.arca.plateforme.rh.domaine.Prime;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.CompteService;
import ht.arca.plateforme.socle.service.Permissions;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dossiers du personnel (RH-01, RH-04, RH-05, RG-20).
 *
 * <p>Un dossier n'est visible que par l'agent lui-même (son compte y est relié) et par les
 * gestionnaires RH dont la portée couvre l'entité d'affectation de l'agent. Hors de vue, il est
 * « introuvable » (RG-05). Chaque consultation par une autre personne que l'agent est inscrite au
 * journal d'audit (SOC-11). Le journal ne garde pas les données personnelles elles-mêmes : il note
 * quels champs ont changé.
 */
@Service
public class DossierService {

    private static final int RESULTATS_MAX = 100;
    private static final Pattern MATRICULE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9./-]{0,29}");
    /** Une adresse de courriel : nom@domaine.ext, sans espace. */
    private static final Pattern COURRIEL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    /** Téléphone : indicatif du pays (+509, +1…) puis le numéro ; espaces et tirets tolérés. */
    private static final Pattern TELEPHONE = Pattern.compile("\\+\\d{1,4} ?\\d[\\d -]{4,18}\\d");
    /** NIF : dix chiffres écrits 000-000-000-0 ; saisis sans tirets, ils sont remis en forme. */
    private static final Pattern NIF_SAISI = Pattern.compile("[\\d -]+");
    /** Numéro de compte : chiffres et lettres, tirets et espaces tolérés. */
    private static final Pattern NUMERO_COMPTE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 -]{2,33}");

    /** Numéro d'une carte de débit, sans ses espaces. */
    private static final Pattern NUMERO_CARTE = Pattern.compile("\\d{12,19}");
    /** Au-delà, c'est une faute de frappe : un milliard de gourdes. */
    static final BigDecimal MONTANT_MAX = new BigDecimal("1000000000");
    private static final int PRIMES_MAX = 20;

    private final AgentDepot agents;
    private final PeriodeServiceDepot periodes;
    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;
    private final CommuneDepot communes;
    private final BanqueDepot banques;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final Clock horloge;

    private final CompteService comptes;

    public DossierService(AgentDepot agents, PeriodeServiceDepot periodes, DirectionDepot directions,
                          UtilisateurDepot utilisateurs, CommuneDepot communes, BanqueDepot banques,
                          CloisonnementService cloisonnement, JournalAudit audit, Clock horloge, CompteService comptes) {
        this.comptes = comptes;
        this.communes = communes;
        this.banques = banques;
        this.agents = agents;
        this.periodes = periodes;
        this.directions = directions;
        this.utilisateurs = utilisateurs;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** Données saisies d'un dossier. */
    public record Saisie(String matricule, String nom, String prenom, String sexe, LocalDate dateNaissance,
                         String lieuNaissance, String nif, String ninu, String telephone, String courriel,
                         String adresse, String personneAPrevenir, String telephoneUrgence, String poste,
                         Long directionId, StatutEmploi statutEmploi, LocalDate dateEntree, NiveauEtude niveauEtude,
                         String diplome, Integer congeAnnuelContrat, EtatCivil etatCivil, Long communeNaissanceId,
                         String banqueCode, String numeroCompte, LocalDate dateContrat, LocalDate dateFinContrat,
                         BigDecimal salaireMensuel, List<Prime> primes, String carteNumero, String carteBanqueCode,
                         BigDecimal carteMontant, ModePaiement modePaiement) {
    }

    public record SaisiePeriode(StatutEmploi statutEmploi, LocalDate dateDebut, LocalDate dateFin, String poste,
                                Long directionId, String acte, String observations) {
    }

    /** Un dossier et ce qui l'accompagne à l'écran. */
    public record Dossier(Agent agent, List<PeriodeService> periodes, Anciennete anciennete, boolean modifiable) {
    }

    // Création et mise à jour -------------------------------------------------------------------

    /** Crée le dossier d'un agent ; son matricule est attribué à ce moment et ne change plus ensuite. */
    @Transactional
    public Agent creer(Saisie s) {
        valider(s, null);
        exigerGestion(s.directionId());
        Agent a = new Agent(matriculeDeCreation(s), s.nom().trim(), s.prenom().trim(), s.directionId(),
                s.statutEmploi(), s.dateEntree());
        appliquer(a, s);
        agents.save(a);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION,
                        "Création du dossier de l'agent " + a.getMatricule())
                .entite("agent", a.getId())
                .apres(Map.of("matricule", a.getMatricule(), "direction_id", a.getDirectionId(),
                        "statut_emploi", a.getStatutEmploi().name()))
                .construire());
        return a;
    }

    /** Modifie le dossier. Un changement de rattachement exige le droit de gérer l'ancienne entité et la nouvelle. */
    @Transactional
    public Agent modifier(Long id, Saisie s, Integer version) {
        Agent a = agents.findById(id).orElseThrow(DossierService::introuvable);
        exigerGestion(a.getDirectionId());
        Textes.verifierVersion(Agent.class, a.getVersion(), version);
        valider(s, id);
        if (!Objects.equals(s.directionId(), a.getDirectionId())) {
            exigerGestion(s.directionId());
        }
        Map<String, Object> avant = instantane(a);
        a.setNom(s.nom().trim());
        a.setPrenom(s.prenom().trim());
        a.setDirectionId(s.directionId());
        a.setStatutEmploi(s.statutEmploi());
        a.setDateEntree(s.dateEntree());
        appliquer(a, s);
        Map<String, Object> apres = instantane(a);
        List<String> changes = new ArrayList<>();
        apres.forEach((k, v) -> {
            if (!Objects.equals(v, avant.get(k))) {
                changes.add(k);
            }
        });
        if (!changes.isEmpty()) {
            audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                            "Mise à jour du dossier de l'agent " + a.getMatricule())
                    .entite("agent", a.getId())
                    .apres(Map.of("champs_modifies", changes))
                    .construire());
        }
        synchroniserCompte(a);
        return a;
    }

    /** Le compte relié reprend le nom, la fonction (poste), le rattachement, le courriel et le téléphone du dossier. */
    private void synchroniserCompte(Agent a) {
        if (a.getUtilisateurId() != null) {
            comptes.synchroniserFiche(a.getUtilisateurId(), ficheDuCompte(a, null), a.getMatricule());
        }
    }

    private static CompteService.Fiche ficheDuCompte(Agent a, String identifiant) {
        return new CompteService.Fiche(identifiant, a.getNom(), a.getPrenom(), a.getCourriel(), a.getTelephone(),
                a.getPoste(), a.getDirectionId());
    }

    /** Le dossier, sans contrôle de droits : pour recopier sa fiche ou sa photo vers le compte relié. */
    @Transactional(readOnly = true)
    public Optional<Agent> agentRelie(Long agentId) {
        return agents.findById(agentId).filter(a -> a.getUtilisateurId() != null);
    }

    // Création du compte depuis le dossier (administrateur) -------------------------------------

    /**
     * Agents en activité sans compte, dans le périmètre de l'administrateur : seulement ce qu'il faut
     * pour ouvrir le compte (RG-20 : le reste du dossier lui reste fermé).
     */
    @Transactional(readOnly = true)
    public List<Agent> agentsSansCompte(String texte) {
        Perimetre p = cloisonnement.perimetre(Permissions.UTILISATEUR_GERER);
        String t = Textes.nettoyer(texte) == null ? "" : texte.trim().toLowerCase();
        return agents.findAll().stream()
                .filter(a -> a.getUtilisateurId() == null && a.getStatut() != StatutAgent.SORTI)
                .filter(a -> p.couvre(a.getDirectionId()))
                .filter(a -> t.isEmpty() || (a.getNomComplet() + " " + a.getMatricule()).toLowerCase().contains(t))
                .sorted(java.util.Comparator.comparing(Agent::getNom, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Agent::getPrenom, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** L'administrateur ouvre le compte d'un agent : la fiche vient du dossier, il ne choisit que l'identifiant. */
    @Transactional
    public CompteService.CompteCree creerCompte(Long agentId, String identifiant) {
        Agent a = agents.findById(agentId).orElseThrow(DossierService::introuvable);
        if (a.getStatut() == StatutAgent.SORTI) {
            throw new ErreurMetier("AGENT_SORTI", "Cet agent a quitté l'ARCA.");
        }
        if (a.getUtilisateurId() != null) {
            throw new ErreurMetier("COMPTE_DEJA_RELIE", "Cet agent a déjà un compte.");
        }
        CompteService.CompteCree cree = comptes.creerDepuisDossier(ficheDuCompte(a, identifiant));
        a.setUtilisateurId(cree.utilisateur().getId());
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Compte « " + cree.utilisateur().getIdentifiant() + " » ouvert depuis le dossier " + a.getMatricule())
                .entite("agent", a.getId())
                .apres(Map.of("utilisateur_id", cree.utilisateur().getId()))
                .construire());
        return cree;
    }

    // Consultation ------------------------------------------------------------------------------

    /** Recherche d'agents, limitée aux entités que la personne connectée peut consulter. */
    @Transactional(readOnly = true)
    public Page<Agent> rechercher(String texte, Collection<StatutAgent> statuts, Long directionId, Pageable page) {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.DOSSIER_LIRE);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires RH.");
        }
        Collection<StatutAgent> filtre = statuts == null || statuts.isEmpty()
                ? Arrays.asList(StatutAgent.values()) : statuts;
        String motif = Textes.nettoyer(texte) == null ? null : "%" + texte.trim().toLowerCase() + "%";
        Pageable pp = page.getPageSize() > RESULTATS_MAX ? Pageable.ofSize(RESULTATS_MAX) : page;
        return agents.rechercher(p.touteLArca(), p.directions().isEmpty() ? List.of(-1L) : p.directions(),
                filtre, directionId, motif, pp);
    }

    /** Ouvre le dossier d'un agent. Une consultation par un autre que l'agent est tracée (RH-04). */
    @Transactional
    public Dossier consulter(Long id) {
        Agent a = agents.findById(id).orElseThrow(DossierService::introuvable);
        UtilisateurConnecte moi = connecte();
        if (!estLuiMeme(a, moi)) {
            if (!cloisonnement.perimetre(PermissionsRh.DOSSIER_LIRE).couvre(a.getDirectionId())) {
                throw introuvable();
            }
            audit.tracerConsultation(Module.RH, "agent", a.getId(), "Consultation du dossier de l'agent " + a.getMatricule());
        }
        return dossier(a);
    }

    /** Le dossier de l'agent connecté, s'il en a un : consultation non tracée. */
    @Transactional(readOnly = true)
    public Optional<Dossier> monDossier() {
        return agents.findByUtilisateurId(connecte().id()).map(this::dossier);
    }

    /** Dossier visible par l'agent connecté (lui-même ou gestionnaire RH), sans trace. */
    @Transactional(readOnly = true)
    public Agent visible(Long id) {
        Agent a = agents.findById(id).orElseThrow(DossierService::introuvable);
        UtilisateurConnecte moi = connecte();
        if (!estLuiMeme(a, moi) && !cloisonnement.perimetre(PermissionsRh.DOSSIER_LIRE).couvre(a.getDirectionId())) {
            throw introuvable();
        }
        return a;
    }

    /** Dossier que l'agent connecté peut mettre à jour (gestionnaire RH de son entité). */
    @Transactional(readOnly = true)
    public Agent gerable(Long id) {
        Agent a = agents.findById(id).orElseThrow(DossierService::introuvable);
        exigerGestion(a.getDirectionId());
        return a;
    }

    // Compte de la plateforme (RH-05) -------------------------------------------------------------

    /** Relie le dossier à un compte de la plateforme, ou l'en détache ; un compte ne sert qu'à un seul dossier. */
    @Transactional
    public Agent relierCompte(Long id, Long utilisateurId) {
        Agent a = gerable(id);
        Long ancien = a.getUtilisateurId();
        if (utilisateurId != null) {
            Utilisateur u = utilisateurs.findById(utilisateurId)
                    .orElseThrow(() -> new ErreurMetier("COMPTE_INCONNU", "Compte inconnu."));
            agents.findByUtilisateurId(utilisateurId).filter(x -> !x.getId().equals(a.getId())).ifPresent(x -> {
                throw new ErreurMetier("COMPTE_DEJA_RELIE",
                        "Ce compte est déjà relié au dossier " + x.getMatricule() + ".");
            });
            a.setUtilisateurId(u.getId());
            synchroniserCompte(a);
        } else {
            a.setUtilisateurId(null);
        }
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        (utilisateurId == null ? "Compte détaché du dossier " : "Compte relié au dossier ") + a.getMatricule())
                .entite("agent", a.getId())
                .avant(ancien == null ? null : Map.of("utilisateur_id", ancien))
                .apres(utilisateurId == null ? null : Map.of("utilisateur_id", utilisateurId))
                .construire());
        return a;
    }

    /** Comptes actifs encore reliés à aucun dossier, pour le choix du gestionnaire RH. */
    @Transactional(readOnly = true)
    public List<Utilisateur> comptesARelier(String texte) {
        if (cloisonnement.perimetre(PermissionsRh.DOSSIER_GERER).estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires RH.");
        }
        String t = Textes.nettoyer(texte) == null ? "" : texte.trim().toLowerCase();
        return utilisateurs.findAll().stream()
                .filter(u -> u.getStatut() != StatutUtilisateur.DESACTIVE)
                .filter(u -> t.isEmpty() || u.getIdentifiant().toLowerCase().contains(t)
                        || u.getNomComplet().toLowerCase().contains(t))
                .filter(u -> agents.findByUtilisateurId(u.getId()).isEmpty())
                .limit(20)
                .toList();
    }

    // Carrière ----------------------------------------------------------------------------------

    /** Ajoute une période de service au dossier. */
    @Transactional
    public PeriodeService ajouterPeriode(Long agentId, SaisiePeriode s) {
        Agent a = gerable(agentId);
        validerPeriode(s);
        PeriodeService p = new PeriodeService(a.getId(), s.statutEmploi(), s.dateDebut());
        appliquer(p, s);
        periodes.save(p);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION,
                        "Période de service ajoutée au dossier " + a.getMatricule())
                .entite("periode_service", p.getId())
                .apres(Map.of("agent_id", a.getId(), "statut_emploi", s.statutEmploi().name(),
                        "date_debut", s.dateDebut().toString()))
                .construire());
        return p;
    }

    /** Modifie une période de service du dossier. */
    @Transactional
    public PeriodeService modifierPeriode(Long agentId, Long periodeId, SaisiePeriode s, Integer version) {
        Agent a = gerable(agentId);
        PeriodeService p = periodes.findById(periodeId).filter(x -> x.getAgentId().equals(a.getId()))
                .orElseThrow(() -> ErreurMetier.introuvable("Période introuvable."));
        Textes.verifierVersion(PeriodeService.class, p.getVersion(), version);
        validerPeriode(s);
        p.setStatutEmploi(s.statutEmploi());
        p.setDateDebut(s.dateDebut());
        appliquer(p, s);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Période de service modifiée dans le dossier " + a.getMatricule())
                .entite("periode_service", p.getId())
                .construire());
        return p;
    }

    /** Retire une période saisie par erreur ; l'ancienneté est recalculée sur les périodes restantes. */
    @Transactional
    public void supprimerPeriode(Long agentId, Long periodeId) {
        Agent a = gerable(agentId);
        PeriodeService p = periodes.findById(periodeId).filter(x -> x.getAgentId().equals(a.getId()))
                .orElseThrow(() -> ErreurMetier.introuvable("Période introuvable."));
        periodes.delete(p);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.ANNULATION,
                        "Période de service retirée du dossier " + a.getMatricule())
                .entite("periode_service", periodeId)
                .avant(Map.of("agent_id", a.getId(), "statut_emploi", p.getStatutEmploi().name(),
                        "date_debut", p.getDateDebut().toString()))
                .construire());
    }

    // Outils ------------------------------------------------------------------------------------

    /** Dossier d'un agent que l'appelant vient de créer ou de modifier (droits déjà vérifiés). */
    @Transactional(readOnly = true)
    public Dossier dossierSansTrace(Agent a) {
        return dossier(a);
    }

    /** Le dossier complet : fiche, périodes de service, ancienneté au jour courant et droit de modifier. */
    Dossier dossier(Agent a) {
        List<PeriodeService> liste = periodes.findByAgentIdOrderByDateDebutAscIdAsc(a.getId());
        Anciennete anc = Anciennete.calculer(a.getDateEntree(), a.getDateDepart(), liste, LocalDate.now(horloge));
        boolean modifiable = cloisonnement.perimetre(PermissionsRh.DOSSIER_GERER).couvre(a.getDirectionId());
        return new Dossier(a, liste, anc, modifiable);
    }

    static boolean estLuiMeme(Agent a, UtilisateurConnecte moi) {
        return a.getUtilisateurId() != null && a.getUtilisateurId().equals(moi.id());
    }

    /** Agents en activité que l'agent connecté gère (reprise des soldes). */
    @Transactional(readOnly = true)
    public List<Agent> gerables() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.DOSSIER_GERER);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires RH.");
        }
        return agents.enActivite(p.touteLArca(), p.directions().isEmpty() ? List.of(-1L) : p.directions());
    }

    /**
     * Refuse l'accès si la personne connectée ne gère pas cette entité ; hors de son périmètre, le dossier est dit
     * introuvable.
     */
    void exigerGestion(Long directionId) {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.DOSSIER_GERER);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires RH.");
        }
        if (directionId == null || !p.couvre(directionId)) {
            throw introuvable();
        }
    }

    /**
     * Le matricule est attribué par la plateforme (Orelus, 14 déc. : nom, prénom et numéro) :
     * les 3 premières lettres du nom, l'initiale du prénom, puis le numéro de la séquence, par exemple PIEM-00012 pour
     * Marie Pierre. Sauf reprise d'un agent déjà en
     * poste dont le matricule existant est saisi. Il ne change plus ensuite.
     */
    private String matriculeDeCreation(Saisie s) {
        String repris = Textes.nettoyer(s.matricule());
        if (repris != null) {
            return repris;
        }
        String m;
        do {
            m = prefixeMatricule(s.nom(), s.prenom()) + String.format("-%05d", agents.prochainNumeroMatricule());
        } while (agents.matriculePris(m, null));
        return m;
    }

    /** Les 3 premières lettres du nom et l'initiale du prénom, en majuscules sans accents ni tirets (PIEM). */
    public static String prefixeMatricule(String nom, String prenom) {
        String n = lettres(nom);
        return (n.isEmpty() ? "X" : n.substring(0, Math.min(3, n.length()))) + (lettres(prenom) + "X").substring(0, 1);
    }

    /** Garde les lettres d'un texte, sans accents et en majuscules (pour former le matricule). */
    private static String lettres(String texte) {
        if (texte == null) {
            return "";
        }
        return java.text.Normalizer.normalize(texte, java.text.Normalizer.Form.NFD)
                .replaceAll("[^A-Za-z]", "").toUpperCase(java.util.Locale.ROOT);
    }

    /**
     * Contrôle la saisie du dossier. {@code saufId} est le dossier modifié, exclu de la recherche des doublons ; vide
     * à la création.
     */
    void valider(Saisie s, Long saufId) {
        String matricule = Textes.nettoyer(s.matricule());
        if (saufId == null && matricule != null) {
            if (!MATRICULE.matcher(matricule).matches()) {
                throw new ErreurMetier("MATRICULE_INVALIDE", "Matricule repris : lettres, chiffres, « . », « / », « - ».");
            }
            if (agents.matriculePris(matricule, null)) {
                throw new ErreurMetier("MATRICULE_PRIS", "Ce matricule est déjà attribué à un autre agent.");
            }
        }
        if (saufId != null && matricule != null
                && !agents.findById(saufId).map(x -> x.getMatricule().equalsIgnoreCase(matricule)).orElse(true)) {
            throw new ErreurMetier("MATRICULE_FIGE", "Le matricule ne change pas : c'est le même sur le badge et dans tous les dossiers.");
        }
        if (Textes.nettoyer(s.nom()) == null || Textes.nettoyer(s.prenom()) == null) {
            throw new ErreurMetier("NOM_OBLIGATOIRE", "Le nom et le prénom sont obligatoires.");
        }
        if (s.statutEmploi() == null || s.dateEntree() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Le statut d'emploi et la date d'entrée sont obligatoires.");
        }
        if (s.congeAnnuelContrat() != null && (s.congeAnnuelContrat() < 0 || s.congeAnnuelContrat() > 60)) {
            throw new ErreurMetier("CONGE_CONTRAT_INVALIDE", "Congé annuel du contrat : de 0 à 60 jours ouvrables.");
        }
        if (s.diplome() != null && s.diplome().trim().length() > 200) {
            throw new ErreurMetier("TEXTE_TROP_LONG", "Diplôme : 200 caractères au plus.");
        }
        String courriel = Textes.nettoyer(s.courriel());
        if (courriel != null && !COURRIEL.matcher(courriel).matches()) {
            throw new ErreurMetier("COURRIEL_INVALIDE", "Courriel : une adresse de la forme nom@domaine.ht.");
        }
        String nif = Textes.nettoyer(s.nif());
        if (nif != null && nifNormalise(nif) == null) {
            throw new ErreurMetier("NIF_INVALIDE", "NIF : dix chiffres au format 000-000-000-0.");
        }
        controlerTelephone(s.telephone(), "Téléphone");
        controlerTelephone(s.telephoneUrgence(), "Téléphone en cas d'urgence");
        if (s.communeNaissanceId() != null && !communes.existsById(s.communeNaissanceId())) {
            throw new ErreurMetier("COMMUNE_INCONNUE", "Commune de naissance inconnue.");
        }
        String banque = Textes.nettoyer(s.banqueCode());
        String compte = Textes.nettoyer(s.numeroCompte());
        if (banque != null && !banques.findById(banque).map(Banque::isActif).orElse(false)) {
            throw new ErreurMetier("BANQUE_INCONNUE", "Banque inconnue.");
        }
        if (compte != null && banque == null) {
            throw new ErreurMetier("BANQUE_OBLIGATOIRE", "Choisissez la banque du compte.");
        }
        if (compte != null && !NUMERO_COMPTE.matcher(compte).matches()) {
            throw new ErreurMetier("COMPTE_INVALIDE", "Numéro de compte : de 3 à 34 chiffres ou lettres.");
        }
        if (s.modePaiement() == ModePaiement.VIREMENT && compte == null) {
            throw new ErreurMetier("COMPTE_OBLIGATOIRE",
                    "Un salaire versé par virement demande la banque et le numéro de compte.");
        }
        controlerMontant(s.salaireMensuel(), "SALAIRE_INVALIDE", "Salaire mensuel");
        controlerMontant(s.carteMontant(), "CARTE_MONTANT_INVALIDE", "Montant versé sur la carte");
        String carte = carteNormalisee(s.carteNumero());
        if (carte != null && !NUMERO_CARTE.matcher(carte).matches()) {
            throw new ErreurMetier("CARTE_INVALIDE", "Numéro de la carte de débit : de 12 à 19 chiffres.");
        }
        String banqueCarte = Textes.nettoyer(s.carteBanqueCode());
        if (banqueCarte != null && !banques.findById(banqueCarte).map(Banque::isActif).orElse(false)) {
            throw new ErreurMetier("BANQUE_INCONNUE", "Banque de la carte inconnue.");
        }
        controlerPrimes(s.primes());
        if (s.sexe() != null && !s.sexe().isBlank() && !s.sexe().equals("F") && !s.sexe().equals("M")) {
            throw new ErreurMetier("SEXE_INVALIDE", "Sexe : F ou M.");
        }
        if (s.dateNaissance() != null && !s.dateNaissance().isBefore(s.dateEntree())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La date de naissance doit précéder la date d'entrée.");
        }
        if (aUnContrat(s.statutEmploi()) && s.dateFinContrat() != null) {
            LocalDate debut = s.statutEmploi() == StatutEmploi.CONTRACTUEL && s.dateContrat() != null
                    ? s.dateContrat() : s.dateEntree();
            if (debut != null && s.dateFinContrat().isBefore(debut)) {
                throw new ErreurMetier("DATES_INCOHERENTES", "La fin du contrat précède son début.");
            }
        }
        Direction d = s.directionId() == null ? null : directions.findById(s.directionId()).orElse(null);
        if (d == null || !d.isActif()) {
            throw new ErreurMetier("DIRECTION_INCONNUE", "Entité d'affectation inconnue ou retirée.");
        }
    }

    /** Contrôle une période de service : statut et début obligatoires, fin après le début. */
    static void validerPeriode(SaisiePeriode s) {
        if (s.statutEmploi() == null || s.dateDebut() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Le statut d'emploi et la date de début sont obligatoires.");
        }
        if (s.dateFin() != null && s.dateFin().isBefore(s.dateDebut())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La date de fin précède la date de début.");
        }
    }

    /** Le NIF au format 000-000-000-0, ou null s'il n'a pas dix chiffres. */
    static String nifNormalise(String nif) {
        if (!NIF_SAISI.matcher(nif).matches()) {
            return null;
        }
        String c = nif.replaceAll("\\D", "");
        return c.length() != 10 ? null
                : c.substring(0, 3) + "-" + c.substring(3, 6) + "-" + c.substring(6, 9) + "-" + c.substring(9);
    }

    private static void controlerMontant(BigDecimal m, String code, String libelle) {
        if (m != null && (m.signum() < 0 || m.compareTo(MONTANT_MAX) > 0)) {
            throw new ErreurMetier(code, libelle + " : un montant positif, en gourdes.");
        }
    }

    /** Le numéro de carte sans espaces ni tirets. */
    private static String carteNormalisee(String numero) {
        return numero == null ? null : Textes.nettoyer(numero.replaceAll("[\\s-]", ""));
    }

    /** Contrôle les primes : intitulé, périodicité et montant de chacune, et nombre maximal. */
    private static void controlerPrimes(List<Prime> primes) {
        if (primes == null) {
            return;
        }
        if (primes.size() > PRIMES_MAX) {
            throw new ErreurMetier("TROP_DE_PRIMES", "Un dossier garde " + PRIMES_MAX + " primes au plus.");
        }
        for (Prime p : primes) {
            String libelle = p == null ? null : Textes.nettoyer(p.libelle());
            if (libelle == null || libelle.length() > 100 || p.periodicite() == null) {
                throw new ErreurMetier("PRIME_INCOMPLETE",
                        "Prime : indiquez son intitulé (100 caractères au plus) et sa périodicité.");
            }
            if (p.montant() == null || montant(p.montant()).signum() <= 0 || p.montant().compareTo(MONTANT_MAX) > 0) {
                throw new ErreurMetier("PRIME_INVALIDE", "Prime « " + libelle + " » : un montant positif, en gourdes.");
            }
        }
    }

    /** Montant en gourdes et centimes, comme en base : 45000 et 45000,00 sont le même salaire. */
    static BigDecimal montant(BigDecimal m) {
        return m == null ? null : m.setScale(2, RoundingMode.HALF_UP);
    }

    /** Contrôle un numéro de téléphone facultatif, avec l'indicatif du pays. */
    static void controlerTelephone(String valeur, String libelle) {
        String t = Textes.nettoyer(valeur);
        if (t != null && !TELEPHONE.matcher(t).matches()) {
            throw new ErreurMetier("TELEPHONE_INVALIDE",
                    libelle + " : l'indicatif du pays puis le numéro, par exemple +509 3712-3456.");
        }
    }

    /** Un contractuel ou un consultant travaille sous un contrat qui a une fin. */
    private static boolean aUnContrat(StatutEmploi statut) {
        return statut == StatutEmploi.CONTRACTUEL || statut == StatutEmploi.CONSULTANT;
    }

    /** Reporte la saisie sur le dossier, textes nettoyés. */
    private static void appliquer(Agent a, Saisie s) {
        a.setSexe(Textes.nettoyer(s.sexe()));
        a.setDateNaissance(s.dateNaissance());
        // Né en Haïti : la commune suffit ; le texte libre ne sert qu'à une naissance à l'étranger.
        a.setCommuneNaissanceId(s.communeNaissanceId());
        a.setLieuNaissance(s.communeNaissanceId() != null ? null : Textes.nettoyer(s.lieuNaissance()));
        String nif = Textes.nettoyer(s.nif());
        a.setNif(nif == null ? null : nifNormalise(nif));
        a.setNinu(Textes.nettoyer(s.ninu()));
        a.setEtatCivil(s.etatCivil());
        a.setTelephone(Textes.nettoyer(s.telephone()));
        String courriel = Textes.nettoyer(s.courriel());
        a.setCourriel(courriel == null ? null : courriel.toLowerCase(java.util.Locale.ROOT));
        a.setBanqueCode(Textes.nettoyer(s.banqueCode()));
        a.setNumeroCompte(Textes.nettoyer(s.numeroCompte()));
        a.setModePaiement(s.modePaiement());
        a.setSalaireMensuel(montant(s.salaireMensuel()));
        a.setCarteNumero(carteNormalisee(s.carteNumero()));
        a.setCarteBanqueCode(Textes.nettoyer(s.carteBanqueCode()));
        a.setCarteMontant(montant(s.carteMontant()));
        a.setPrimes(s.primes() == null ? List.of() : s.primes().stream()
                .map(p -> new Prime(p.libelle().trim(), montant(p.montant()), p.periodicite())).toList());
        a.setAdresse(Textes.nettoyer(s.adresse()));
        a.setPersonneAPrevenir(Textes.nettoyer(s.personneAPrevenir()));
        a.setTelephoneUrgence(Textes.nettoyer(s.telephoneUrgence()));
        a.setPoste(Textes.nettoyer(s.poste()));
        a.setNiveauEtude(s.niveauEtude());
        a.setDiplome(Textes.nettoyer(s.diplome()));
        // Le droit du contrat ne vaut que pour un consultant.
        a.setCongeAnnuelContrat(s.statutEmploi() == StatutEmploi.CONSULTANT ? s.congeAnnuelContrat() : null);
        // La date du contrat ne vaut que pour un contractuel.
        a.setDateContrat(s.statutEmploi() == StatutEmploi.CONTRACTUEL ? s.dateContrat() : null);
        a.setDateFinContrat(aUnContrat(s.statutEmploi()) ? s.dateFinContrat() : null);
    }

    /** Reporte la saisie sur la période de service. */
    private static void appliquer(PeriodeService p, SaisiePeriode s) {
        p.setDateFin(s.dateFin());
        p.setPoste(Textes.nettoyer(s.poste()));
        p.setDirectionId(s.directionId());
        p.setActe(Textes.nettoyer(s.acte()));
        p.setObservations(Textes.nettoyer(s.observations()));
    }

    /** État du dossier gardé dans le journal d'audit ; sert aussi à savoir ce qui a changé. */
    private static Map<String, Object> instantane(Agent a) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("matricule", a.getMatricule());
        v.put("nom", a.getNom());
        v.put("prenom", a.getPrenom());
        v.put("sexe", a.getSexe());
        v.put("date_naissance", a.getDateNaissance());
        v.put("lieu_naissance", a.getLieuNaissance());
        v.put("commune_naissance_id", a.getCommuneNaissanceId());
        v.put("nif", a.getNif());
        v.put("ninu", a.getNinu());
        v.put("etat_civil", a.getEtatCivil());
        v.put("banque", a.getBanqueCode());
        v.put("numero_compte", a.getNumeroCompte());
        v.put("mode_paiement", a.getModePaiement());
        v.put("salaire_mensuel", a.getSalaireMensuel());
        v.put("carte_numero", a.getCarteNumero());
        v.put("carte_banque", a.getCarteBanqueCode());
        v.put("carte_montant", a.getCarteMontant());
        v.put("primes", a.getPrimes());
        v.put("telephone", a.getTelephone());
        v.put("courriel", a.getCourriel());
        v.put("adresse", a.getAdresse());
        v.put("personne_a_prevenir", a.getPersonneAPrevenir());
        v.put("telephone_urgence", a.getTelephoneUrgence());
        v.put("poste", a.getPoste());
        v.put("direction_id", a.getDirectionId());
        v.put("statut_emploi", a.getStatutEmploi());
        v.put("date_entree", a.getDateEntree());
        v.put("niveau_etude", a.getNiveauEtude());
        v.put("diplome", a.getDiplome());
        v.put("conge_annuel_contrat", a.getCongeAnnuelContrat());
        v.put("date_contrat", a.getDateContrat());
        v.put("date_fin_contrat", a.getDateFinContrat());
        return v;
    }

    /** La saisie qui reproduit le dossier tel qu'il est (pour comparer une demande de modification). */
    public static Saisie saisieDe(Agent a) {
        return new Saisie(a.getMatricule(), a.getNom(), a.getPrenom(), a.getSexe(), a.getDateNaissance(),
                a.getLieuNaissance(), a.getNif(), a.getNinu(), a.getTelephone(), a.getCourriel(), a.getAdresse(),
                a.getPersonneAPrevenir(), a.getTelephoneUrgence(), a.getPoste(), a.getDirectionId(),
                a.getStatutEmploi(), a.getDateEntree(), a.getNiveauEtude(), a.getDiplome(), a.getCongeAnnuelContrat(),
                a.getEtatCivil(), a.getCommuneNaissanceId(), a.getBanqueCode(), a.getNumeroCompte(), a.getDateContrat(),
                a.getDateFinContrat(), a.getSalaireMensuel(), a.getPrimes(), a.getCarteNumero(), a.getCarteBanqueCode(), a.getCarteMontant(),
                a.getModePaiement());
    }

    public static SaisiePeriode saisieDe(PeriodeService p) {
        return new SaisiePeriode(p.getStatutEmploi(), p.getDateDebut(), p.getDateFin(), p.getPoste(),
                p.getDirectionId(), p.getActe(), p.getObservations());
    }

    /** Champs de la rémunération, tels que nommés dans une saisie. */
    public static final Set<String> REMUNERATION =
            Set.of("salaireMensuel", "primes", "carteNumero", "carteBanqueCode", "carteMontant");

    /** Pendant un aperçu (« Voir comme cet agent »), la rémunération n'est montrée à personne. */
    public static boolean remunerationMasquee() {
        return connecte().enApercu();
    }

    /** L'agent connecté, ou un refus. */
    static UtilisateurConnecte connecte() {
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        if (u == null) {
            throw ErreurMetier.interdit("Connexion requise.");
        }
        return u;
    }

    static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Dossier introuvable.");
    }
}
