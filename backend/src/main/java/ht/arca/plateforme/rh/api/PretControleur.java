package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.depot.BanqueDepot;
import ht.arca.plateforme.rh.domaine.Banque;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.EtatPret;
import ht.arca.plateforme.rh.domaine.Pret;
import ht.arca.plateforme.rh.domaine.TypePret;
import ht.arca.plateforme.rh.service.DecisionPapierService;
import ht.arca.plateforme.rh.service.DossierService;
import ht.arca.plateforme.rh.service.PretService;
import ht.arca.plateforme.rh.service.ReglesPret;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Prêts d'un agent : mêmes droits que le dossier, masqués en « Voir comme cet agent » comme la rémunération. */
@RestController
@RequestMapping("/api/rh/agents/{id}/prets")
public class PretControleur {

    private final PretService prets;
    private final BanqueDepot banques;
    private final UtilisateurDepot utilisateurs;
    private final DecisionPapierService papiers;

    public PretControleur(PretService prets, BanqueDepot banques, UtilisateurDepot utilisateurs,
                          DecisionPapierService papiers) {
        this.papiers = papiers;
        this.utilisateurs = utilisateurs;
        this.prets = prets;
        this.banques = banques;
    }

    public record SaisiePret(TypePret type, String banqueCode, BigDecimal montant, LocalDate datePret,
                             BigDecimal mensualite, LocalDate dateFin, BigDecimal soldeReleve, LocalDate soldeAu,
                             LocalDate rembourseLe) {
        PretService.Saisie versService() {
            return new PretService.Saisie(type, banqueCode, montant, datePret, mensualite, dateFin, soldeReleve,
                    soldeAu, rembourseLe);
        }
    }

    /** Saisie de l'agent dans son propre dossier. */
    public record DemandePret(TypePret type, String banqueCode, BigDecimal montant, BigDecimal mensualite,
                              LocalDate datePret, LocalDate dateFin) {
    }

    /** {@code soldeRestant} et {@code finPrevue} sont calculés à ce jour ({@code ReglesPret}). */
    public record PretVue(Long id, TypePret type, EtatPret etat, String motifRefus, String decideA, String decidePar,
                          DecisionPapierService.Vue papier,
                          Instant decideLe, String motifRevision, String banqueCode, String banque, BigDecimal montant,
                          LocalDate datePret, BigDecimal mensualite, LocalDate dateFin, BigDecimal soldeReleve,
                          LocalDate soldeAu, LocalDate rembourseLe, BigDecimal soldeRestant, LocalDate finPrevue,
                          int version) {
    }

    /** {@code peutDemander} : l'agent dans son propre dossier ; {@code ministreDecide} : dossier du DG. */
    public record PretsVue(boolean masquee, boolean peutDemander, boolean ministreDecide, PretService.Retenue retenue, List<PretVue> prets) {
    }

    /** Les prêts d'un agent ; liste vide si la rémunération est masquée. */
    @GetMapping
    public PretsVue lister(@PathVariable Long id) {
        List<Pret> tous = prets.lister(id);
        boolean masquee = DossierService.remunerationMasquee();
        if (masquee) {
            return new PretsVue(true, false, false, null, List.of());
        }
        return new PretsVue(false, prets.peutDemander(id), prets.ministreDecide(id), prets.retenueDuMois(id),
                tous.stream().map(this::vue).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('RH_DOSSIER_GERER')")
    public PretVue ajouter(@PathVariable Long id, @Valid @RequestBody SaisiePret s) {
        return vue(prets.ajouter(id, s.versService()));
    }

    @PostMapping("/demandes")
    @ResponseStatus(HttpStatus.CREATED)
    public PretVue demander(@PathVariable Long id, @RequestBody DemandePret d) {
        return vue(prets.demander(id, new PretService.Demande(d.type(), d.banqueCode(), d.montant(), d.mensualite(),
                d.datePret(), d.dateFin())));
    }

    @DeleteMapping("/demandes/{pretId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirerDemande(@PathVariable Long id, @PathVariable Long pretId) {
        prets.retirerDemande(id, pretId);
    }

    @PutMapping("/{pretId}")
    @PreAuthorize("hasAuthority('RH_DOSSIER_MODIFIER')")
    public PretVue modifier(@PathVariable Long id, @PathVariable Long pretId,
                            @RequestParam(required = false) Integer version, @Valid @RequestBody SaisiePret s) {
        return vue(prets.modifier(id, pretId, s.versService(), version));
    }

    @DeleteMapping("/{pretId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('RH_DOSSIER_SUPPRIMER')")
    public void supprimer(@PathVariable Long id, @PathVariable Long pretId) {
        prets.supprimer(id, pretId);
    }

    /** Un prêt, avec son solde restant et sa fin prévue. */
    private PretVue vue(Pret p) {
        String banque = p.getBanqueCode() == null ? null
                : banques.findById(p.getBanqueCode()).map(Banque::getLibelle).orElse(p.getBanqueCode());
        ReglesPret.Suivi suivi = prets.suivi(p);
        return new PretVue(p.getId(), p.getType(), p.getEtat(), p.getMotifRefus(), p.getDecideA(),
                p.getDecidePar() == null ? null
                        : utilisateurs.findById(p.getDecidePar()).map(Utilisateur::getNomComplet).orElse(null),
                papiers.vue(DecisionPapier.Objet.PRET, p.getId(), p.getDecideA()),
                p.getDecideLe(), p.getMotifRevision(), p.getBanqueCode(), banque, p.getMontant(), p.getDatePret(),
                p.getMensualite(), p.getDateFin(), p.getSoldeReleve(), p.getSoldeAu(), p.getRembourseLe(),
                suivi.solde(), suivi.fin(), p.getVersion());
    }
}
