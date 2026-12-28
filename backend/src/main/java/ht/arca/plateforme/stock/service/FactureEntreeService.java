package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.service.StockageFactures;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.depot.EntreeDepot;
import ht.arca.plateforme.stock.depot.FactureEntreeDepot;
import ht.arca.plateforme.stock.domaine.Entree;
import ht.arca.plateforme.stock.domaine.FactureEntree;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Factures des livraisons (Orelus, 28 déc. 2026) : chaque module garde celles de ses achats. Le gestionnaire
 * du magasin les joint et les retire ; ceux qui consultent le magasin les ouvrent.
 */
@Service
public class FactureEntreeService {

    private final FactureEntreeDepot depot;
    private final EntreeDepot entrees;
    private final MagasinService magasins;
    private final StockageFactures stockage;
    private final JournalAudit audit;

    public FactureEntreeService(FactureEntreeDepot depot, EntreeDepot entrees, MagasinService magasins,
                                StockageFactures stockage, JournalAudit audit) {
        this.depot = depot;
        this.entrees = entrees;
        this.magasins = magasins;
        this.stockage = stockage;
        this.audit = audit;
    }

    public record Fichier(FactureEntree infos, Resource contenu) {
    }

    /** Nombre de factures par livraison ; l'appelant a déjà contrôlé l'accès au magasin. */
    @Transactional(readOnly = true)
    public Map<Long, Long> compter(Collection<Long> entreeIds) {
        return entreeIds.isEmpty() ? Map.of() : depot.findByEntreeIdInAndRetireeLeIsNullOrderById(entreeIds).stream()
                .collect(Collectors.groupingBy(FactureEntree::getEntreeId, Collectors.counting()));
    }

    @Transactional(readOnly = true)
    public List<FactureEntree> lister(Long entreeId) {
        magasins.consulte(entree(entreeId).getMagasin().getId());
        return depot.findByEntreeIdInAndRetireeLeIsNullOrderById(List.of(entreeId));
    }

    /** Ajoute une facture à une livraison. */
    @Transactional
    public FactureEntree joindre(Long entreeId, String nom, String typeMime, InputStream contenu) {
        Entree e = modifiable(entreeId);
        long deja = depot.findByEntreeIdInAndRetireeLeIsNullOrderById(List.of(entreeId)).size();
        StockageFichiers.Ecrit f = stockage.ecrire("stock/entrees/" + entreeId, deja, typeMime, contenu);
        FactureEntree facture = depot.save(new FactureEntree(entreeId, StockageFactures.nettoyer(nom), typeMime, f.taille(),
                f.empreinte(), f.chemin()));
        tracer("Facture ajoutée à la livraison de " + e.getFournisseur() + " : " + facture.getNom(), entreeId);
        return facture;
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long entreeId, Long factureId) {
        magasins.consulte(entree(entreeId).getMagasin().getId());
        FactureEntree f = trouver(entreeId, factureId);
        return new Fichier(f, stockage.lire(f.getChemin()));
    }

    /** Vrai tant que la facture peut être retirée (le jour de son ajout). */
    public boolean retirable(FactureEntree f) {
        return stockage.retirable(f);
    }

    /** Retire une facture jointe par erreur le jour même ; la ligne et le fichier sont gardés. */
    @Transactional
    public void retirer(Long entreeId, Long factureId) {
        Entree e = modifiable(entreeId);
        FactureEntree f = trouver(entreeId, factureId);
        stockage.retirer(f);
        tracer("Facture retirée de la livraison de " + e.getFournisseur() + " : " + f.getNom(), entreeId);
    }

    private Entree modifiable(Long entreeId) {
        Entree e = entree(entreeId);
        magasins.gere(e.getMagasin().getId());
        return e;
    }

    private Entree entree(Long id) {
        return entrees.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Entrée introuvable."));
    }

    private FactureEntree trouver(Long entreeId, Long factureId) {
        return depot.findByIdAndEntreeIdAndRetireeLeIsNull(factureId, entreeId)
                .orElseThrow(() -> ErreurMetier.introuvable("Facture introuvable."));
    }

    private void tracer(String resume, Long entreeId) {
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION, resume).entite("entree", entreeId).construire());
    }
}
