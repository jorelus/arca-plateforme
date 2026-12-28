package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes;
import ht.arca.plateforme.vehicules.depot.DemandeReparationDepot;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.FactureDepot;
import ht.arca.plateforme.vehicules.depot.FichierReparationDepot;
import ht.arca.plateforme.vehicules.depot.IncidentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.MouvementReserveDepot;
import ht.arca.plateforme.vehicules.depot.RemplacementPieceDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.CategorieFichierReparation;
import ht.arca.plateforme.vehicules.domaine.DemandeReparation;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.Facture;
import ht.arca.plateforme.vehicules.domaine.FichierJoint;
import ht.arca.plateforme.vehicules.domaine.FichierReparation;
import ht.arca.plateforme.vehicules.domaine.NatureAchat;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.TypeEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeIncident;
import ht.arca.plateforme.vehicules.domaine.TypeMouvementReserve;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Factures de tous les achats et réparations du parc (Orelus, 28 déc. 2026), et ceux dont la facture manque. La
 * logistique les joint ; ceux qui voient le parc les consultent. Les bons donnés pour un véhicule n'ont pas de facture
 * à eux : c'est celle de l'achat du paquet.
 */
@Service
public class FactureService {

    static final int FACTURES_MAX = 10;

    private final FactureDepot depot;
    private final ConservationFactures conservation;
    private final FichiersJoints fichiers;
    private final FichierReparationDepot fichiersReparation;
    private final DemandeReparationDepot reparations;
    private final VehiculeDepot vehicules;
    private final BonsNumerotes lots;
    private final BonCarburantDepot bons;
    private final MouvementReserveDepot reserve;
    private final BienDepot biens;
    private final EntretienVehiculeDepot entretiens;
    private final RemplacementPieceDepot pieces;
    private final DocumentVehiculeDepot documents;
    private final IncidentVehiculeDepot incidents;
    private final ParcService parc;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final ZoneId fuseau;

    public FactureService(FactureDepot depot, ConservationFactures conservation, FichiersJoints fichiers,
                          FichierReparationDepot fichiersReparation, DemandeReparationDepot reparations, VehiculeDepot vehicules,
                          BonsNumerotes lots, BonCarburantDepot bons, MouvementReserveDepot reserve, BienDepot biens, EntretienVehiculeDepot entretiens,
                          RemplacementPieceDepot pieces, DocumentVehiculeDepot documents, IncidentVehiculeDepot incidents,
                          ParcService parc, DroitsService droits, JournalAudit audit,
                          @Value("${arca.fuseau-affichage}") String fuseau) {
        this.depot = depot;
        this.conservation = conservation;
        this.fichiers = fichiers;
        this.fichiersReparation = fichiersReparation;
        this.reparations = reparations;
        this.vehicules = vehicules;
        this.lots = lots;
        this.bons = bons;
        this.reserve = reserve;
        this.biens = biens;
        this.entretiens = entretiens;
        this.pieces = pieces;
        this.documents = documents;
        this.incidents = incidents;
        this.parc = parc;
        this.droits = droits;
        this.audit = audit;
        this.fuseau = ZoneId.of(fuseau);
    }

    /**
     * {@code objetId} : la demande pour une réparation. {@code pour} : véhicule ou génératrice, vide pour un paquet de bons.
     * {@code numero} : référence du papier ou de la facture, si elle est saisie.
     */
    public record Achat(NatureAchat nature, Long objetId, LocalDate date, Long vehiculeId, String pour, String objet, String fournisseur,
                        String numero, BigDecimal montant, List<? extends FichierJoint> factures) {
    }

    public record Fichier(Facture infos, Resource contenu) {
    }

    /** Achats de la période, du plus récent au plus ancien, avec ou sans facture ; un véhicule précis ou tout le parc. */
    @Transactional(readOnly = true)
    public List<Achat> achats(LocalDate du, LocalDate au, Long vehiculeId) {
        parc.exigerConsultation();
        return tous().stream()
                .filter(a -> !a.factures().isEmpty() || aFacturer(a))
                .filter(a -> !a.date().isBefore(du) && !a.date().isAfter(au))
                .filter(a -> vehiculeId == null || vehiculeId.equals(a.vehiculeId()))
                .sorted(Comparator.comparing(Achat::date).thenComparing(Achat::objetId).reversed()).toList();
    }

    /** Nombre d'achats sans facture sur les douze derniers mois, pour l'accueil. */
    @Transactional(readOnly = true)
    public long manquantes() {
        LocalDate jour = droits.aujourdhui();
        return achats(jour.minusYears(1), jour, null).stream().filter(a -> a.factures().isEmpty()).count();
    }

    /** Ajoute une facture à un achat : la logistique seulement, et seulement si l'achat existe. */
    @Transactional
    public Facture joindre(NatureAchat nature, Long objetId, String nom, String typeMime, InputStream contenu) {
        parc.exigerGestion();
        if (nature == NatureAchat.REPARATION) {
            throw new ErreurMetier("PASSER_PAR_LA_DEMANDE", "La facture d'une réparation se joint à sa demande.");
        }
        // Passer par la liste vérifie que l'achat existe et qu'il est fait (entretien terminé, bon non annulé).
        Achat a = tous().stream().filter(x -> x.nature() == nature && x.objetId().equals(objetId)).findFirst()
                .orElseThrow(() -> ErreurMetier.introuvable("Achat introuvable, ou pas encore fait."));
        if (a.factures().size() >= FACTURES_MAX) {
            throw new ErreurMetier("TROP_DE_FICHIERS", FACTURES_MAX + " fichiers au plus par achat.");
        }
        StockageFichiers.Ecrit e = fichiers.ecrire("vehicules/factures", typeMime, contenu);
        Facture f = depot.save(new Facture(nature, objetId, FichiersJoints.nettoyer(nom, "facture"), typeMime, e.taille(), e.empreinte(),
                e.chemin()));
        tracer("Facture ajoutée : " + f.getNom() + ", " + a.objet() + (a.pour() == null ? "" : ", " + a.pour()), f);
        return f;
    }

    /** Contenu d'une facture, pour ceux qui voient le parc. */
    @Transactional(readOnly = true)
    public Fichier ouvrir(NatureAchat nature, Long objetId, Long factureId) {
        parc.exigerConsultation();
        Facture f = trouver(nature, objetId, factureId);
        return new Fichier(f, fichiers.lire(f));
    }

    /** Retire une facture jointe par erreur, le jour même. */
    @Transactional
    public void retirer(NatureAchat nature, Long objetId, Long factureId) {
        parc.exigerGestion();
        Facture f = trouver(nature, objetId, factureId);
        conservation.exigerRetirable(f);
        depot.delete(f);
        fichiers.supprimer(List.of(f));
        tracer("Facture retirée : " + f.getNom(), f);
    }

    /** La facture doit appartenir à l'achat donné dans l'adresse. */
    private Facture trouver(NatureAchat nature, Long objetId, Long id) {
        return depot.findById(id).filter(f -> f.getNature() == nature && f.getObjetId().equals(objetId))
                .orElseThrow(() -> ErreurMetier.introuvable("Facture introuvable."));
    }

    // Achats -------------------------------------------------------------------------------------

    /** Un achat se reconnaît à sa nature et à son numéro : deux natures peuvent avoir le même numéro. */
    private record Cle(NatureAchat nature, Long objetId) {
    }

    /** Sans prix, rien n'est à facturer ; sauf un entretien, dont le coût est peut-être oublié. */
    private static boolean aFacturer(Achat a) {
        return a.montant() == null ? a.nature() == NatureAchat.ENTRETIEN : a.montant().signum() > 0;
    }

    /** Rassemble les achats de toutes les tables du module, chacun avec ses factures. */
    private List<Achat> tous() {
        List<Vehicule> parcEntier = vehicules.findAll();
        Map<Long, String> noms = parcEntier.stream().collect(Collectors.toMap(Vehicule::getId, Vehicule::getLibelle));
        Map<Cle, List<Facture>> jointes = depot.findAll().stream().sorted(Comparator.comparing(Facture::getId))
                .collect(Collectors.groupingBy(f -> new Cle(f.getNature(), f.getObjetId())));
        List<Achat> liste = new ArrayList<>();
        // Sans date d'achat, un véhicule compte au jour de sa saisie dans SIGA.
        parcEntier.forEach(v -> liste.add(new Achat(NatureAchat.VEHICULE, v.getId(), date(v.getDateAcquisition(), v.getCreeLe()),
                v.getId(), v.getLibelle(), "Achat du véhicule", v.getFournisseur(), null, v.getValeurAcquisition(),
                jointes.getOrDefault(new Cle(NatureAchat.VEHICULE, v.getId()), List.of()))));
        // Un paquet de bons : le montant se calcule, nombre de bons fois leur valeur.
        lots.lots().forEach(l -> liste.add(new Achat(NatureAchat.BONS, l.id(), l.dateAchat(), null, null,
                l.nombre() + " bons de " + l.valeur() + " gourdes, n° " + l.premier() + " à " + l.dernier(), l.fournisseur(), l.facture(),
                BigDecimal.valueOf((long) l.nombre() * l.valeur()), jointes.getOrDefault(new Cle(NatureAchat.BONS, l.id()), List.of()))));
        ajouterGeneratrices(liste, jointes);
        // Les bons sont déjà payés par la facture de leur paquet : seul un plein payé sans bons a la sienne.
        ajouterCarburant(liste, jointes, NatureAchat.PLEIN, bons.findByAchatDirectTrue(), b -> noms.get(b.getVehiculeId()));
        // Le carburant acheté en gros ; ses sorties n'ont pas de facture à elles.
        reserve.findByType(TypeMouvementReserve.ACHAT).forEach(m -> liste.add(new Achat(NatureAchat.RESERVE, m.getId(), m.getDate(), null, null,
                m.getGallons().stripTrailingZeros().toPlainString().replace('.', ',') + " gallons de "
                        + (m.getCarburant() == Carburant.DIESEL ? "diesel" : "gazoline") + " pour la réserve",
                m.getFournisseur(), m.getFacture(), m.getMontant(), jointes.getOrDefault(new Cle(NatureAchat.RESERVE, m.getId()), List.of()))));
        ajouterEntretiens(liste, jointes, noms);
        pieces.findAll().forEach(p -> liste.add(new Achat(NatureAchat.PIECE, p.getId(), p.getDate(), p.getVehiculeId(),
                noms.get(p.getVehiculeId()), p.getLibelle(), p.getFournisseur(), null, p.getCout(),
                jointes.getOrDefault(new Cle(NatureAchat.PIECE, p.getId()), List.of()))));
        documents.findAll().forEach(d -> liste.add(new Achat(NatureAchat.PAPIER, d.getId(), date(d.getDateDebut(), d.getCreeLe()),
                d.getVehiculeId(), noms.get(d.getVehiculeId()), libelle(d.getType()), d.getOrganisme(), d.getNumero(),
                d.getMontant(), jointes.getOrDefault(new Cle(NatureAchat.PAPIER, d.getId()), List.of()))));
        incidents.findAll().forEach(i -> liste.add(new Achat(NatureAchat.ACCIDENT, i.getId(), i.getDate(), i.getVehiculeId(),
                noms.get(i.getVehiculeId()), i.getType() == TypeIncident.ACCIDENT ? "Frais d'accident" : "Frais de panne", null, null,
                i.getCout(), jointes.getOrDefault(new Cle(NatureAchat.ACCIDENT, i.getId()), List.of()))));
        return liste;
    }

    /** Bons de carburant des génératrices. */
    private void ajouterGeneratrices(List<Achat> liste, Map<Cle, List<Facture>> jointes) {
        List<BonCarburant> deGeneratrice = bons.findByBienIdIsNotNull().stream().filter(b -> !b.isDeReserve()).toList();
        Map<Long, String> generatrices = biens.findAllById(deGeneratrice.stream().map(BonCarburant::getBienId).distinct().toList()).stream()
                .collect(Collectors.toMap(Bien::getId, b -> b.getNumeroInventaire() + " " + b.getDesignation()));
        ajouterCarburant(liste, jointes, NatureAchat.GENERATRICE, deGeneratrice, b -> generatrices.get(b.getBienId()));
    }

    /** Carburant payé à la station, avec ou sans facture. */
    private static void ajouterCarburant(List<Achat> liste, Map<Cle, List<Facture>> jointes, NatureAchat nature,
                                         List<BonCarburant> achetes, Function<BonCarburant, String> pour) {
        achetes.forEach(b -> {
            List<Facture> factures = jointes.getOrDefault(new Cle(nature, b.getId()), List.of());
            // Un bon annulé n'attend plus de facture ; celle qui y est jointe reste.
            if (!b.isAnnule() || !factures.isEmpty()) {
                liste.add(new Achat(nature, b.getId(), b.getDate(), b.getVehiculeId(), pour.apply(b),
                        (nature == NatureAchat.PLEIN ? "Plein " : "Carburant, bon ") + b.getNumero() + (b.isAnnule() ? " annulé" : ""), b.getStation(), null, b.getMontant(), factures));
            }
        });
    }

    /** Entretiens terminés. Ceux qui viennent d'une demande sont des réparations, avec les factures de la demande. */
    private void ajouterEntretiens(List<Achat> liste, Map<Cle, List<Facture>> jointes, Map<Long, String> noms) {
        Map<Long, DemandeReparation> demandes = reparations.findAll().stream().filter(d -> d.getEntretienId() != null)
                .collect(Collectors.toMap(DemandeReparation::getEntretienId, Function.identity()));
        Map<Long, List<FichierReparation>> parDemande = fichiersReparation.findByCategorieOrderById(CategorieFichierReparation.FACTURE).stream()
                .collect(Collectors.groupingBy(FichierReparation::getDemandeId));
        for (EntretienVehicule e : entretiens.findAll()) {
            if (e.getStatut() != StatutEntretien.TERMINE) {
                // Pas encore sorti du garage : rien à payer.
                continue;
            }
            DemandeReparation d = demandes.get(e.getId());
            NatureAchat nature = d == null ? NatureAchat.ENTRETIEN : NatureAchat.REPARATION;
            Long objetId = d == null ? e.getId() : d.getId();
            String type = d != null || e.getType() == TypeEntretien.REPARATION ? "Réparation" : EcheanceVehicules.libelle(e.getType());
            // « Vidange et filtres » se suffit : ne pas écrire « Vidange : Vidange et filtres ».
            String objet = e.getTravaux().toLowerCase(Locale.FRENCH).startsWith(type.toLowerCase(Locale.FRENCH))
                    ? e.getTravaux() : type + " : " + e.getTravaux();
            liste.add(new Achat(nature, objetId, e.getDateFin(), e.getVehiculeId(), noms.get(e.getVehiculeId()), objet,
                    e.getGarage(), null, e.getCout(), d == null ? jointes.getOrDefault(new Cle(nature, objetId), List.of())
                            : parDemande.getOrDefault(objetId, List.of())));
        }
    }

    /** Nom du papier acheté. */
    private static String libelle(TypeDocument t) {
        return switch (t) {
            case ASSURANCE -> "Assurance";
            case VIGNETTE -> "Vignette";
            case IMMATRICULATION -> "Plaque d'immatriculation";
            case VITRES_TEINTEES -> "Autorisation de vitres teintées";
            case INSPECTION -> "Inspection";
            case AUTRE -> "Autre papier";
        };
    }

    /** Date de l'achat, ou à défaut celle de sa saisie, à l'heure d'Haïti. */
    private LocalDate date(LocalDate connue, Instant saisie) {
        return connue != null ? connue : saisie.atZone(fuseau).toLocalDate();
    }

    private void tracer(String resume, Facture f) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, resume).entite("facture", f.getId()).construire());
    }
}
