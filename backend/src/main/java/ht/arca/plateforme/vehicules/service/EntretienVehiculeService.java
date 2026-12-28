package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.DemandeReparationDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.PieceEntretienDepot;
import ht.arca.plateforme.vehicules.depot.RemplacementPieceDepot;
import ht.arca.plateforme.vehicules.domaine.DemandeReparation;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.NatureAchat;
import ht.arca.plateforme.vehicules.domaine.OrigineReleve;
import ht.arca.plateforme.vehicules.domaine.PositionPneu;
import ht.arca.plateforme.vehicules.domaine.RemplacementPiece;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.TypeEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeRemplacement;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Suivi technique d'un véhicule : entretiens et réparations (VEH-04, D-45), pièces changées (VEH-07,
 * D-46), assurance et autres documents (VEH-05).
 */
@Service
public class EntretienVehiculeService {

    private final EntretienVehiculeDepot entretiens;
    private final PieceEntretienDepot pieces;
    private final RemplacementPieceDepot remplacements;
    private final DocumentVehiculeDepot documents;
    private final ScanDocumentService scans;
    private final DemandeVehiculeDepot demandes;
    private final DemandeReparationDepot reparations;
    private final VehiculeService vehicules;
    private final ParcService parc;
    private final DroitsService droits;
    private final ConservationFactures factures;
    private final JournalAudit audit;
    private final Clock horloge;
    private final ZoneId fuseau;

    public EntretienVehiculeService(EntretienVehiculeDepot entretiens, PieceEntretienDepot pieces,
                                    RemplacementPieceDepot remplacements, DocumentVehiculeDepot documents,
                                    ScanDocumentService scans,
                                    DemandeVehiculeDepot demandes, DemandeReparationDepot reparations,
                                    VehiculeService vehicules, ParcService parc,
                                    DroitsService droits, ConservationFactures factures, JournalAudit audit, Clock horloge,
                                    @Value("${arca.fuseau-affichage}") String fuseau) {
        this.entretiens = entretiens;
        this.pieces = pieces;
        this.remplacements = remplacements;
        this.documents = documents;
        this.scans = scans;
        this.demandes = demandes;
        this.reparations = reparations;
        this.vehicules = vehicules;
        this.parc = parc;
        this.droits = droits;
        this.factures = factures;
        this.audit = audit;
        this.horloge = horloge;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** {@code enCours} : le véhicule est déjà au garage (panne) ; sinon l'entretien est planifié. */
    public record SaisieEntretien(TypeEntretien type, LocalDate dateDebut, LocalDate dateFinPrevue, String garage,
                                  String travaux, Boolean enCours, Integer version) {
    }

    /** Ce que le garage rend avec le véhicule, dont la prochaine échéance qu'il fixe (D-45). */
    public record SaisieFin(LocalDate dateFin, Integer kilometrage, String travaux, BigDecimal cout,
                            Integer prochainKilometrage, LocalDate prochaineDate) {
    }

    public record SaisieRemplacement(TypeRemplacement type, PositionPneu position, LocalDate date, Integer kilometrage,
                                     String reference, String fournisseur, BigDecimal cout, Integer prochainKilometrage,
                                     LocalDate prochaineDate, Integer version, String designation, Integer quantite) {
    }

    public record SaisieDocument(TypeDocument type, String numero, String organisme, LocalDate dateDebut,
                                 LocalDate dateEcheance, BigDecimal montant, String observations, Integer version) {
    }

    // Entretiens ---------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<EntretienVehicule> entretiens(Long vehiculeId) {
        vehicules.visible(vehiculeId);
        return entretiens.findByVehiculeIdOrderByDateDebutDescIdDesc(vehiculeId);
    }

    /** Demande de réparation de chaque entretien qui en a une. */
    @Transactional(readOnly = true)
    public Map<Long, Long> demandesDeReparation(Long vehiculeId) {
        return reparations.findByVehiculeIdAndEntretienIdIsNotNull(vehiculeId).stream()
                .collect(Collectors.toMap(DemandeReparation::getEntretienId, DemandeReparation::getId));
    }

    /** Une réparation commence par une demande (Orelus, 23 déc. 2026) : voir {@link ReparationService}. */
    @Transactional
    public EntretienVehicule creer(Long vehiculeId, SaisieEntretien s) {
        if (s.type() == TypeEntretien.REPARATION) {
            throw new ErreurMetier("PASSER_PAR_UNE_DEMANDE", "Une réparation passe par une demande de réparation.");
        }
        return ouvrir(vehiculeId, s);
    }

    /** Ouvre un entretien, prévu ou déjà commencé ; sert aussi à la réparation accordée sur demande. */
    @Transactional
    EntretienVehicule ouvrir(Long vehiculeId, SaisieEntretien s) {
        parc.verrouillerReservations();
        Vehicule v = vehicules.modifiable(vehiculeId);
        EntretienVehicule e = new EntretienVehicule(vehiculeId);
        e.setStatut(StatutEntretien.PLANIFIE);
        decrire(e, s);
        if (Boolean.TRUE.equals(s.enCours())) {
            entrerAuGarage(e, v, s.dateDebut());
        } else {
            exigerPeriodeLibre(e);
        }
        e = entretiens.save(e);
        tracer(ActionAudit.CREATION, "Entretien du véhicule " + v.getLibelle(), "entretien_vehicule", e.getId());
        return e;
    }

    /** Corrige un entretien non terminé ; une réparation passe toujours par une demande. */
    @Transactional
    public EntretienVehicule modifier(Long id, SaisieEntretien s) {
        parc.verrouillerReservations();
        EntretienVehicule e = gere(id);
        Saisies.verifierVersion(EntretienVehicule.class, e.getVersion(), s.version());
        if (e.getStatut() == StatutEntretien.TERMINE) {
            throw new ErreurMetier("ENTRETIEN_TERMINE", "Cet entretien est terminé.");
        }
        exigerSansDemande(id);
        if (s.type() == TypeEntretien.REPARATION && e.getType() != TypeEntretien.REPARATION) {
            throw new ErreurMetier("PASSER_PAR_UNE_DEMANDE", "Une réparation passe par une demande de réparation.");
        }
        decrire(e, s);
        if (e.getStatut() == StatutEntretien.PLANIFIE) {
            exigerPeriodeLibre(e);
        } else {
            Saisies.pasFuture(e.getDateDebut(), droits.aujourdhui(), "Entrée au garage");
        }
        tracer(ActionAudit.MODIFICATION, "Entretien n° " + id, "entretien_vehicule", id);
        return entretiens.saveAndFlush(e);
    }

    /** Le véhicule entre au garage : il n'est plus disponible. */
    @Transactional
    public EntretienVehicule demarrer(Long id) {
        parc.verrouillerReservations();
        EntretienVehicule e = gere(id);
        if (e.getStatut() != StatutEntretien.PLANIFIE) {
            throw new ErreurMetier("DEJA_COMMENCE", "Cet entretien a déjà commencé.");
        }
        Vehicule v = vehicules.modifiable(e.getVehiculeId());
        entrerAuGarage(e, v, droits.aujourdhui());
        if (e.getDateFinPrevue() != null && e.getDateFinPrevue().isBefore(e.getDateDebut())) {
            e.setDateFinPrevue(null);
        }
        tracer(ActionAudit.MODIFICATION, "Entrée au garage du véhicule " + v.getLibelle(), "entretien_vehicule", id);
        return entretiens.saveAndFlush(e);
    }

    @Transactional
    public EntretienVehicule terminer(Long id, SaisieFin s) {
        exigerSansDemande(id);
        return sortir(id, s);
    }

    /** Termine l'entretien et note le compteur à la sortie du garage. */
    @Transactional
    EntretienVehicule sortir(Long id, SaisieFin s) {
        EntretienVehicule e = gere(id);
        if (e.getStatut() != StatutEntretien.EN_COURS) {
            throw new ErreurMetier("PAS_EN_COURS", "Indiquez d'abord que le véhicule est au garage.");
        }
        Vehicule v = vehicules.modifiable(e.getVehiculeId());
        LocalDate fin = Saisies.pasFuture(s.dateFin() == null ? droits.aujourdhui() : s.dateFin(), droits.aujourdhui(), "Sortie du garage");
        if (fin.isBefore(e.getDateDebut())) {
            throw new ErreurMetier("DATES_INVALIDES", "La sortie du garage ne peut pas précéder l'entrée.");
        }
        vehicules.avancer(v, s.kilometrage(), fin, OrigineReleve.ENTRETIEN);
        e.setStatut(StatutEntretien.TERMINE);
        e.setDateFin(fin);
        e.setKilometrage(v.getKilometrage());
        if (s.travaux() != null && !s.travaux().isBlank()) {
            e.setTravaux(Saisies.obligatoire(s.travaux(), 2000, "Travaux"));
        }
        e.setCout(Saisies.montant(s.cout(), "Coût"));
        e.setProchainKilometrage(prochain(s.prochainKilometrage(), v.getKilometrage()));
        e.setProchaineDate(prochaine(s.prochaineDate(), fin));
        entretiens.flush();
        if (v.getStatut() == StatutVehicule.EN_ENTRETIEN
                && entretiens.findByVehiculeIdAndStatutIn(v.getId(), List.of(StatutEntretien.EN_COURS)).isEmpty()) {
            v.sortirDuGarage();
        }
        tracer(ActionAudit.MODIFICATION, "Fin d'entretien du véhicule " + v.getLibelle(), "entretien_vehicule", id);
        return entretiens.saveAndFlush(e);
    }

    /** Supprime un entretien prévu, si aucune pièce n'a été demandée au Stock. */
    @Transactional
    public void supprimer(Long id) {
        EntretienVehicule e = gere(id);
        if (e.getStatut() != StatutEntretien.PLANIFIE) {
            throw new ErreurMetier("DEJA_COMMENCE", "Seul un entretien prévu peut être supprimé.");
        }
        if (pieces.existsByEntretienId(id)) {
            throw new ErreurMetier("PIECES_DEMANDEES", "Des pièces ont été demandées au Stock pour cet entretien.");
        }
        entretiens.delete(e);
        tracer(ActionAudit.ANNULATION, "Suppression de l'entretien prévu n° " + id, "entretien_vehicule", id);
    }

    private void exigerSansDemande(Long id) {
        if (reparations.existsByEntretienId(id)) {
            throw new ErreurMetier("PASSER_PAR_LA_DEMANDE", "Cette réparation se suit dans sa demande de réparation.");
        }
    }

    /** Entretien d'un véhicule que l'agent connecté gère. */
    EntretienVehicule gere(Long id) {
        parc.exigerGestion();
        return trouver(id);
    }

    EntretienVehicule trouver(Long id) {
        return entretiens.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Entretien introuvable."));
    }

    /** Met le véhicule au garage, sauf s'il est en mission. */
    private void entrerAuGarage(EntretienVehicule e, Vehicule v, LocalDate jour) {
        if (demandes.findByVehiculeIdAndStatut(v.getId(), StatutDemandeVehicule.ATTRIBUEE)
                .stream().anyMatch(d -> d.enMission(horloge.instant()))) {
            throw new ErreurMetier("EN_MISSION", "Ce véhicule est en mission : enregistrez d'abord son retour.");
        }
        e.setDateDebut(Saisies.pasFuture(jour, droits.aujourdhui(), "Entrée au garage"));
        e.setStatut(StatutEntretien.EN_COURS);
        v.setStatut(StatutVehicule.EN_ENTRETIEN);
    }

    /** Contrôle les dates et reporte la saisie sur l'entretien. */
    private void decrire(EntretienVehicule e, SaisieEntretien s) {
        e.setType(Saisies.present(s.type(), "Type d'entretien"));
        e.setDateDebut(Saisies.present(s.dateDebut(), "Date"));
        if (s.dateFinPrevue() != null && s.dateFinPrevue().isBefore(s.dateDebut())) {
            throw new ErreurMetier("DATES_INVALIDES", "La fin prévue ne peut pas précéder le début.");
        }
        e.setDateFinPrevue(s.dateFinPrevue());
        e.setGarage(Saisies.texte(s.garage(), 150, "Garage"));
        e.setTravaux(Saisies.obligatoire(s.travaux(), 2000, "Travaux"));
    }

    /** RG-29, dans l'autre sens : pas d'entretien prévu pendant une mission déjà attribuée. */
    private void exigerPeriodeLibre(EntretienVehicule e) {
        LocalDate fin = e.getDateFinPrevue() == null ? e.getDateDebut() : e.getDateFinPrevue();
        Instant du = e.getDateDebut().atStartOfDay(fuseau).toInstant();
        Instant au = fin.plusDays(1).atStartOfDay(fuseau).toInstant();
        List<DemandeVehicule> missions = demandes.occupantVehicule(e.getVehiculeId(), du, au, du);
        if (!missions.isEmpty()) {
            throw new ErreurMetier("MISSION_PREVUE", "Ce véhicule est attribué à la mission à "
                    + missions.getFirst().getDestination() + " à ces dates : choisissez une autre date.");
        }
    }

    /** Le prochain kilométrage doit dépasser le kilométrage actuel. */
    private static Integer prochain(Integer km, Integer actuel) {
        Saisies.entre(km, 0, VehiculeService.KM_MAX, "Prochain kilométrage");
        if (km != null && actuel != null && km <= actuel) {
            throw new ErreurMetier("PROCHAIN_INVALIDE", "Le prochain kilométrage doit dépasser " + actuel + " km.");
        }
        return km;
    }

    /** La prochaine date doit suivre l'entretien. */
    private static LocalDate prochaine(LocalDate prochaine, LocalDate depuis) {
        if (prochaine != null && !prochaine.isAfter(depuis)) {
            throw new ErreurMetier("PROCHAIN_INVALIDE", "La prochaine date doit suivre le " + Saisies.dateFr(depuis) + ".");
        }
        return prochaine;
    }

    // Pièces changées ----------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<RemplacementPiece> remplacements(Long vehiculeId) {
        vehicules.visible(vehiculeId);
        return remplacements.findByVehiculeIdOrderByDateDescIdDesc(vehiculeId);
    }

    /** Enregistre une pièce changée sur le véhicule. */
    @Transactional
    public RemplacementPiece ajouterRemplacement(Long vehiculeId, SaisieRemplacement s) {
        vehicules.modifiable(vehiculeId);
        RemplacementPiece r = new RemplacementPiece(vehiculeId);
        remplir(r, s);
        r = remplacements.save(r);
        tracer(ActionAudit.CREATION, libelle(r), "remplacement_piece", r.getId());
        return r;
    }

    /** Corrige une pièce changée. */
    @Transactional
    public RemplacementPiece modifierRemplacement(Long id, SaisieRemplacement s) {
        RemplacementPiece r = remplacement(id);
        Saisies.verifierVersion(RemplacementPiece.class, r.getVersion(), s.version());
        remplir(r, s);
        tracer(ActionAudit.MODIFICATION, libelle(r), "remplacement_piece", id);
        return remplacements.saveAndFlush(r);
    }

    /** Supprime une pièce changée, sauf si une facture y est jointe. */
    @Transactional
    public void supprimerRemplacement(Long id) {
        RemplacementPiece r = remplacement(id);
        factures.exigerSansFacture(NatureAchat.PIECE, id);
        remplacements.delete(r);
        tracer(ActionAudit.ANNULATION, "Suppression : " + libelle(r), "remplacement_piece", id);
    }

    /** Pièce changée, si l'utilisateur gère le parc et si le véhicule n'est pas réformé. */
    private RemplacementPiece remplacement(Long id) {
        parc.exigerGestion();
        RemplacementPiece r = remplacements.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Remplacement introuvable."));
        vehicules.modifiable(r.getVehiculeId());
        return r;
    }

    /** Reporte la saisie : la position ne vaut que pour un pneu, le nom que pour une autre pièce. */
    private void remplir(RemplacementPiece r, SaisieRemplacement s) {
        r.setType(Saisies.present(s.type(), "Pièce remplacée"));
        r.setPosition(s.type() == TypeRemplacement.PNEU ? Saisies.present(s.position(), "Position du pneu") : null);
        r.setDesignation(switch (s.type()) {
            case BATTERIE, PNEU -> null;
            case AUTRE -> Saisies.obligatoire(s.designation(), 100, "Nom de la pièce");
            default -> Saisies.texte(s.designation(), 100, "Précision");
        });
        Saisies.entre(s.quantite(), 1, 100, "Quantité");
        r.setQuantite(s.quantite() == null || s.type() == TypeRemplacement.PNEU ? 1 : s.quantite());
        r.setDate(Saisies.pasFuture(Saisies.present(s.date(), "Date"), droits.aujourdhui(), "Date"));
        r.setKilometrage(Saisies.entre(s.kilometrage(), 0, VehiculeService.KM_MAX, "Kilométrage"));
        r.setReference(Saisies.texte(s.reference(), 100, "Référence"));
        r.setFournisseur(Saisies.texte(s.fournisseur(), 150, "Fournisseur"));
        r.setCout(Saisies.montant(s.cout(), "Coût"));
        r.setProchainKilometrage(prochain(s.prochainKilometrage(), s.kilometrage()));
        r.setProchaineDate(prochaine(s.prochaineDate(), s.date()));
    }

    private static String libelle(RemplacementPiece r) {
        return r.getLibelle() + " du " + Saisies.dateFr(r.getDate());
    }

    // Documents ----------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DocumentVehicule> documents(Long vehiculeId) {
        vehicules.visible(vehiculeId);
        return documents.findByVehiculeIdOrderByDateEcheanceDescIdDesc(vehiculeId);
    }

    /** Ajoute un papier au véhicule. */
    @Transactional
    public DocumentVehicule ajouterDocument(Long vehiculeId, SaisieDocument s) {
        vehicules.modifiable(vehiculeId);
        DocumentVehicule d = new DocumentVehicule(vehiculeId);
        remplir(d, s);
        d = documents.save(d);
        tracer(ActionAudit.CREATION, "Document de véhicule : " + d.getType(), "document_vehicule", d.getId());
        return d;
    }

    /** Corrige un papier. */
    @Transactional
    public DocumentVehicule modifierDocument(Long id, SaisieDocument s) {
        DocumentVehicule d = document(id);
        Saisies.verifierVersion(DocumentVehicule.class, d.getVersion(), s.version());
        remplir(d, s);
        tracer(ActionAudit.MODIFICATION, "Document de véhicule : " + d.getType(), "document_vehicule", id);
        return documents.saveAndFlush(d);
    }

    /** Supprime un papier et ses scans, sauf si une facture y est jointe. */
    @Transactional
    public void supprimerDocument(Long id) {
        DocumentVehicule d = document(id);
        factures.exigerSansFacture(NatureAchat.PAPIER, id);
        scans.retirerTous(id);
        documents.delete(d);
        tracer(ActionAudit.ANNULATION, "Suppression du document de véhicule : " + d.getType(), "document_vehicule", id);
    }

    /** Papier, si l'utilisateur gère le parc et si le véhicule n'est pas réformé. */
    private DocumentVehicule document(Long id) {
        parc.exigerGestion();
        DocumentVehicule d = documents.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Document introuvable."));
        vehicules.modifiable(d.getVehiculeId());
        return d;
    }

    /** Contrôle les dates et reporte la saisie sur le papier. */
    private static void remplir(DocumentVehicule d, SaisieDocument s) {
        d.setType(Saisies.present(s.type(), "Type de document"));
        d.setNumero(Saisies.texte(s.numero(), 100, "Numéro"));
        d.setOrganisme(Saisies.texte(s.organisme(), 150, "Organisme"));
        LocalDate fin = Saisies.present(s.dateEcheance(), "Date d'échéance");
        if (s.dateDebut() != null && fin.isBefore(s.dateDebut())) {
            throw new ErreurMetier("DATES_INVALIDES", "L'échéance ne peut pas précéder le début.");
        }
        d.setDateDebut(s.dateDebut());
        d.setDateEcheance(fin);
        d.setMontant(Saisies.montant(s.montant(), "Montant"));
        d.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
    }

    private void tracer(ActionAudit action, String resume, String type, Long id) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite(type, id).construire());
    }
}
