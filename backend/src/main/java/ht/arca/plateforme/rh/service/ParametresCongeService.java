package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.DroitCongeDepot;
import ht.arca.plateforme.rh.depot.EtapeCircuitCongeDepot;
import ht.arca.plateforme.rh.depot.JourFerieDepot;
import ht.arca.plateforme.rh.depot.TypeCongeDepot;
import ht.arca.plateforme.rh.domaine.DroitConge;
import ht.arca.plateforme.rh.domaine.EtapeCircuitConge;
import ht.arca.plateforme.rh.domaine.JourFerie;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeConge;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Paramètres des congés : types, jours fériés et étapes du circuit (formulaire de l'ARCA à venir). */
@Service
public class ParametresCongeService {

    private final TypeCongeDepot types;
    private final JourFerieDepot feries;
    private final EtapeCircuitCongeDepot circuit;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final DroitCongeDepot echelle;
    private final CongeService conges;

    public ParametresCongeService(TypeCongeDepot types, JourFerieDepot feries, EtapeCircuitCongeDepot circuit,
                                  CloisonnementService cloisonnement, JournalAudit audit, DroitCongeDepot echelle,
                                  CongeService conges) {
        this.echelle = echelle;
        this.conges = conges;
        this.types = types;
        this.feries = feries;
        this.circuit = circuit;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<TypeConge> types() {
        return types.findAllByOrderByLibelleAsc();
    }

    @Transactional(readOnly = true)
    public List<JourFerie> feries(int annee) {
        return feries.findByDateBetweenOrderByDateAsc(LocalDate.of(annee, 1, 1), LocalDate.of(annee, 12, 31));
    }

    @Transactional(readOnly = true)
    public List<EtapeCircuitConge> circuit() {
        return circuit.findAllByOrderByOrdreAsc();
    }

    /**
     * Nouveau type de congé (congé de deuil, congé pour examen…). Il ne se déduit d'aucun solde ; un
     * plafond de jours peut le borner, par demande ou par exercice.
     */
    @Transactional
    public TypeConge creerType(String libelle, boolean justificatifRequis, Integer plafondJours,
                               boolean plafondParExercice) {
        exigerParametrage();
        String l = Textes.nettoyer(libelle);
        if (l == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Le libellé est obligatoire.");
        }
        if (plafondJours != null && plafondJours <= 0) {
            throw new ErreurMetier("JOURS_INVALIDES", "Le plafond doit être d'au moins un jour.");
        }
        String base = java.text.Normalizer.normalize(l, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
        base = base.isEmpty() ? "TYPE" : base.substring(0, Math.min(base.length(), 26));
        String code = base;
        for (int i = 2; types.findByCode(code).isPresent(); i++) {
            code = base + "_" + i;
        }
        if (types.findAll().stream().anyMatch(t -> t.getLibelle().equalsIgnoreCase(l))) {
            throw new ErreurMetier("TYPE_EXISTANT", "Un type de congé porte déjà ce libellé.");
        }
        TypeConge t = new TypeConge(code, l);
        t.setJustificatifRequis(justificatifRequis);
        t.setPlafondJours(plafondJours);
        t.setPlafondParExercice(plafondJours != null && plafondParExercice);
        types.save(t);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION, "Type de congé créé : " + l)
                .entite("type_conge", t.getId())
                .apres(Map.of("code", code, "plafond", String.valueOf(plafondJours))).construire());
        return t;
    }

    /** Modifie un type de congé ; les jours par exercice sont obligatoires s'il se déduit du solde. */
    @Transactional
    public TypeConge modifierType(Long id, String libelle, Integer joursParExercice, boolean justificatifRequis,
                                  boolean actif, Integer plafondJours, boolean plafondParExercice) {
        exigerParametrage();
        TypeConge t = types.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Type de congé introuvable."));
        if (Textes.nettoyer(libelle) == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Le libellé est obligatoire.");
        }
        if (t.isDecompteSolde() && (joursParExercice == null || joursParExercice < 0)) {
            throw new ErreurMetier("JOURS_INVALIDES", "Indiquez le nombre de jours acquis par exercice.");
        }
        Map<String, Object> avant = Map.of("jours", String.valueOf(t.getJoursParExercice()), "actif", t.isActif());
        t.setLibelle(libelle.trim());
        t.setJoursParExercice(joursParExercice);
        t.setJustificatifRequis(justificatifRequis);
        t.setActif(actif);
        if (plafondJours != null && plafondJours <= 0) {
            throw new ErreurMetier("JOURS_INVALIDES", "Le plafond doit être d'au moins un jour.");
        }
        t.setPlafondJours(plafondJours);
        t.setPlafondParExercice(plafondJours != null && plafondParExercice);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION, "Type de congé modifié : " + t.getLibelle())
                .entite("type_conge", t.getId()).avant(avant)
                .apres(Map.of("jours", String.valueOf(joursParExercice), "actif", actif,
                        "plafond", String.valueOf(plafondJours))).construire());
        return t;
    }

    // Échelle des droits (art. 110) ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DroitConge> droits() {
        return echelle.findAllByOrderByTypeCongeIdAscStatutEmploiAscAnneesMinAsc();
    }

    /** Ajoute une marche, ou change ses jours si elle existe déjà pour ce type, ce statut et ce seuil. */
    @Transactional
    public DroitConge fixerDroit(Long typeId, StatutEmploi statut, int anneesMin, int jours) {
        exigerParametrage();
        TypeConge t = types.findById(typeId == null ? -1L : typeId).filter(TypeConge::isDecompteSolde)
                .orElseThrow(() -> new ErreurMetier("TYPE_INCONNU", "Type de congé inconnu ou sans solde."));
        if (statut == null || anneesMin < 0 || jours < 0) {
            throw new ErreurMetier("JOURS_INVALIDES", "Indiquez le statut, l'ancienneté et des jours positifs.");
        }
        DroitConge d = echelle.findAllByOrderByTypeCongeIdAscStatutEmploiAscAnneesMinAsc().stream()
                .filter(x -> x.getTypeCongeId().equals(t.getId()) && x.getStatutEmploi() == statut
                        && x.getAnneesMin() == anneesMin)
                .findFirst().orElseGet(() -> new DroitConge(t.getId(), statut, anneesMin, jours));
        Integer avant = d.getId() == null ? null : d.getJours();
        d.setJours(jours);
        echelle.save(d);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION, "Droit à congé : " + t.getLibelle()
                        + ", " + statut.name().toLowerCase() + ", à partir de " + anneesMin + " an(s) : " + jours + " jours")
                .entite("droit_conge", d.getId()).avant(Map.of("jours", String.valueOf(avant)))
                .apres(Map.of("jours", jours)).construire());
        return d;
    }

    /** Modifie une marche de l'échelle : statut, seuil d'ancienneté et jours. */
    @Transactional
    public DroitConge modifierDroit(Long id, StatutEmploi statut, int anneesMin, int jours) {
        exigerParametrage();
        DroitConge d = echelle.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Droit introuvable."));
        if (statut == null || anneesMin < 0 || jours < 0) {
            throw new ErreurMetier("JOURS_INVALIDES", "Indiquez le statut, l'ancienneté et des jours positifs.");
        }
        boolean doublon = echelle.findAllByOrderByTypeCongeIdAscStatutEmploiAscAnneesMinAsc().stream()
                .anyMatch(x -> !x.getId().equals(id) && x.getTypeCongeId().equals(d.getTypeCongeId())
                        && x.getStatutEmploi() == statut && x.getAnneesMin() == anneesMin);
        if (doublon) {
            throw new ErreurMetier("DROIT_EXISTANT", "Une ligne existe déjà pour ce statut et cette ancienneté.");
        }
        Map<String, Object> avant = Map.of("statut", d.getStatutEmploi().name(), "anneesMin", d.getAnneesMin(),
                "jours", d.getJours());
        d.deplacer(statut, anneesMin);
        d.setJours(jours);
        echelle.save(d);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION, "Droit à congé modifié : "
                        + statut.name().toLowerCase() + ", à partir de " + anneesMin + " an(s) : " + jours + " jours")
                .entite("droit_conge", d.getId()).avant(avant)
                .apres(Map.of("statut", statut.name(), "anneesMin", anneesMin, "jours", jours)).construire());
        return d;
    }

    /** Retire une ligne de l'échelle des droits à congé. */
    @Transactional
    public void retirerDroit(Long id) {
        exigerParametrage();
        DroitConge d = echelle.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Droit introuvable."));
        echelle.delete(d);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.ANNULATION, "Droit à congé retiré : "
                        + d.getStatutEmploi().name().toLowerCase() + ", à partir de " + d.getAnneesMin() + " an(s)")
                .entite("droit_conge", d.getId()).avant(Map.of("jours", d.getJours())).construire());
    }

    /** Ajoute un jour férié, qui ne comptera plus comme jour ouvrable. */
    @Transactional
    public JourFerie ajouterFerie(LocalDate date, String libelle) {
        exigerParametrage();
        if (date == null || Textes.nettoyer(libelle) == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "La date et le libellé sont obligatoires.");
        }
        if (feries.existsByDate(date)) {
            throw new ErreurMetier("DEJA_FERIE", "Ce jour est déjà férié.");
        }
        JourFerie j = feries.save(new JourFerie(date, libelle.trim(), DossierService.connecte().id()));
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION, "Jour férié ajouté : " + date + " " + j.getLibelle())
                .entite("jour_ferie", j.getId()).construire());
        return j;
    }

    /** Corrige la date ou le nom d'un jour férié. */
    @Transactional
    public JourFerie modifierFerie(Long id, LocalDate date, String libelle) {
        exigerParametrage();
        JourFerie j = feries.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Jour férié introuvable."));
        if (date == null || Textes.nettoyer(libelle) == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "La date et le libellé sont obligatoires.");
        }
        if (!date.equals(j.getDate()) && feries.existsByDate(date)) {
            throw new ErreurMetier("DEJA_FERIE", "Ce jour est déjà férié.");
        }
        Map<String, Object> avant = Map.of("date", j.getDate().toString(), "libelle", j.getLibelle());
        j.modifier(date, libelle.trim());
        feries.save(j);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION, "Jour férié modifié : " + date + " " + j.getLibelle())
                .entite("jour_ferie", j.getId()).avant(avant)
                .apres(Map.of("date", date.toString(), "libelle", j.getLibelle())).construire());
        return j;
    }

    /** Retire un jour férié. */
    @Transactional
    public void retirerFerie(Long id) {
        exigerParametrage();
        JourFerie j = feries.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Jour férié introuvable."));
        feries.delete(j);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.ANNULATION, "Jour férié retiré : " + j.getDate() + " " + j.getLibelle())
                .entite("jour_ferie", j.getId()).construire());
    }

    /** Active ou désactive une étape d'avis (le contrôle DRH et la décision DG restent obligatoires). */
    @Transactional
    public EtapeCircuitConge activerEtape(Long id, boolean actif) {
        exigerParametrage();
        EtapeCircuitConge e = circuit.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Étape introuvable."));
        if (!actif && e.getNature() != ht.arca.plateforme.rh.domaine.NatureEtapeCircuit.AVIS) {
            throw new ErreurMetier("ETAPE_OBLIGATOIRE", "Le contrôle de la DRH et la décision de la DG ne se retirent pas (D-41).");
        }
        e.setActif(actif);
        circuit.saveAndFlush(e);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Circuit des congés : étape « " + e.getLibelle() + " » " + (actif ? "activée" : "désactivée"))
                .entite("etape_circuit_conge", e.getId()).construire());
        if (!actif) {
            // Les demandes qui attendaient cet avis passent à l'étape suivante.
            conges.passerEtapesDesactivees();
        }
        return e;
    }

    private void exigerParametrage() {
        if (cloisonnement.perimetre(PermissionsRh.CONGE_PARAMETRER).estVide()) {
            throw ErreurMetier.interdit("Paramétrage réservé à la DRH.");
        }
    }
}
