package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.MouvementReserveDepot;
import ht.arca.plateforme.vehicules.depot.TotalReserve;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.MouvementReserve;
import ht.arca.plateforme.vehicules.domaine.NatureAchat;
import ht.arca.plateforme.vehicules.domaine.ParametresVehicules;
import ht.arca.plateforme.vehicules.domaine.TypeMouvementReserve;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réserve de carburant de la logistique (Orelus, 28 déc. 2026) : achats en gros avec leur facture, contrôles et ce qui
 * reste. Les sorties sont des bons de carburant, tenus par {@link CarburantService}. Une sortie prend sa part du prix des
 * achats, au prix moyen : la dépense compte ainsi une seule fois, sur le véhicule ou la génératrice qui l'a brûlée.
 */
@Service
public class ReserveCarburantService {

    private static final BigDecimal GALLONS_MAX = new BigDecimal("999999");
    private static final BigDecimal MONTANT_MAX = new BigDecimal("999999999999");
    /** Période sur laquelle un écart se juge : un mois, comme la règle américaine 40 CFR 280.43(a). */
    static final int JOURS = 30;
    private static final BigDecimal CENTIME = new BigDecimal("0.01");

    private final MouvementReserveDepot depot;
    private final BonCarburantDepot bons;
    private final ParcService parc;
    private final DroitsService droits;
    private final ConservationFactures factures;
    private final NotificationService notifications;
    private final JournalAudit audit;

    public ReserveCarburantService(MouvementReserveDepot depot, BonCarburantDepot bons, ParcService parc, DroitsService droits,
                                   ConservationFactures factures, NotificationService notifications, JournalAudit audit) {
        this.depot = depot;
        this.bons = bons;
        this.parc = parc;
        this.droits = droits;
        this.factures = factures;
        this.notifications = notifications;
        this.audit = audit;
    }

    /** Ce qui reste d'un carburant ; {@code montant} : sa valeur au prix d'achat. */
    public record Reste(Carburant carburant, BigDecimal gallons, BigDecimal montant) {
    }

    /** Ce qui reste, et de quoi juger un contrôle fait aujourd'hui : écarts déjà trouvés sur 30 jours et écart accepté. */
    public record Jauge(Carburant carburant, BigDecimal gallons, BigDecimal montant, BigDecimal ecarts, BigDecimal accepte) {
    }

    public record Situation(List<Jauge> restes, List<MouvementReserve> mouvements) {
    }

    /** {@code facture} : numéro de la facture. Le carburant d'un achat ne change pas. */
    public record SaisieAchat(LocalDate date, Carburant carburant, BigDecimal gallons, BigDecimal montant, String fournisseur,
                              String facture, String observations, Integer version) {
    }

    /** {@code gallons} : ce qui est vraiment dans la réserve, à la jauge. */
    public record SaisieControleReserve(LocalDate date, Carburant carburant, BigDecimal gallons, String observations) {
    }

    /** Ce qui reste aujourd'hui, avec les achats et les contrôles de la période. */
    @Transactional(readOnly = true)
    public Situation situation(LocalDate du, LocalDate au) {
        parc.exigerConsultation();
        return new Situation(Stream.of(Carburant.DIESEL, Carburant.GAZOLINE).map(this::jauge).toList(),
                depot.findByDateBetweenOrderByDateDescIdDesc(du, au));
    }

    @Transactional
    public MouvementReserve acheter(SaisieAchat s) {
        parc.exigerGestion();
        parc.verrouillerReservations();
        MouvementReserve m = new MouvementReserve(TypeMouvementReserve.ACHAT, carburant(s.carburant()));
        remplir(m, s);
        m = depot.saveAndFlush(m);
        tracer(ActionAudit.CREATION, "Achat de carburant pour la réserve : " + m.getGallons().toPlainString() + " gallons", m);
        return m;
    }

    /** Corrige un achat ; les sorties déjà faites gardent leur montant. */
    @Transactional
    public MouvementReserve modifierAchat(Long id, SaisieAchat s) {
        MouvementReserve m = achat(id);
        Saisies.verifierVersion(MouvementReserve.class, m.getVersion(), s.version());
        if (carburant(s.carburant()) != m.getCarburant()) {
            throw new ErreurMetier("CARBURANT_FIGE", "Le carburant d'un achat ne change pas : supprimez-le et faites-en un autre.");
        }
        remplir(m, s);
        m = depot.saveAndFlush(m);
        exigerReste(m.getCarburant());
        tracer(ActionAudit.MODIFICATION, "Achat de carburant corrigé : " + m.getGallons().toPlainString() + " gallons", m);
        return m;
    }

    /** Achat saisi par erreur : possible tant qu'il n'a pas de facture et que son carburant est encore là. */
    @Transactional
    public void supprimerAchat(Long id) {
        MouvementReserve m = achat(id);
        factures.exigerSansFacture(NatureAchat.RESERVE, id);
        depot.delete(m);
        depot.flush();
        exigerReste(m.getCarburant());
        tracer(ActionAudit.ANNULATION, "Suppression d'un achat de carburant pour la réserve", m);
    }

    /**
     * Compare la jauge à SIGA et garde l'écart : SIGA repart de ce qui est mesuré. Les écarts s'additionnent sur
     * {@value #JOURS} jours, pour qu'une perte répartie sur plusieurs contrôles se voie aussi.
     */
    @Transactional
    public MouvementReserve controler(SaisieControleReserve s) {
        parc.exigerGestion();
        parc.verrouillerReservations();
        Carburant c = carburant(s.carburant());
        BigDecimal mesure = Saisies.montant(Saisies.present(s.gallons(), "Gallons mesurés"), "Gallons mesurés");
        if (mesure.compareTo(GALLONS_MAX) > 0) {
            throw new ErreurMetier("MONTANT_INVALIDE", "Gallons mesurés : nombre trop grand.");
        }
        Reste avant = reste(c);
        MouvementReserve m = new MouvementReserve(TypeMouvementReserve.CONTROLE, c);
        m.setDate(Saisies.pasFuture(Saisies.present(s.date(), "Date"), droits.aujourdhui(), "Date"));
        m.setMesure(mesure);
        m.setGallons(mesure.subtract(avant.gallons()));
        // Ce qui manque emporte sa part du prix : le prix du gallon ne change pas pour les sorties suivantes.
        m.setMontant(part(avant, m.getGallons()));
        m.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
        BigDecimal cumul = ecarts(c, m.getDate()).add(m.getGallons());
        BigDecimal accepte = accepte(c, m.getDate());
        // Un contrôle juste, ou qui réduit l'écart, ne répète pas une alerte déjà donnée.
        boolean anormal = cumul.abs().compareTo(accepte) > 0 && m.getGallons().signum() == cumul.signum();
        m.juger(cumul, accepte, anormal);
        m = depot.saveAndFlush(m);
        if (anormal) {
            prevenir(m);
        }
        tracer(ActionAudit.CREATION, "Contrôle de la réserve : " + mesure.toPlainString() + " gallons mesurés, "
                + avant.gallons().toPlainString() + " selon SIGA", m);
        return m;
    }

    /**
     * Prix d'une sortie, s'il reste assez de carburant. {@code ancien} : sortie que l'on corrige, d'abord remise dans la
     * réserve. À appeler sous le verrou des soldes, avant d'enregistrer le bon.
     */
    BigDecimal prixDeSortie(Carburant c, BigDecimal gallons, BonCarburant ancien) {
        Reste r = reste(c);
        if (ancien != null) {
            r = new Reste(c, r.gallons().add(ancien.getGallons()), r.montant().add(ancien.getMontant()));
        }
        if (gallons.compareTo(r.gallons()) > 0) {
            throw new ErreurMetier("RESERVE_INSUFFISANTE", "Il reste " + texte(r.gallons()) + " gallons dans la réserve de " + nom(c) + ".");
        }
        return part(r, gallons).max(CENTIME);
    }

    /** La logistique et son directeur sont prévenus d'un écart trop grand. */
    private void prevenir(MouvementReserve m) {
        Set<Long> comptes = new LinkedHashSet<>(parc.gestionnaires());
        comptes.addAll(parc.directeurs());
        notifications.notifierTous(comptes, Module.VEHICULES, "ECART_RESERVE", "Écart anormal dans la réserve de " + nom(m.getCarburant()),
                (m.getEcartCumule().signum() < 0 ? "Il manque " : "Il y a en trop ") + texte(m.getEcartCumule().abs()) + " gallons sur "
                        + JOURS + " jours, pour " + texte(m.getEcartAccepte())
                        + " acceptés. Vérifiez la mesure, les sorties non enregistrées et une fuite possible.",
                "/vehicules/carburant?onglet=reserve");
    }

    private Jauge jauge(Carburant c) {
        Reste r = reste(c);
        return new Jauge(c, r.gallons(), r.montant(), ecarts(c, droits.aujourdhui()), accepte(c, droits.aujourdhui()));
    }

    /** Écarts des contrôles déjà faits, sur les {@value #JOURS} jours qui finissent à cette date. */
    private BigDecimal ecarts(Carburant c, LocalDate au) {
        return zero(depot.ecarts(c, au.minusDays(JOURS - 1), au));
    }

    /** Part des gallons sortis en {@value #JOURS} jours, plus les gallons fixes ; les deux se règlent dans les paramètres. */
    private BigDecimal accepte(Carburant c, LocalDate au) {
        ParametresVehicules p = parc.parametres();
        return zero(bons.gallonsSortis(c, au.minusDays(JOURS - 1), au)).multiply(p.getReserveEcartPourcent()).movePointLeft(2)
                .add(p.getReserveEcartGallons()).setScale(2, RoundingMode.HALF_UP);
    }

    private static String texte(BigDecimal gallons) {
        return gallons.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String nom(Carburant c) {
        return c == Carburant.DIESEL ? "diesel" : "gazoline";
    }

    /** Achats et contrôles, moins les sorties non annulées. */
    private Reste reste(Carburant c) {
        TotalReserve entrees = depot.entrees(c);
        TotalReserve sorties = bons.sortiesDeReserve(c);
        return new Reste(c, zero(entrees.gallons()).subtract(zero(sorties.gallons())),
                zero(entrees.montant()).subtract(zero(sorties.montant())).max(BigDecimal.ZERO));
    }

    /** Part du montant pour ces gallons, au prix moyen. */
    private static BigDecimal part(Reste r, BigDecimal gallons) {
        return r.gallons().signum() <= 0 ? BigDecimal.ZERO
                : r.montant().multiply(gallons).divide(r.gallons(), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero(BigDecimal n) {
        return n == null ? BigDecimal.ZERO : n;
    }

    /** Après avoir baissé ou retiré un achat ; l'erreur annule la saisie. */
    private void exigerReste(Carburant c) {
        if (reste(c).gallons().signum() < 0) {
            throw new ErreurMetier("RESERVE_INSUFFISANTE", "Une partie de ce carburant est déjà sortie de la réserve : elle deviendrait négative.");
        }
    }

    private MouvementReserve achat(Long id) {
        parc.exigerGestion();
        parc.verrouillerReservations();
        return depot.findById(id).filter(m -> m.getType() == TypeMouvementReserve.ACHAT)
                .orElseThrow(() -> ErreurMetier.introuvable("Achat introuvable."));
    }

    private void remplir(MouvementReserve m, SaisieAchat s) {
        m.setDate(Saisies.pasFuture(Saisies.present(s.date(), "Date"), droits.aujourdhui(), "Date"));
        m.setGallons(CarburantService.positif(s.gallons(), "Gallons", GALLONS_MAX));
        m.setMontant(CarburantService.positif(s.montant(), "Montant", MONTANT_MAX));
        m.setFournisseur(Saisies.texte(s.fournisseur(), 150, "Fournisseur"));
        m.setFacture(Saisies.texte(s.facture(), 100, "Numéro de facture"));
        m.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
    }

    private static Carburant carburant(Carburant c) {
        if (Saisies.present(c, "Carburant") != Carburant.DIESEL && c != Carburant.GAZOLINE) {
            throw new ErreurMetier("CARBURANT_INVALIDE", "Choisissez diesel ou gazoline.");
        }
        return c;
    }

    private void tracer(ActionAudit action, String resume, MouvementReserve m) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite("mouvement_reserve", m.getId()).construire());
    }
}
