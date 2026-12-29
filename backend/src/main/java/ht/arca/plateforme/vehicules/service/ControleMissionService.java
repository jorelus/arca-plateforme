package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.ControleMissionDepot;
import ht.arca.plateforme.vehicules.depot.PhotoControleDepot;
import ht.arca.plateforme.vehicules.domaine.ControleMission;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.MomentControle;
import ht.arca.plateforme.vehicules.domaine.PhotoControle;
import ht.arca.plateforme.vehicules.domaine.PointControle;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lecture des contrôles et photos. Ceux qui voient la mission voient ses contrôles ; seul celui qui a fait le contrôle
 * ajoute ou retire ses photos, le jour même et, pour le départ, avant le retour.
 */
@Service
public class ControleMissionService {

    static final int PHOTOS_MAX = 10;
    /** Un départ prend souvent un peu de retard : au-delà, on dit que le contrôle a été fait après. */
    private static final Duration TOLERANCE = Duration.ofHours(1);

    private final ControleMissionDepot depot;
    private final PhotoControleDepot photos;
    private final FichiersJoints fichiers;
    private final DemandeVehiculeService demandes;
    private final ParcService parc;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final ZoneId fuseau;

    public ControleMissionService(ControleMissionDepot depot, PhotoControleDepot photos, FichiersJoints fichiers, DemandeVehiculeService demandes,
                                  ParcService parc, DroitsService droits, JournalAudit audit, @Value("${arca.fuseau-affichage}") String fuseau) {
        this.depot = depot;
        this.photos = photos;
        this.fichiers = fichiers;
        this.demandes = demandes;
        this.parc = parc;
        this.droits = droits;
        this.audit = audit;
        this.fuseau = ZoneId.of(fuseau);
    }

    /**
     * {@code nouveaux} : à signaler au retour, bons au départ. {@code apresDepart} : contrôle de départ fait plus d'une
     * heure après l'heure prévue. {@code photosOuvertes} : l'utilisateur peut encore ajouter ou retirer des photos.
     */
    public record Detail(ControleMission controle, String destination, List<PointControle> nouveaux, boolean apresDepart,
                         boolean photosOuvertes, List<PhotoControle> photos) {
    }

    public record Fichier(PhotoControle photo, Resource contenu) {
    }

    /** Contrôles d'une mission, dans l'ordre. */
    @Transactional(readOnly = true)
    public List<Detail> deLaDemande(Long demandeId) {
        DemandeVehicule d = demandes.visible(demandeId);
        return depot.findByDemandeIdOrderById(demandeId).stream().map(c -> detail(c, d)).toList();
    }

    /** Derniers contrôles d'un véhicule, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public List<Detail> duVehicule(Long vehiculeId) {
        parc.exigerConsultation();
        return depot.findTop20ByVehiculeIdOrderByIdDesc(vehiculeId).stream().map(c -> detail(c, demandes.visible(c.getDemandeId()))).toList();
    }

    private Detail detail(ControleMission c, DemandeVehicule d) {
        boolean depart = c.getMoment() == MomentControle.DEPART;
        ControleMission avant = depart ? null
                : depot.findByDemandeIdAndVehiculeIdAndMoment(d.getId(), c.getVehiculeId(), MomentControle.DEPART).orElse(null);
        Instant limite = d.getDepart().plus(TOLERANCE);
        return new Detail(c, d.getDestination(), ControlesMission.nouveaux(avant, c), depart && c.getFaitLe().isAfter(limite),
                photosOuvertes(c, d), photos.findByControleIdInOrderById(List.of(c.getId())));
    }

    /** Ajoute une photo à son propre contrôle. */
    @Transactional
    public PhotoControle joindre(Long demandeId, Long controleId, String nom, String typeMime, InputStream contenu) {
        ControleMission c = modifiable(demandeId, controleId);
        if (photos.countByControleId(controleId) >= PHOTOS_MAX) {
            throw new ErreurMetier("TROP_DE_PHOTOS", PHOTOS_MAX + " photos au plus par contrôle.");
        }
        StockageFichiers.Ecrit e = fichiers.ecrire(c.getVehiculeId(), typeMime, contenu);
        PhotoControle p = photos.save(new PhotoControle(controleId, FichiersJoints.nettoyer(nom, "photo"), typeMime, e.taille(), e.empreinte(),
                e.chemin()));
        tracer("Photo ajoutée au contrôle de la mission n° " + demandeId, controleId);
        return p;
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long demandeId, Long controleId, Long photoId) {
        demandes.visible(demandeId);
        PhotoControle p = photo(controle(demandeId, controleId), photoId);
        return new Fichier(p, fichiers.lire(p));
    }

    /** Retire une photo prise par erreur. */
    @Transactional
    public void retirer(Long demandeId, Long controleId, Long photoId) {
        PhotoControle p = photo(modifiable(demandeId, controleId), photoId);
        photos.delete(p);
        fichiers.supprimer(List.of(p));
        tracer("Photo retirée du contrôle de la mission n° " + demandeId + " : " + p.getNom(), controleId);
    }

    private ControleMission modifiable(Long demandeId, Long controleId) {
        DemandeVehicule d = demandes.visible(demandeId);
        ControleMission c = controle(demandeId, controleId);
        if (!photosOuvertes(c, d)) {
            throw new ErreurMetier("CONTROLE_FERME", "Seul celui qui a fait le contrôle change ses photos, le jour même et avant le retour.");
        }
        return c;
    }

    private boolean photosOuvertes(ControleMission c, DemandeVehicule d) {
        return Objects.equals(c.getCreePar(), CloisonnementService.utilisateurCourant().id())
                && c.getFaitLe().atZone(fuseau).toLocalDate().equals(droits.aujourdhui())
                && (c.getMoment() == MomentControle.RETOUR || d.getStatut() == StatutDemandeVehicule.ATTRIBUEE);
    }

    private ControleMission controle(Long demandeId, Long id) {
        return depot.findById(id).filter(c -> c.getDemandeId().equals(demandeId))
                .orElseThrow(() -> ErreurMetier.introuvable("Contrôle introuvable."));
    }

    private PhotoControle photo(ControleMission c, Long id) {
        return photos.findById(id).filter(p -> p.getControleId().equals(c.getId()))
                .orElseThrow(() -> ErreurMetier.introuvable("Photo introuvable."));
    }

    private void tracer(String resume, Long id) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, resume).entite("controle_mission", id).construire());
    }
}
