package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.Destinataires;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.vehicules.depot.ParametresVehiculesDepot;
import ht.arca.plateforme.vehicules.domaine.ParametresVehicules;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Qui fait quoi sur le parc. L'ARCA a un seul parc, géré par un service (la logistique). Le directeur
 * dont ce service relève (le directeur administratif) voit tout (Orelus, 22 déc. 2026) et valide les
 * demandes en dernier (D-52) ; les autres directeurs ne voient que les demandes de leur direction.
 */
@Service
public class ParcService {

    private final ParametresVehiculesDepot depot;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final Destinataires destinataires;
    private final DirectionDepot directions;
    private final JournalAudit audit;

    public ParcService(ParametresVehiculesDepot depot, CloisonnementService cloisonnement, DroitsService droits,
                       Destinataires destinataires, DirectionDepot directions, JournalAudit audit) {
        this.depot = depot;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.destinataires = destinataires;
        this.directions = directions;
        this.audit = audit;
    }

    /**
     * Ce que l'agent connecté peut ouvrir dans le module. {@code serviceDuParc} : rempli quand son rôle de gestionnaire
     * porte sur une autre entité que celle qui gère le parc, pour lui dire pourquoi il ne voit rien. {@code diriger} : directeur dont relève le parc.
     * {@code enregistrer} : peut enregistrer un véhicule et sa réception.
     * {@code declarer} : peut déclarer un accident ou une panne pour tout véhicule du parc.
     */
    public record Acces(boolean gerer, boolean consulter, boolean demander, boolean valider, String serviceDuParc,
                        boolean diriger, boolean declarer, boolean enregistrer) {
    }

    public record SaisieParametres(Long serviceGestionnaireId, Integer rappelKm, Integer rappelJours,
                                   Integer echeanceJours, Integer ecartConsommation, Integer version) {
    }

    /** Montants vides : toute réparation passe par le directeur, et jamais par la Direction générale. */
    public record SaisieLimites(BigDecimal limiteLogistique, BigDecimal limiteDab, Integer version) {
    }

    /** Écart accepté au contrôle de la réserve : pour cent des gallons sortis en 30 jours, plus des gallons. */
    public record SaisieEcartReserve(BigDecimal pourcent, BigDecimal gallons, Integer version) {
    }

    /** Ce que l'utilisateur peut faire dans le module, pour afficher les bons menus. */
    @Transactional(readOnly = true)
    public Acces acces() {
        boolean gerer = peutGerer();
        boolean ailleurs = !gerer && !cloisonnement.perimetre(PermissionsVehicules.GERER).estVide();
        return new Acces(gerer, peutConsulter(),
                gerer || !cloisonnement.perimetre(PermissionsVehicules.DEMANDE_CREER).estVide(),
                !cloisonnement.perimetre(PermissionsVehicules.DEMANDE_VALIDER).estVide(),
                ailleurs ? directions.findById(parametres().getServiceGestionnaireId()).map(Direction::getLibelle).orElse(null) : null,
                donneValidationFinale(), peutDeclarer(), peutEnregistrer());
    }

    @Transactional(readOnly = true)
    public ParametresVehicules parametres() {
        return depot.findById(ParametresVehicules.UNIQUE).orElseThrow();
    }

    /** Les réservations passent l'une après l'autre : personne ne réserve deux fois un véhicule (RG-29). */
    @Transactional
    public void verrouillerReservations() {
        depot.verrouiller().orElseThrow();
    }

    @Transactional(readOnly = true)
    public boolean peutGerer() {
        return couvreLeParc(PermissionsVehicules.GERER);
    }

    @Transactional(readOnly = true)
    public boolean peutConsulter() {
        return peutGerer() || couvreLeParc(PermissionsVehicules.CONSULTER) || donneValidationFinale();
    }

    /** Le directeur dont relève le service gestionnaire (D-52). */
    @Transactional(readOnly = true)
    public boolean donneValidationFinale() {
        Long service = parametres().getServiceGestionnaireId();
        return service != null && cloisonnement.perimetre(PermissionsVehicules.DEMANDE_VALIDER).couvre(service);
    }

    /** La logistique et le directeur dont elle relève déclarent un accident pour tout le parc (Orelus, 28 déc. 2026). */
    @Transactional(readOnly = true)
    public boolean peutDeclarer() {
        return peutGerer() || donneValidationFinale();
    }

    /** Secrétariat ou responsable qui suit les bons d'au moins une entité. */
    @Transactional(readOnly = true)
    public boolean suitDesBons() {
        return !cloisonnement.perimetre(PermissionsVehicules.BONS_ENTITE).estVide();
    }

    /** L'enregistrement est la porte d'entrée d'un véhicule : la logistique ou son directeur, l'un comme l'autre (Orelus, 28 déc. 2026). */
    @Transactional(readOnly = true)
    public boolean peutEnregistrer() {
        return peutGerer() || donneValidationFinale();
    }

    @Transactional(readOnly = true)
    public void exigerEnregistrement() {
        if (!peutEnregistrer()) {
            throw ErreurMetier.interdit("Seuls la logistique et le directeur dont elle relève enregistrent un véhicule.");
        }
    }

    @Transactional(readOnly = true)
    public void exigerGestion() {
        if (!peutGerer()) {
            throw ErreurMetier.interdit("Seul le gestionnaire du parc peut faire cette action.");
        }
    }

    @Transactional(readOnly = true)
    public void exigerConsultation() {
        if (!peutConsulter()) {
            throw ErreurMetier.interdit("Vous n'avez pas accès au parc de véhicules.");
        }
    }

    /** Directeur dont relève la logistique (D-52). */
    @Transactional(readOnly = true)
    public Collection<Long> directeurs() {
        return droits.titulaires(PermissionsVehicules.DEMANDE_VALIDER, parametres().getServiceGestionnaireId());
    }

    /** Comptes à prévenir côté parc. */
    @Transactional(readOnly = true)
    public Set<Long> gestionnaires() {
        Set<Long> ids = new LinkedHashSet<>(
                droits.titulaires(PermissionsVehicules.GERER, parametres().getServiceGestionnaireId()));
        ids.addAll(destinataires.pourTouteLArca(PermissionsVehicules.GERER, droits.aujourdhui()));
        return ids;
    }

    /** Le premier véhicule enregistré rattache le parc au service de celui qui l'enregistre. */
    @Transactional
    public void rattacherSiBesoin() {
        ParametresVehicules p = depot.verrouiller().orElseThrow();
        Long mien = CloisonnementService.utilisateurCourant().directionId();
        if (p.getServiceGestionnaireId() == null && mien != null
                && cloisonnement.perimetre(PermissionsVehicules.GERER).couvre(mien)) {
            p.setServiceGestionnaireId(mien);
        }
    }

    /** Change les paramètres du parc ; on ne choisit qu'un service que l'on gère. */
    @Transactional
    public ParametresVehicules modifier(SaisieParametres s) {
        exigerGestion();
        ParametresVehicules p = parametres();
        Saisies.verifierVersion(ParametresVehicules.class, p.getVersion(), s.version());
        Long service = Saisies.present(s.serviceGestionnaireId(), "Service qui gère le parc");
        Direction d = directions.findById(service).filter(Direction::isActif)
                .orElseThrow(() -> new ErreurMetier("ENTITE_INCONNUE", "Service inconnu ou retiré de l'organigramme."));
        if (!cloisonnement.perimetre(PermissionsVehicules.GERER).couvre(service)) {
            throw new ErreurMetier("HORS_PERIMETRE", "Choisissez un service que vous gérez.");
        }
        Map<String, Object> avant = etat(p);
        p.setServiceGestionnaireId(d.getId());
        p.setRappelKm(Saisies.entre(Saisies.present(s.rappelKm(), "Rappel en kilomètres"), 0, 10000, "Rappel en kilomètres"));
        p.setRappelJours(Saisies.entre(Saisies.present(s.rappelJours(), "Rappel en jours"), 0, 180, "Rappel en jours"));
        p.setEcheanceJours(Saisies.entre(Saisies.present(s.echeanceJours(), "Alerte des documents"), 0, 180, "Alerte des documents"));
        if (s.ecartConsommation() != null) {
            p.setEcartConsommation(Saisies.entre(s.ecartConsommation(), 5, 90, "Écart de consommation"));
        }
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Paramètres du parc de véhicules")
                .entite("parametres_vehicules", 1L).avant(avant).apres(etat(p)).construire());
        return depot.saveAndFlush(p);
    }

    /** Seul le directeur dit ce que la logistique décide sans lui (Orelus, 23 déc. 2026) ; les demandes déposées gardent leurs limites. */
    @Transactional
    public ParametresVehicules modifierLimites(SaisieLimites s) {
        if (!donneValidationFinale()) {
            throw ErreurMetier.interdit("Seul le directeur dont relève la logistique règle ces montants.");
        }
        ParametresVehicules p = parametres();
        Saisies.verifierVersion(ParametresVehicules.class, p.getVersion(), s.version());
        BigDecimal seule = Saisies.montant(s.limiteLogistique(), "Limite de la logistique");
        BigDecimal directeur = Saisies.montant(s.limiteDab(), "Limite du directeur");
        if (seule != null && directeur != null && directeur.compareTo(seule) < 0) {
            throw new ErreurMetier("LIMITES_INVALIDES", "La limite du directeur ne peut pas être plus basse que celle de la logistique.");
        }
        Map<String, Object> avant = limites(p);
        p.setReparationLimiteLogistique(seule);
        p.setReparationLimiteDab(directeur);
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Montants de validation des réparations")
                .entite("parametres_vehicules", 1L).avant(avant).apres(limites(p)).construire());
        return depot.saveAndFlush(p);
    }

    /** La logistique tient la réserve : c'est donc le directeur, et pas elle, qui dit quel écart est accepté. */
    @Transactional
    public ParametresVehicules modifierEcartReserve(SaisieEcartReserve s) {
        if (!donneValidationFinale()) {
            throw ErreurMetier.interdit("Seul le directeur dont relève la logistique règle l'écart accepté.");
        }
        ParametresVehicules p = parametres();
        Saisies.verifierVersion(ParametresVehicules.class, p.getVersion(), s.version());
        BigDecimal pourcent = ecart(s.pourcent(), 20, "Écart accepté en pour cent");
        BigDecimal gallons = ecart(s.gallons(), 1000, "Écart accepté en gallons");
        Map<String, Object> avant = ecartReserve(p);
        p.setReserveEcartPourcent(pourcent);
        p.setReserveEcartGallons(gallons);
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Écart accepté dans la réserve de carburant")
                .entite("parametres_vehicules", 1L).avant(avant).apres(ecartReserve(p)).construire());
        return depot.saveAndFlush(p);
    }

    /** Entre 0 et le maximum, avec un chiffre après la virgule. */
    private static BigDecimal ecart(BigDecimal n, int max, String champ) {
        if (Saisies.present(n, champ).signum() < 0 || n.compareTo(BigDecimal.valueOf(max)) > 0 || n.stripTrailingZeros().scale() > 1) {
            throw new ErreurMetier("ECART_INVALIDE", champ + " : entre 0 et " + max + ", avec un seul chiffre après la virgule.");
        }
        return n;
    }

    /** Écart accepté gardé au journal d'audit. */
    private static Map<String, Object> ecartReserve(ParametresVehicules p) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("reserve_ecart_pourcent", p.getReserveEcartPourcent());
        m.put("reserve_ecart_gallons", p.getReserveEcartGallons());
        return m;
    }

    /** Limites des réparations gardées au journal d'audit. */
    private static Map<String, Object> limites(ParametresVehicules p) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("reparation_limite_logistique", p.getReparationLimiteLogistique());
        m.put("reparation_limite_dab", p.getReparationLimiteDab());
        return m;
    }

    /** Paramètres gardés au journal d'audit. */
    private static Map<String, Object> etat(ParametresVehicules p) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("service_gestionnaire_id", p.getServiceGestionnaireId());
        m.put("rappel_km", p.getRappelKm());
        m.put("rappel_jours", p.getRappelJours());
        m.put("echeance_jours", p.getEcheanceJours());
        m.put("ecart_consommation", p.getEcartConsommation());
        return m;
    }

    private boolean couvreLeParc(String permission) {
        Long service = parametres().getServiceGestionnaireId();
        Perimetre p = cloisonnement.perimetre(permission);
        return service == null ? !p.estVide() : p.couvre(service);
    }
}
