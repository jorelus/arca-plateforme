package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.AchatsRequetes;
import ht.arca.plateforme.patrimoine.depot.FacturePatrimoineDepot;
import ht.arca.plateforme.patrimoine.depot.MaintenanceDepot;
import ht.arca.plateforme.patrimoine.domaine.FacturePatrimoine;
import ht.arca.plateforme.patrimoine.domaine.ObjetFacture;
import ht.arca.plateforme.rh.service.StockageFactures;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Factures des achats et des réparations (Orelus, 28 déc. 2026) : biens, licences et maintenances. Celui qui
 * gère le bien ou la licence les joint et les retire, même après une réforme ; ceux qui les voient les ouvrent.
 */
@Service
public class FacturePatrimoineService {

    private static final int TAILLE_MAX = 100;

    private final FacturePatrimoineDepot depot;
    private final AchatsRequetes achats;
    private final MaintenanceDepot maintenances;
    private final BienService biens;
    private final LicenceService licences;
    private final CloisonnementService cloisonnement;
    private final StockageFactures stockage;
    private final JournalAudit audit;

    public FacturePatrimoineService(FacturePatrimoineDepot depot, AchatsRequetes achats, MaintenanceDepot maintenances, BienService biens,
                          LicenceService licences, CloisonnementService cloisonnement, StockageFactures stockage,
                          JournalAudit audit) {
        this.depot = depot;
        this.achats = achats;
        this.maintenances = maintenances;
        this.biens = biens;
        this.licences = licences;
        this.cloisonnement = cloisonnement;
        this.stockage = stockage;
        this.audit = audit;
    }

    public record Fichier(FacturePatrimoine infos, Resource contenu) {
    }

    public record Ligne(AchatsRequetes.Achat achat, boolean modifiable) {
    }

    public record PageAchats(List<Ligne> elements, long total, int page, int pages) {
    }

    /** Achats et réparations que l'agent voit, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public PageAchats achats(boolean sansFacture, int page, int taille) {
        Perimetre info = cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER);
        Perimetre logi = cloisonnement.perimetre(PermissionsPatrimoine.LOGISTIQUE_GERER);
        int t = Math.min(Math.max(taille, 1), TAILLE_MAX);
        int p = Math.max(page, 0);
        AchatsRequetes.Page r = achats.lister(portee(info), portee(logi),
                portee(cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER)), sansFacture, p, t);
        List<Ligne> lignes = r.elements().stream().map(a -> new Ligne(a, switch (a.domaine()) {
            case INFORMATIQUE -> info.couvre(a.directionId());
            case LOGISTIQUE -> logi.couvre(a.directionId());
        })).toList();
        return new PageAchats(lignes, r.total(), p, (int) ((r.total() + t - 1) / t));
    }

    /** Nombre de factures par objet ; l'appelant a déjà contrôlé l'accès. */
    @Transactional(readOnly = true)
    public Map<Long, Long> compter(ObjetFacture objet, Collection<Long> ids) {
        return ids.isEmpty() ? Map.of()
                : depot.des(objet, ids).stream().collect(Collectors.groupingBy(FacturePatrimoine::getObjetId, Collectors.counting()));
    }

    @Transactional(readOnly = true)
    public List<FacturePatrimoine> lister(ObjetFacture objet, Long id) {
        exigerLecture(objet, id);
        return depot.des(objet, List.of(id));
    }

    /** Ajoute une facture à un achat que l'utilisateur gère. */
    @Transactional
    public FacturePatrimoine joindre(ObjetFacture objet, Long id, String nom, String typeMime, InputStream contenu) {
        String libelle = exigerGestion(objet, id);
        StockageFichiers.Ecrit e = stockage.ecrire("patrimoine/" + objet.name().toLowerCase() + "/" + id,
                depot.des(objet, List.of(id)).size(), typeMime, contenu);
        FacturePatrimoine f = depot.save(new FacturePatrimoine(objet, id, StockageFactures.nettoyer(nom), typeMime, e.taille(), e.empreinte(), e.chemin()));
        tracer("Facture ajoutée, " + libelle + " : " + f.getNom(), objet, id);
        return f;
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(ObjetFacture objet, Long id, Long factureId) {
        exigerLecture(objet, id);
        FacturePatrimoine f = trouver(objet, id, factureId);
        return new Fichier(f, stockage.lire(f.getChemin()));
    }

    /** Vrai tant que la facture peut être retirée (le jour de son ajout). */
    public boolean retirable(FacturePatrimoine f) {
        return stockage.retirable(f);
    }

    /** Retire une facture jointe par erreur le jour même ; la ligne et le fichier sont gardés. */
    @Transactional
    public void retirer(ObjetFacture objet, Long id, Long factureId) {
        String libelle = exigerGestion(objet, id);
        FacturePatrimoine f = trouver(objet, id, factureId);
        stockage.retirer(f);
        tracer("Facture retirée, " + libelle + " : " + f.getNom(), objet, id);
    }

    /** L'utilisateur doit pouvoir consulter l'achat dont il lit les factures. */
    private void exigerLecture(ObjetFacture objet, Long id) {
        switch (objet) {
            case BIEN -> biens.visible(id);
            case LICENCE -> licences.consulter(id);
            case MAINTENANCE -> biens.visible(bienDeLaMaintenance(id));
        }
    }

    /** Contrôle le droit de gérer et renvoie le libellé de l'objet, pour le journal. */
    private String exigerGestion(ObjetFacture objet, Long id) {
        return switch (objet) {
            case BIEN -> "achat du bien " + biens.gere(id).getNumeroInventaire();
            case LICENCE -> "licence " + licences.gere(id).getLogiciel().getNom();
            case MAINTENANCE -> "maintenance du bien " + biens.gere(bienDeLaMaintenance(id)).getNumeroInventaire();
        };
    }

    private Long bienDeLaMaintenance(Long id) {
        return maintenances.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Maintenance introuvable.")).getBienId();
    }

    private FacturePatrimoine trouver(ObjetFacture objet, Long id, Long factureId) {
        return depot.des(objet, List.of(id)).stream().filter(f -> f.getId().equals(factureId)).findFirst()
                .orElseThrow(() -> ErreurMetier.introuvable("Facture introuvable."));
    }

    private static AchatsRequetes.Portee portee(Perimetre p) {
        return new AchatsRequetes.Portee(p.touteLArca(), p.directions().isEmpty() ? Set.of(-1L) : p.directions());
    }

    private void tracer(String resume, ObjetFacture objet, Long id) {
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION, resume)
                .entite(objet.name().toLowerCase(), id).construire());
    }
}
