package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.depot.BanqueDepot;
import ht.arca.plateforme.rh.depot.CommuneDepot;
import ht.arca.plateforme.rh.domaine.Banque;
import ht.arca.plateforme.rh.domaine.CategoriePiece;
import ht.arca.plateforme.rh.domaine.Commune;
import ht.arca.plateforme.rh.domaine.EtatCivil;
import ht.arca.plateforme.rh.domaine.ModePaiement;
import ht.arca.plateforme.rh.domaine.MotifDepart;
import ht.arca.plateforme.rh.domaine.NiveauEtude;
import ht.arca.plateforme.rh.domaine.PeriodeService;
import ht.arca.plateforme.rh.domaine.PieceJointe;
import ht.arca.plateforme.rh.domaine.Prime;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.service.Anciennete;
import ht.arca.plateforme.rh.service.BiensAffectes;
import ht.arca.plateforme.rh.service.DepartService;
import ht.arca.plateforme.rh.service.DossierService;
import ht.arca.plateforme.rh.service.PhotoAgentService;
import ht.arca.plateforme.rh.service.PieceService;
import ht.arca.plateforme.rh.service.TableauDeBordRhService;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Departement;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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

/**
 * Dossiers du personnel (RH-01, RH-04, RH-05), carrière, pièces et départs (RG-26).
 * Un dossier s'ouvre par l'agent lui-même ou par un gestionnaire RH : le service le revérifie et
 * trace chaque consultation par un autre que l'agent.
 */
@RestController
@RequestMapping("/api/rh")
public class DossierControleur {

    private static final String GERER = "hasAuthority('RH_DOSSIER_GERER')";
    private static final String MODIFIER = "hasAuthority('RH_DOSSIER_MODIFIER')";
    private static final String SUPPRIMER = "hasAuthority('RH_DOSSIER_SUPPRIMER')";

    private final DossierService dossiers;
    private final PieceService pieces;
    private final DepartService departs;
    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;
    private final PhotoAgentService photos;
    private final ht.arca.plateforme.rh.service.BadgeService badges;
    private final CommuneDepot communes;
    private final BanqueDepot banques;
    private final TableauDeBordRhService tableau;

    public DossierControleur(DossierService dossiers, PieceService pieces, DepartService departs,
                             DirectionDepot directions, UtilisateurDepot utilisateurs, PhotoAgentService photos,
                             CommuneDepot communes, BanqueDepot banques, TableauDeBordRhService tableau,
                             ht.arca.plateforme.rh.service.BadgeService badges) {
        this.badges = badges;
        this.tableau = tableau;
        this.photos = photos;
        this.communes = communes;
        this.banques = banques;
        this.dossiers = dossiers;
        this.pieces = pieces;
        this.departs = departs;
        this.directions = directions;
        this.utilisateurs = utilisateurs;
    }

    /** Accueil du module RH (gestionnaires RH, dans leur portée). */
    @GetMapping("/tableau-de-bord")
    @PreAuthorize("hasAuthority('RH_DOSSIER_LIRE')")
    public TableauDeBordRhService.TableauDeBord tableauDeBord() {
        return tableau.calculer();
    }

    // Dossiers ----------------------------------------------------------------------------------

    /** Recherche de dossiers, page par page. */
    @GetMapping("/agents")
    @PreAuthorize("hasAuthority('RH_DOSSIER_LIRE')")
    public PageVue<AgentResume> rechercher(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) List<StatutAgent> statut,
                                           @RequestParam(required = false) Long directionId,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "25") int taille) {
        var resultat = dossiers.rechercher(q, statut, directionId, PageVue.requete(page, taille));
        Map<Long, String> noms = nomsDirections();
        return PageVue.de(resultat, a -> AgentResume.de(a, noms));
    }

    @PostMapping("/agents")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public DossierVue creer(@Valid @RequestBody SaisieAgent s) {
        Agent a = dossiers.creer(s.versService());
        return vue(dossiers.dossierSansTrace(a));
    }

    @GetMapping("/agents/{id}")
    public DossierVue consulter(@PathVariable Long id) {
        return vue(dossiers.consulter(id));
    }

    @PutMapping("/agents/{id}")
    @PreAuthorize(MODIFIER)
    public DossierVue modifier(@PathVariable Long id, @RequestParam(required = false) Integer version,
                               @Valid @RequestBody SaisieAgent s) {
        return vue(dossiers.dossierSansTrace(dossiers.modifier(id, s.versService(), version)));
    }

    /** Le dossier de l'agent connecté ; 204 s'il n'en a pas (compte non relié). */
    @GetMapping("/mon-dossier")
    public ResponseEntity<DossierVue> monDossier() {
        return dossiers.monDossier().map(d -> ResponseEntity.ok(vue(d)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Entités actives de l'organigramme, pour choisir une affectation ou filtrer une liste. */
    @GetMapping("/entites")
    @PreAuthorize("hasAnyAuthority('RH_DOSSIER_LIRE', 'RH_PRESENCE_CONSULTER', 'RH_PRESENCE_SAISIR', "
            + "'RH_CONGE_SAISIR_POUR_AUTRUI', 'RH_CONGE_AVIS_DGA', 'RH_CONGE_DECIDER', 'RH_POSTE_CONSULTER')")
    public List<EntiteVue> entites() {
        return directions.findAll().stream().filter(Direction::isActif)
                .filter(d -> d.getType().accueilleDesComptes())  // pas le Conseil d'administration (D-55)
                .map(d -> new EntiteVue(d.getId(), d.getCode(), d.getLibelle(), d.getType().name(),
                        d.getParent() == null ? null : d.getParent().getId()))
                .toList();
    }

    public record EntiteVue(Long id, String code, String libelle, String type, Long parentId) {
    }

    /** Listes de la saisie d'un dossier : communes d'Haïti (lieu de naissance) et banques agréées. */
    @GetMapping("/referentiels")
    @PreAuthorize(GERER)
    public Referentiels referentiels() {
        return new Referentiels(
                communes.findAllByOrderByDepartementAscArrondissementAscLibelleAsc().stream().map(CommuneVue::de).toList(),
                banques.findByActifTrueOrderByLibelleAsc().stream()
                        .map(b -> new BanqueVue(b.getCode(), b.getLibelle())).toList());
    }

    public record CommuneVue(Long id, Departement departement, String departementLibelle, String arrondissement,
                             String libelle) {
        static CommuneVue de(Commune c) {
            return new CommuneVue(c.getId(), c.getDepartement(), c.getDepartement().libelle(), c.getArrondissement(),
                    c.getLibelle());
        }
    }

    public record BanqueVue(String code, String libelle) {
    }

    public record Referentiels(List<CommuneVue> communes, List<BanqueVue> banques) {
    }

    // Compte de la plateforme -------------------------------------------------------------------

    @PutMapping("/agents/{id}/compte")
    @PreAuthorize(MODIFIER)
    public DossierVue relierCompte(@PathVariable Long id, @RequestBody LiaisonCompte l) {
        Agent a = dossiers.relierCompte(id, l == null ? null : l.utilisateurId());
        photos.recopierVersCompte(id);
        return vue(dossiers.dossierSansTrace(a));
    }

    /** Comptes de la plateforme que l'on peut relier à un dossier. */
    @GetMapping("/comptes-a-relier")
    @PreAuthorize(GERER)
    public List<CompteVue> comptesARelier(@RequestParam(required = false) String q) {
        Map<Long, String> noms = nomsDirections();
        return dossiers.comptesARelier(q).stream()
                .map(u -> new CompteVue(u.getId(), u.getIdentifiant(), u.getNomComplet(),
                        u.getDirection() == null ? null : noms.get(u.getDirection().getId())))
                .toList();
    }

    // Carrière ----------------------------------------------------------------------------------

    @PostMapping("/agents/{id}/periodes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public PeriodeVue ajouterPeriode(@PathVariable Long id, @Valid @RequestBody SaisiePeriode s) {
        return PeriodeVue.de(dossiers.ajouterPeriode(id, s.versService()), nomsDirections());
    }

    @PutMapping("/agents/{id}/periodes/{periodeId}")
    @PreAuthorize(MODIFIER)
    public PeriodeVue modifierPeriode(@PathVariable Long id, @PathVariable Long periodeId,
                                      @RequestParam(required = false) Integer version,
                                      @Valid @RequestBody SaisiePeriode s) {
        return PeriodeVue.de(dossiers.modifierPeriode(id, periodeId, s.versService(), version), nomsDirections());
    }

    @DeleteMapping("/agents/{id}/periodes/{periodeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void supprimerPeriode(@PathVariable Long id, @PathVariable Long periodeId) {
        dossiers.supprimerPeriode(id, periodeId);
    }

    // Pièces ------------------------------------------------------------------------------------

    // Photo du dossier ---------------------------------------------------------------------------

    /** La photo d'un agent, à garder en cache par le navigateur seulement (cache privé). */
    @GetMapping("/agents/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable Long id) {
        PhotoAgentService.Photo p = photos.lire(id).orElseThrow(() -> ErreurMetier.introuvable("Pas de photo."));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(p.typeMime()))
                // L'adresse change avec la photo (?v=…) : le navigateur peut la garder une journée.
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(p.contenu());
    }

    @PostMapping(path = "/agents/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(GERER)
    public void poserPhoto(@PathVariable Long id, @RequestParam("fichier") MultipartFile fichier) throws IOException {
        photos.poser(id, fichier.getBytes());
    }

    @DeleteMapping("/agents/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SUPPRIMER)
    public void retirerPhoto(@PathVariable Long id) {
        photos.retirer(id);
    }

    /** Badge à imprimer : nom, poste, entité, matricule et son code-barres (Code 128). */
    @GetMapping("/agents/{id}/badge")
    @PreAuthorize(GERER)
    public ht.arca.plateforme.rh.service.BadgeService.Badge badge(@PathVariable Long id) {
        return badges.badge(id);
    }

    @GetMapping("/agents/{id}/pieces")
    public List<PieceVue> pieces(@PathVariable Long id) {
        return pieces.lister(id).stream().map(PieceVue::de).toList();
    }

    /** Joint une pièce au dossier. */
    @PostMapping(path = "/agents/{id}/pieces", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public PieceVue ajouterPiece(@PathVariable Long id, @RequestParam CategoriePiece categorie,
                                 @RequestParam String libelle,
                                 @RequestParam(required = false) LocalDate dateDocument,
                                 @RequestParam(required = false) String reference,
                                 @RequestPart("fichier") MultipartFile fichier)
            throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return PieceVue.de(pieces.ajouter(id, categorie, libelle, dateDocument, reference,
                    fichier.getOriginalFilename(),
                    fichier.getContentType(), in));
        }
    }

    @GetMapping("/agents/{id}/pieces/{pieceId}/fichier")
    public ResponseEntity<Resource> ouvrirPiece(@PathVariable Long id, @PathVariable Long pieceId) {
        return telecharger(pieces.ouvrir(id, pieceId));
    }

    /** Envoie une pièce en téléchargement ; le navigateur ne doit pas en deviner le type. */
    static ResponseEntity<Resource> telecharger(PieceService.Fichier f) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.piece().getTypeMime()))
                .contentLength(f.piece().getTaille())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(f.piece().getNomFichier(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(f.contenu());
    }

    @PostMapping("/agents/{id}/pieces/{pieceId}/retrait")
    @PreAuthorize(SUPPRIMER)
    public PieceVue retirerPiece(@PathVariable Long id, @PathVariable Long pieceId, @RequestBody Motif m) {
        return PieceVue.de(pieces.retirer(id, pieceId, m == null ? null : m.texte()));
    }

    // Départ (RG-26) ----------------------------------------------------------------------------

    @PostMapping("/agents/{id}/depart")
    @PreAuthorize(GERER)
    public DossierVue ouvrirDepart(@PathVariable Long id, @Valid @RequestBody SaisieDepart s) {
        return vue(dossiers.dossierSansTrace(departs.ouvrir(id, s.date(), s.motif(), s.observations())));
    }

    @PostMapping("/agents/{id}/depart/annulation")
    @PreAuthorize(SUPPRIMER)
    public DossierVue annulerDepart(@PathVariable Long id) {
        return vue(dossiers.dossierSansTrace(departs.annuler(id)));
    }

    @GetMapping("/agents/{id}/depart/biens")
    @PreAuthorize(GERER)
    public List<BiensAffectes.Bien> biensARestituer(@PathVariable Long id) {
        return departs.biensARestituer(id);
    }

    @PostMapping("/agents/{id}/depart/cloture")
    @PreAuthorize(MODIFIER)
    public DossierVue cloturerDepart(@PathVariable Long id) {
        return vue(dossiers.dossierSansTrace(departs.cloturer(id)));
    }

    // Vues --------------------------------------------------------------------------------------

    public record SaisieAgent(@Size(max = 30) String matricule, @Size(max = 100) String nom,
                              @Size(max = 100) String prenom, String sexe, LocalDate dateNaissance,
                              @Size(max = 100) String lieuNaissance, @Size(max = 20) String nif,
                              @Size(max = 20) String ninu, @Size(max = 30) String telephone,
                              @Size(max = 150) String courriel, @Size(max = 300) String adresse,
                              @Size(max = 200) String personneAPrevenir, @Size(max = 30) String telephoneUrgence,
                              @Size(max = 150) String poste, Long directionId, StatutEmploi statutEmploi,
                              LocalDate dateEntree, NiveauEtude niveauEtude, @Size(max = 200) String diplome,
                              Integer congeAnnuelContrat, EtatCivil etatCivil, Long communeNaissanceId,
                              @Size(max = 20) String banqueCode, @Size(max = 34) String numeroCompte,
                              LocalDate dateContrat, LocalDate dateFinContrat, BigDecimal salaireMensuel, List<Prime> primes,
                              @Size(max = 30) String carteNumero, @Size(max = 20) String carteBanqueCode,
                              BigDecimal carteMontant, ModePaiement modePaiement) {
        DossierService.Saisie versService() {
            return new DossierService.Saisie(matricule, nom, prenom, sexe, dateNaissance, lieuNaissance, nif, ninu,
                    telephone, courriel, adresse, personneAPrevenir, telephoneUrgence, poste, directionId,
                    statutEmploi, dateEntree, niveauEtude, diplome, congeAnnuelContrat, etatCivil, communeNaissanceId,
                    banqueCode, numeroCompte, dateContrat, dateFinContrat, salaireMensuel, primes, carteNumero,
                    carteBanqueCode, carteMontant, modePaiement);
        }
    }

    public record SaisiePeriode(StatutEmploi statutEmploi, LocalDate dateDebut, LocalDate dateFin,
                                @Size(max = 150) String poste, Long directionId, @Size(max = 150) String acte,
                                @Size(max = 500) String observations) {
        DossierService.SaisiePeriode versService() {
            return new DossierService.SaisiePeriode(statutEmploi, dateDebut, dateFin, poste, directionId, acte,
                    observations);
        }
    }

    public record SaisieDepart(@NotNull(message = "La date du départ est obligatoire.") LocalDate date,
                               @NotNull(message = "Le motif du départ est obligatoire.") MotifDepart motif,
                               @Size(max = 500) String observations) {
    }

    public record LiaisonCompte(Long utilisateurId) {
    }

    public record Motif(@Size(max = 500) String texte) {
    }

    public record CompteVue(Long id, String identifiant, String nomComplet, String direction) {
    }

    public record AgentResume(Long id, String matricule, String nom, String prenom, String poste, Long directionId,
                              String direction, StatutEmploi statutEmploi, StatutAgent statut, boolean aUnCompte) {
        static AgentResume de(Agent a, Map<Long, String> directions) {
            return new AgentResume(a.getId(), a.getMatricule(), a.getNom(), a.getPrenom(), a.getPoste(),
                    a.getDirectionId(), directions.get(a.getDirectionId()), a.getStatutEmploi(), a.getStatut(),
                    a.getUtilisateurId() != null);
        }
    }

    public record AgentDetail(Long id, String matricule, String nom, String prenom, String sexe, LocalDate dateNaissance,
                              String lieuNaissance, CommuneVue communeNaissance, String nif, String ninu,
                              EtatCivil etatCivil, String telephone, String courriel,
                              String adresse, String personneAPrevenir, String telephoneUrgence, String poste,
                              Long directionId, String direction, StatutEmploi statutEmploi, LocalDate dateEntree,
                              StatutAgent statut, LocalDate dateDepart, MotifDepart motifDepart,
                              String observationsDepart, Instant departClotureLe, Long utilisateurId,
                              String compte, NiveauEtude niveauEtude, String diplome, Integer congeAnnuelContrat, LocalDate dateContrat,
                              LocalDate dateFinContrat,
                              String banqueCode, String banque, String numeroCompte, BigDecimal salaireMensuel,
                              List<Prime> primes, String carteNumero, String carteBanqueCode, String carteBanque,
                              BigDecimal carteMontant, ModePaiement modePaiement, Long photoVersion, int version) {
    }

    public record PeriodeVue(Long id, StatutEmploi statutEmploi, LocalDate dateDebut, LocalDate dateFin, String poste,
                             Long directionId, String direction, String acte, String observations, int version) {
        static PeriodeVue de(PeriodeService p, Map<Long, String> directions) {
            return new PeriodeVue(p.getId(), p.getStatutEmploi(), p.getDateDebut(), p.getDateFin(), p.getPoste(),
                    p.getDirectionId(), p.getDirectionId() == null ? null : directions.get(p.getDirectionId()),
                    p.getActe(), p.getObservations(), p.getVersion());
        }
    }

    public record PieceVue(Long id, CategoriePiece categorie, String libelle, String nomFichier, String typeMime,
                           long taille, Instant ajouteeLe, LocalDate dateDocument, String reference) {
        static PieceVue de(PieceJointe p) {
            return new PieceVue(p.getId(), p.getCategorie(), p.getLibelle(), p.getNomFichier(), p.getTypeMime(),
                    p.getTaille(), p.getCreeLe(), p.getDateDocument(), p.getReference());
        }
    }

    public record DossierVue(AgentDetail agent, List<PeriodeVue> periodes, Anciennete anciennete, boolean modifiable,
                             boolean remunerationMasquee) {
    }

    /** Le dossier complet, avec les libellés des entités et de la commune. */
    private DossierVue vue(DossierService.Dossier d) {
        Map<Long, String> noms = nomsDirections();
        Agent a = d.agent();
        String compte = Optional.ofNullable(a.getUtilisateurId()).flatMap(utilisateurs::findById)
                .map(Utilisateur::getIdentifiant).orElse(null);
        // « Voir comme cet agent » : l'administrateur n'a pas à connaître la rémunération (RG-20).
        boolean masquee = DossierService.remunerationMasquee();
        CommuneVue commune = Optional.ofNullable(a.getCommuneNaissanceId()).flatMap(communes::findById)
                .map(CommuneVue::de).orElse(null);
        AgentDetail detail = new AgentDetail(a.getId(), a.getMatricule(), a.getNom(), a.getPrenom(), a.getSexe(),
                a.getDateNaissance(), a.getLieuNaissance(), commune, a.getNif(), a.getNinu(), a.getEtatCivil(),
                a.getTelephone(), a.getCourriel(),
                a.getAdresse(), a.getPersonneAPrevenir(), a.getTelephoneUrgence(), a.getPoste(), a.getDirectionId(),
                noms.get(a.getDirectionId()), a.getStatutEmploi(), a.getDateEntree(), a.getStatut(), a.getDateDepart(),
                a.getMotifDepart(), a.getObservationsDepart(), a.getDepartClotureLe(), a.getUtilisateurId(), compte,
                a.getNiveauEtude(), a.getDiplome(), a.getCongeAnnuelContrat(), a.getDateContrat(), a.getDateFinContrat(), a.getBanqueCode(),
                nomBanque(a.getBanqueCode()),
                a.getNumeroCompte(), masquee ? null : a.getSalaireMensuel(),
                masquee ? List.of() : a.getPrimes(), masquee ? null : a.getCarteNumero(),
                masquee ? null : a.getCarteBanqueCode(), masquee ? null : nomBanque(a.getCarteBanqueCode()),
                masquee ? null : a.getCarteMontant(), a.getModePaiement(), photos.version(a.getId()),
                a.getVersion());
        return new DossierVue(detail, d.periodes().stream().map(p -> PeriodeVue.de(p, noms)).toList(),
                d.anciennete(), d.modifiable(), masquee);
    }

    private String nomBanque(String code) {
        return code == null ? null : banques.findById(code).map(Banque::getLibelle).orElse(null);
    }

    private Map<Long, String> nomsDirections() {
        Map<Long, String> m = new HashMap<>();
        directions.findAll().forEach((Direction d) -> m.put(d.getId(), d.getLibelle()));
        return m;
    }
}
