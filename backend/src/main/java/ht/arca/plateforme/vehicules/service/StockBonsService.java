package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes.Lot;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes.Numero;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes.Plage;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes.Total;
import ht.arca.plateforme.vehicules.depot.DotationCarburantDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.NatureAchat;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock de bons de carburant de la logistique (Orelus, 23 déc. 2026) : bons achetés avec leurs numéros de
 * série, ce qu'il en reste et où est chacun. Une valeur est suivie dès son premier achat enregistré : la
 * logistique ne remet alors plus de bons de cette valeur qu'il n'en reste. Les bons remis avant n'ont pas de
 * numéro et ne bloquent rien.
 */
@Service
public class StockBonsService {

    private final BonsNumerotes numeros;
    private final BonsEntiteService entites;
    private final DotationCarburantDepot dotations;
    private final VehiculeDepot vehicules;
    private final NomsVehicules noms;
    private final ParcService parc;
    private final DroitsService droits;
    private final ConservationFactures factures;
    private final JournalAudit audit;

    public StockBonsService(BonsNumerotes numeros, BonsEntiteService entites, DotationCarburantDepot dotations, VehiculeDepot vehicules,
                            NomsVehicules noms, ParcService parc, DroitsService droits, ConservationFactures factures,
                            JournalAudit audit) {
        this.numeros = numeros;
        this.entites = entites;
        this.dotations = dotations;
        this.vehicules = vehicules;
        this.noms = noms;
        this.parc = parc;
        this.droits = droits;
        this.factures = factures;
        this.audit = audit;
    }

    public record SaisieLot(Integer valeur, String premier, String dernier, LocalDate dateAchat, String fournisseur, String facture,
                            String observations) {
    }

    public record SaisiePerte(LocalDate date, String motif) {
    }

    /** {@code numeros} : bons que la logistique a vraiment dans son coffre. */
    public record SaisieControle(Integer valeur, String numeros) {
    }

    /** {@code manquants} : au stock selon SIGA, absents du coffre. {@code inattendus} : l'inverse ; {@code inconnus} : jamais achetés. */
    public record Controle(int presents, List<Situe> manquants, List<Situe> inattendus, List<String> inconnus) {
    }

    public enum Etat { AU_STOCK, REMIS, DONNE, PERDU }

    /** Un bon et l'endroit où il est, en toutes lettres. */
    public record Situe(Long id, int valeur, String numero, Etat etat, String lieu) {
    }

    /** Bons encore entre les mains d'une direction ou d'une personne. */
    public record Detenteur(String nom, List<Plage> plages) {
    }

    public record Situation(List<Total> totaux, List<Plage> auStock, List<Detenteur> detenteurs, List<Lot> lots, List<Situe> perdus) {
    }

    @Transactional(readOnly = true)
    public Situation situation() {
        parc.exigerConsultation();
        return new Situation(numeros.totaux(), numeros.plagesAuStock(), detenteurs(), numeros.lots(),
                numeros.perdus().stream().map(this::situer).toList());
    }

    /** Numéros des bons remis, regroupés par personne ou entité qui les détient. */
    private List<Detenteur> detenteurs() {
        List<Plage> remis = numeros.plagesRemises();
        Map<Long, String> noms = dotations.findAllById(remis.stream().map(Plage::cible).distinct().toList()).stream()
                .collect(Collectors.toMap(DotationCarburant::getId, this.noms::beneficiaire));
        return remis.stream().collect(Collectors.groupingBy(p -> noms.get(p.cible()))).entrySet().stream()
                .map(e -> new Detenteur(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(Detenteur::nom, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** Dit où est un bon : au stock, remis, donné ou perdu. */
    private Situe situer(Numero n) {
        String chez = n.directionId() != null ? noms.direction(n.directionId()) : n.agentId() != null ? noms.agent(n.agentId()) : n.membreConseil();
        String lieu;
        Etat etat;
        if (n.bon() != null) {
            etat = Etat.DONNE;
            lieu = "Donné" + (n.chauffeur() == null ? "" : " à " + n.chauffeur()) + " le " + Saisies.dateFr(n.dateBon()) + " (" + n.bon() + ") pour "
                    + vehicules.findById(n.vehiculeId()).map(Vehicule::getLibelle).orElse("un véhicule") + (chez == null ? "" : ", par " + chez);
        } else if (chez != null) {
            etat = Etat.REMIS;
            lieu = "Chez " + chez + (n.dateRemise() == null ? "" : " depuis le " + Saisies.dateFr(n.dateRemise()))
                    + (n.recuPar() == null ? "" : ", reçu par " + n.recuPar());
        } else {
            etat = Etat.AU_STOCK;
            lieu = "Au stock de la logistique, acheté le " + Saisies.dateFr(n.dateAchat());
        }
        return n.perduLe() == null ? new Situe(n.id(), n.valeur(), n.numero(), etat, lieu + ".")
                : new Situe(n.id(), n.valeur(), n.numero(), Etat.PERDU, "Perdu le " + Saisies.dateFr(n.perduLe()) + " : " + n.motifPerte()
                        + ". Avant : " + Character.toLowerCase(lieu.charAt(0)) + lieu.substring(1) + ".");
    }

    @Transactional(readOnly = true)
    public List<Situe> chercher(String numero) {
        parc.exigerConsultation();
        return numeros.chercher(Saisies.obligatoire(numero, 30, "Numéro").trim()).stream().map(this::situer).toList();
    }

    /** Enregistre un achat de bons d'une même valeur ; un numéro ne s'enregistre qu'une fois. */
    @Transactional
    public Long acheter(SaisieLot s) {
        parc.exigerGestion();
        int valeur = valeur(s.valeur());
        List<String> suite = NumerosDeBons.suite(Saisies.obligatoire(s.premier(), 30, "Premier numéro"),
                Saisies.obligatoire(s.dernier(), 30, "Dernier numéro"));
        LocalDate date = Saisies.pasFuture(Saisies.present(s.dateAchat(), "Date d'achat"), droits.aujourdhui(), "Date d'achat");
        Long id;
        try {
            id = numeros.ajouterLot(valeur, suite, date, Saisies.texte(s.fournisseur(), 150, "Fournisseur"),
                    Saisies.texte(s.facture(), 100, "Facture"), Saisies.texte(s.observations(), 500, "Observations"));
        } catch (DuplicateKeyException e) {
            throw new ErreurMetier("NUMERO_DEJA_ENREGISTRE", "Au moins un de ces numéros existe déjà pour les bons de " + valeur + " gourdes.");
        }
        tracer(ActionAudit.CREATION, "Achat de " + suite.size() + " bons de " + valeur + " gourdes, n° " + suite.getFirst() + " à "
                + suite.getLast(), "lot_bons", id);
        return id;
    }

    /** Supprime un achat saisi par erreur, si tous ses bons sont encore au stock. */
    @Transactional
    public void supprimerLot(Long id) {
        parc.exigerGestion();
        factures.exigerSansFacture(NatureAchat.BONS, id);
        entites.verrouillerSoldes();
        if (!numeros.supprimerLot(id)) {
            throw new ErreurMetier("LOT_UTILISE", "Des bons de cet achat ont déjà été remis ou déclarés perdus : il ne se supprime plus.");
        }
        tracer(ActionAudit.ANNULATION, "Suppression d'un achat de bons de carburant", "lot_bons", id);
    }

    /** Déclare un bon perdu ; il ne compte plus dans le solde de celui qui le détient. */
    @Transactional
    public Situe declarerPerdu(Long id, SaisiePerte s) {
        parc.exigerGestion();
        entites.verrouillerSoldes();
        Numero n = trouver(id);
        if (n.perduLe() != null) {
            throw new ErreurMetier("BON_DEJA_PERDU", "Ce bon est déjà déclaré perdu.");
        }
        LocalDate date = Saisies.pasFuture(s.date() == null ? droits.aujourdhui() : s.date(), droits.aujourdhui(), "Date");
        numeros.noterPerte(id, date, Saisies.obligatoire(s.motif(), 500, "Ce qui s'est passé"));
        entites.verifierSolde(n.bon() == null ? n.directionId() : null);
        tracer(ActionAudit.MODIFICATION, "Bon n° " + n.numero() + " de " + n.valeur() + " gourdes déclaré perdu", "bon_numerote", id);
        return situer(trouver(id));
    }

    /** Annule la perte d'un bon retrouvé. */
    @Transactional
    public Situe declarerRetrouve(Long id) {
        parc.exigerGestion();
        entites.verrouillerSoldes();
        Numero n = trouver(id);
        numeros.noterPerte(id, null, null);
        tracer(ActionAudit.MODIFICATION, "Bon n° " + n.numero() + " de " + n.valeur() + " gourdes retrouvé", "bon_numerote", id);
        return situer(trouver(id));
    }

    /** Compare le coffre à SIGA, sans rien changer : à la logistique de déclarer ensuite ce qui est perdu. */
    @Transactional(readOnly = true)
    public Controle controler(SaisieControle s) {
        parc.exigerGestion();
        int valeur = valeur(s.valeur());
        Set<String> comptes = new TreeSet<>(NumerosDeBons.lire(s.numeros() == null ? "" : s.numeros()));
        List<Numero> attendus = numeros.auStock(valeur);
        List<Situe> manquants = attendus.stream().filter(n -> !comptes.remove(n.numero())).map(this::situer).toList();
        List<Situe> inattendus = new ArrayList<>();
        List<String> inconnus = new ArrayList<>();
        for (String c : comptes) {
            numeros.chercher(c).stream().filter(n -> n.valeur() == valeur && n.numero().equals(c)).findFirst()
                    .ifPresentOrElse(n -> inattendus.add(situer(n)), () -> inconnus.add(c));
        }
        return new Controle(attendus.size() - manquants.size(), manquants, inattendus, inconnus);
    }

    // Remises, appelées par CarburantService sous le verrou des soldes ---------------------------------

    /** {@code avant} : bons déjà remis par cette dotation ; {@code choisis} : numéros saisis, par valeur. */
    void remettre(Long dotationId, Map<Integer, Integer> avant, Map<Integer, Integer> apres, Map<Integer, String> choisis) {
        for (int valeur : valeurs(avant, apres)) {
            int voulus = apres.getOrDefault(valeur, 0);
            int ecart = voulus - avant.getOrDefault(valeur, 0);
            List<String> saisis = saisis(choisis, valeur, voulus);
            if (!saisis.isEmpty()) {
                int portes = numeros.nombreRemis(dotationId, valeur);
                exigerRepris(portes, numeros.reprendreDotation(dotationId, valeur, portes));
                numeros.remettre(libres(valeur, saisis, null), dotationId);
            } else if (ecart > 0) {
                numeros.remettre(prochains(valeur, ecart), dotationId);
            } else if (ecart < 0) {
                // Les bons remis avant le suivi n'ont pas de numéro : seuls les autres reviennent au stock.
                int enTrop = Math.min(-ecart, Math.max(0, numeros.nombreRemis(dotationId, valeur) - voulus));
                exigerRepris(enTrop, numeros.reprendreDotation(dotationId, valeur, enTrop));
            }
        }
    }

    /** {@code directionId} : entité dont les bons sont donnés ; vide quand ils sortent du stock. */
    void donner(Long bonId, Long directionId, Map<Integer, Integer> avant, Map<Integer, Integer> apres, Map<Integer, String> choisis) {
        for (int valeur : valeurs(avant, apres)) {
            int voulus = apres.getOrDefault(valeur, 0);
            int ecart = voulus - avant.getOrDefault(valeur, 0);
            List<String> saisis = saisis(choisis, valeur, voulus);
            if (!saisis.isEmpty()) {
                numeros.reprendreBon(bonId, valeur, Integer.MAX_VALUE);
                numeros.donner(libres(valeur, saisis, directionId), bonId);
            } else if (ecart > 0) {
                numeros.donner(directionId == null ? prochains(valeur, ecart) : numeros.prochainsDeLEntite(directionId, valeur, ecart), bonId);
            } else if (ecart < 0) {
                numeros.reprendreBon(bonId, valeur, -ecart);
            }
        }
    }

    /** Prochains bons à sortir du stock ; aucun si cette valeur n'est pas suivie par numéro. */
    private List<Long> prochains(int valeur, int nombre) {
        if (!numeros.estSuivie(valeur)) {
            return List.of();
        }
        List<Long> ids = numeros.prochainsAuStock(valeur, nombre);
        if (ids.size() < nombre) {
            throw new ErreurMetier("STOCK_INSUFFISANT", "Il reste " + ids.size() + (ids.size() > 1 ? " bons" : " bon") + " de " + valeur
                    + " gourdes au stock, et il en faut " + nombre + ". Enregistrez d'abord l'achat.");
        }
        return ids;
    }

    /** Numéros choisis à la main ; il en faut autant que de bons remis. */
    private static List<String> saisis(Map<Integer, String> choisis, int valeur, int voulus) {
        String saisie = choisis == null ? null : choisis.get(valeur);
        if (saisie == null || saisie.isBlank() || voulus == 0) {
            return List.of();
        }
        List<String> liste = NumerosDeBons.lire(saisie);
        if (liste.size() != voulus) {
            throw new ErreurMetier("NUMEROS_INVALIDES", "Bons de " + valeur + " gourdes : " + voulus + " remis, mais "
                    + liste.size() + " numéros saisis.");
        }
        return liste;
    }

    private List<Long> libres(int valeur, List<String> saisis, Long directionId) {
        return saisis.stream().map(n -> numeros.libre(valeur, n, directionId).orElseThrow(() -> new ErreurMetier("NUMERO_INDISPONIBLE",
                "Le bon n° " + n + " de " + valeur + " gourdes n'est pas disponible" + (directionId == null ? " au stock." : " dans cette entité."))))
                .toList();
    }

    private static void exigerRepris(int voulus, int repris) {
        if (repris < voulus) {
            throw new ErreurMetier("BONS_DEJA_DONNES", "Une partie de ces bons a déjà été donnée au chauffeur ou déclarée perdue.");
        }
    }

    private static Set<Integer> valeurs(Map<Integer, Integer> avant, Map<Integer, Integer> apres) {
        Set<Integer> valeurs = new HashSet<>(avant.keySet());
        valeurs.addAll(apres.keySet());
        return valeurs;
    }

    /** Contrôle que la valeur existe parmi les bons. */
    private static int valeur(Integer v) {
        if (!CarburantService.VALEURS.contains(Saisies.present(v, "Valeur"))) {
            throw new ErreurMetier("VALEUR_DE_BON", "Il n'existe pas de bon de " + v + " gourdes.");
        }
        return v;
    }

    private Numero trouver(Long id) {
        return numeros.trouver(id).orElseThrow(() -> ErreurMetier.introuvable("Bon introuvable."));
    }

    private void tracer(ActionAudit action, String resume, String type, Long id) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite(type, id).construire());
    }
}
