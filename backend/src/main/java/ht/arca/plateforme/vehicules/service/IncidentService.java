package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.IncidentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.PhotoIncidentDepot;
import ht.arca.plateforme.vehicules.domaine.AssuranceIncident;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.IncidentVehicule;
import ht.arca.plateforme.vehicules.domaine.PhotoIncident;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeIncident;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Accidents et pannes (Orelus, 23 déc. 2026). Celui qui utilise le véhicule les déclare avec ses photos ; la
 * logistique suit la déclaration à l'assurance, la réparation et le coût.
 */
@Service
public class IncidentService {

    static final int PHOTOS_MAX = 20;
    private static final Set<String> TYPES_ACCEPTES = Set.of("image/jpeg", "image/png", "application/pdf");

    private final IncidentVehiculeDepot depot;
    private final PhotoIncidentDepot photos;
    private final StockageFichiers stockage;
    private final VehiculeService vehicules;
    private final SignalementService signalements;
    private final EntretienVehiculeService entretiens;
    private final AgentDepot agents;
    private final ParcService parc;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;

    public IncidentService(IncidentVehiculeDepot depot, PhotoIncidentDepot photos, StockageFichiers stockage, VehiculeService vehicules,
                           SignalementService signalements, EntretienVehiculeService entretiens, AgentDepot agents, ParcService parc,
                           DroitsService droits, NotificationService notifications, JournalAudit audit) {
        this.depot = depot;
        this.photos = photos;
        this.stockage = stockage;
        this.vehicules = vehicules;
        this.signalements = signalements;
        this.entretiens = entretiens;
        this.agents = agents;
        this.parc = parc;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
    }

    /** {@code conducteurNom} : chauffeur sans dossier dans SIGA. {@code immobilise} : le véhicule ne peut plus rouler. */
    public record SaisieIncident(TypeIncident type, LocalDate date, String lieu, Long conducteurId, String conducteurNom,
                                 String circonstances, String degats, String tiers, Boolean immobilise, Integer version) {
    }

    /** Ce que suit la logistique ; {@code cout} : frais autres que la réparation liée. */
    public record SaisieSuivi(AssuranceIncident assurance, LocalDate declareeLe, String referenceAssurance, BigDecimal indemnite,
                              BigDecimal cout, Integer version) {
    }

    public record SaisieReparation(LocalDate date, String garage, String travaux, Boolean enCours) {
    }

    public record Fichier(PhotoIncident photo, Resource contenu) {
    }

    /** Tous les incidents, ou ceux d'un véhicule, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public List<IncidentVehicule> lister(Long vehiculeId) {
        parc.exigerConsultation();
        return vehiculeId == null ? depot.findAllByOrderByDateDescIdDesc() : depot.findByVehiculeIdOrderByDateDescIdDesc(vehiculeId);
    }

    /** Ceux que l'agent connecté a déclarés. */
    @Transactional(readOnly = true)
    public List<IncidentVehicule> miens() {
        return depot.findByCreeParOrderByDateDescIdDesc(moi());
    }

    @Transactional(readOnly = true)
    public List<PhotoIncident> photos(List<Long> incidents) {
        return incidents.isEmpty() ? List.of() : photos.findByIncidentIdInOrderById(incidents);
    }

    @Transactional
    public IncidentVehicule declarer(Long vehiculeId, SaisieIncident s) {
        boolean gere = parc.peutGerer();
        if (!gere && !signalements.utilise(vehiculeId)) {
            throw ErreurMetier.introuvable("Véhicule introuvable.");
        }
        Vehicule v = vehicules.enUsage(vehiculeId);
        IncidentVehicule i = new IncidentVehicule(vehiculeId);
        remplir(i, s);
        if (!gere) {
            // Celui qui déclare conduisait, sauf s'il donne un autre nom.
            Agent agent = vehicules.moi();
            i.setConducteurId(i.getConducteurNom() != null || agent == null ? null : agent.getId());
        }
        i = depot.save(i);
        boolean arrete = Boolean.TRUE.equals(s.immobilise());
        if (arrete && v.getStatut() == StatutVehicule.EN_SERVICE) {
            v.setStatut(StatutVehicule.HORS_SERVICE);
        }
        tracer(ActionAudit.CREATION, libelle(i, v), i);
        Set<Long> comptes = new LinkedHashSet<>(parc.gestionnaires());
        comptes.remove(moi());
        notifications.notifierTous(comptes, Module.VEHICULES, "INCIDENT_VEHICULE", libelle(i, v),
                (arrete ? "Le véhicule ne peut plus rouler. " : "") + i.getCirconstances(), "/vehicules/incidents");
        return i;
    }

    @Transactional
    public IncidentVehicule modifier(Long id, SaisieIncident s) {
        IncidentVehicule i = ouvert(id);
        Saisies.verifierVersion(IncidentVehicule.class, i.getVersion(), s.version());
        remplir(i, s);
        tracer(ActionAudit.MODIFICATION, libelle(i), i);
        return depot.saveAndFlush(i);
    }

    @Transactional
    public IncidentVehicule suivre(Long id, SaisieSuivi s) {
        IncidentVehicule i = ouvert(id);
        Saisies.verifierVersion(IncidentVehicule.class, i.getVersion(), s.version());
        if (i.getType() == TypeIncident.ACCIDENT) {
            i.setAssurance(Saisies.present(s.assurance(), "Assurance"));
            boolean declaree = s.assurance() == AssuranceIncident.DECLAREE;
            LocalDate jour = !declaree ? null
                    : Saisies.pasFuture(Saisies.present(s.declareeLe(), "Date de la déclaration"), droits.aujourdhui(), "Date de la déclaration");
            if (jour != null && jour.isBefore(i.getDate())) {
                throw new ErreurMetier("DATES_INVALIDES", "La déclaration ne peut pas précéder l'accident.");
            }
            i.setDeclareeLe(jour);
            i.setReferenceAssurance(declaree ? Saisies.texte(s.referenceAssurance(), 100, "Numéro de dossier") : null);
            i.setIndemnite(declaree ? Saisies.montant(s.indemnite(), "Somme remboursée") : null);
        }
        i.setCout(Saisies.montant(s.cout(), "Autres frais"));
        tracer(ActionAudit.MODIFICATION, "Suivi : " + libelle(i), i);
        return depot.saveAndFlush(i);
    }

    /** Crée la réparation dans les entretiens du véhicule : son coût y reste, il n'est pas saisi deux fois. */
    @Transactional
    public IncidentVehicule reparer(Long id, SaisieReparation s) {
        IncidentVehicule i = ouvert(id);
        if (i.getEntretienId() != null) {
            throw new ErreurMetier("REPARATION_EXISTANTE", "La réparation est déjà enregistrée dans les entretiens du véhicule.");
        }
        EntretienVehicule e = entretiens.creer(i.getVehiculeId(), new EntretienVehiculeService.SaisieEntretien(TypeEntretien.REPARATION,
                s.date(), null, s.garage(), s.travaux(), s.enCours(), null));
        i.setEntretienId(e.getId());
        tracer(ActionAudit.MODIFICATION, "Réparation : " + libelle(i), i);
        return depot.saveAndFlush(i);
    }

    @Transactional
    public IncidentVehicule clore(Long id, String suite) {
        IncidentVehicule i = ouvert(id);
        if (i.getAssurance() == AssuranceIncident.A_DECLARER) {
            throw new ErreurMetier("ASSURANCE_A_DECLARER", "Indiquez d'abord où en est la déclaration à l'assurance.");
        }
        i.clore(Saisies.obligatoire(suite, 1000, "Suite donnée"), droits.aujourdhui());
        tracer(ActionAudit.MODIFICATION, "Clôture : " + libelle(i), i);
        if (i.getCreePar() != null && !i.getCreePar().equals(moi())) {
            notifications.notifier(i.getCreePar(), Module.VEHICULES, "INCIDENT_CLOS", "Dossier clos : " + libelle(i), i.getSuite(),
                    "/vehicules/mes-missions");
        }
        return depot.saveAndFlush(i);
    }

    @Transactional
    public IncidentVehicule rouvrir(Long id) {
        parc.exigerGestion();
        IncidentVehicule i = trouver(id);
        if (i.getClosLe() == null) {
            throw new ErreurMetier("DEJA_OUVERT", "Ce dossier est déjà ouvert.");
        }
        i.rouvrir();
        tracer(ActionAudit.MODIFICATION, "Réouverture : " + libelle(i), i);
        return depot.saveAndFlush(i);
    }

    /** Déclaration faite par erreur ; la réparation liée, s'il y en a une, reste dans les entretiens. */
    @Transactional
    public void supprimer(Long id) {
        IncidentVehicule i = ouvert(id);
        List<PhotoIncident> jointes = photos(List.of(id));
        photos.deleteAll(jointes);
        photos.flush();
        depot.delete(i);
        apresValidation(() -> jointes.forEach(p -> stockage.supprimer(p.getChemin())));
        tracer(ActionAudit.ANNULATION, "Suppression : " + libelle(i), i);
    }

    // Photos -------------------------------------------------------------------------------------

    @Transactional
    public PhotoIncident joindre(Long id, String nom, String typeMime, InputStream contenu) {
        IncidentVehicule i = lisible(id);
        if (!parc.peutGerer() && !moi().equals(i.getCreePar())) {
            throw ErreurMetier.interdit("Seul le gestionnaire du parc peut faire cette action.");
        }
        exigerOuvert(i);
        if (typeMime == null || !TYPES_ACCEPTES.contains(typeMime)) {
            throw new ErreurMetier("TYPE_REFUSE", "Format accepté : photo JPEG ou PNG, ou PDF.");
        }
        if (photos.countByIncidentId(id) >= PHOTOS_MAX) {
            throw new ErreurMetier("TROP_DE_PHOTOS", PHOTOS_MAX + " photos au plus par dossier.");
        }
        StockageFichiers.Ecrit e = stockage.ecrire("vehicules/" + i.getVehiculeId(), contenu);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int statut) {
                if (statut != STATUS_COMMITTED) {
                    stockage.supprimer(e.chemin());
                }
            }
        });
        if (e.taille() == 0) {
            throw new ErreurMetier("FICHIER_VIDE", "Le fichier est vide.");
        }
        PhotoIncident p = photos.save(new PhotoIncident(id, nettoyer(nom), typeMime, e.taille(), e.empreinte(), e.chemin()));
        tracer(ActionAudit.MODIFICATION, "Photo ajoutée : " + libelle(i), i);
        return p;
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long id, Long photoId) {
        lisible(id);
        PhotoIncident p = photo(id, photoId);
        return new Fichier(p, stockage.lire(p.getChemin()));
    }

    @Transactional
    public void retirerPhoto(Long id, Long photoId) {
        IncidentVehicule i = ouvert(id);
        PhotoIncident p = photo(id, photoId);
        photos.delete(p);
        apresValidation(() -> stockage.supprimer(p.getChemin()));
        tracer(ActionAudit.MODIFICATION, "Photo retirée : " + libelle(i), i);
    }

    // Outils -------------------------------------------------------------------------------------

    private void remplir(IncidentVehicule i, SaisieIncident s) {
        TypeIncident type = Saisies.present(s.type(), "Accident ou panne");
        if (type != i.getType()) {
            i.setAssurance(type == TypeIncident.ACCIDENT ? AssuranceIncident.A_DECLARER : null);
            i.setDeclareeLe(null);
            i.setReferenceAssurance(null);
            i.setIndemnite(null);
        }
        i.setType(type);
        LocalDate date = Saisies.pasFuture(Saisies.present(s.date(), "Date"), droits.aujourdhui(), "Date");
        if (i.getDeclareeLe() != null && i.getDeclareeLe().isBefore(date)) {
            throw new ErreurMetier("DATES_INVALIDES", "La déclaration à l'assurance ne peut pas précéder l'accident.");
        }
        i.setDate(date);
        i.setLieu(Saisies.texte(s.lieu(), 200, "Lieu"));
        i.setConducteurNom(Saisies.texte(s.conducteurNom(), 150, "Nom du chauffeur"));
        if (s.conducteurId() != null && !agents.existsById(s.conducteurId())) {
            throw new ErreurMetier("AGENT_INCONNU", "Chauffeur inconnu.");
        }
        i.setConducteurId(i.getConducteurNom() == null ? s.conducteurId() : null);
        i.setCirconstances(Saisies.obligatoire(s.circonstances(), 2000, "Ce qui s'est passé"));
        i.setDegats(type == TypeIncident.ACCIDENT ? Saisies.obligatoire(s.degats(), 2000, "Dégâts") : Saisies.texte(s.degats(), 2000, "Dégâts"));
        i.setTiers(type == TypeIncident.ACCIDENT ? Saisies.texte(s.tiers(), 500, "Autre véhicule ou personne") : null);
    }

    /** Dossier que le gestionnaire peut changer. */
    private IncidentVehicule ouvert(Long id) {
        parc.exigerGestion();
        IncidentVehicule i = trouver(id);
        exigerOuvert(i);
        return i;
    }

    private static void exigerOuvert(IncidentVehicule i) {
        if (i.getClosLe() != null) {
            throw new ErreurMetier("DOSSIER_CLOS", "Ce dossier est clos : rouvrez-le pour le changer.");
        }
    }

    private IncidentVehicule lisible(Long id) {
        IncidentVehicule i = trouver(id);
        if (!parc.peutConsulter() && !Objects.equals(moi(), i.getCreePar())) {
            throw ErreurMetier.introuvable("Dossier introuvable.");
        }
        return i;
    }

    private IncidentVehicule trouver(Long id) {
        return depot.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Dossier introuvable."));
    }

    private PhotoIncident photo(Long id, Long photoId) {
        return photos.findById(photoId).filter(p -> p.getIncidentId().equals(id))
                .orElseThrow(() -> ErreurMetier.introuvable("Photo introuvable."));
    }

    private static Long moi() {
        return CloisonnementService.utilisateurCourant().id();
    }

    private static String nettoyer(String nom) {
        String n = nom == null ? "" : nom.replaceAll("[\\\\/]", "_").replaceAll("[\\p{Cntrl}\"]", "").trim();
        return n.isEmpty() ? "photo" : n.length() > 255 ? n.substring(n.length() - 255) : n;
    }

    /** Un fichier ne s'efface qu'une fois la suppression validée en base. */
    private static void apresValidation(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private String libelle(IncidentVehicule i) {
        return libelle(i, vehicules.trouver(i.getVehiculeId()));
    }

    private static String libelle(IncidentVehicule i, Vehicule v) {
        return (i.getType() == TypeIncident.ACCIDENT ? "Accident" : "Panne") + " du " + Saisies.dateFr(i.getDate()) + ", " + v.getLibelle();
    }

    private void tracer(ActionAudit action, String resume, IncidentVehicule i) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite("incident_vehicule", i.getId()).construire());
    }
}
