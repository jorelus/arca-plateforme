package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.MouvementReserve;
import ht.arca.plateforme.vehicules.domaine.TypeMouvementReserve;
import ht.arca.plateforme.vehicules.service.ReserveCarburantService;
import ht.arca.plateforme.vehicules.service.ReserveCarburantService.Jauge;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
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

/** Réserve de carburant ; les droits sont contrôlés par {@link ReserveCarburantService}. Une sortie passe par {@code /bons}. */
@RestController
@RequestMapping("/api/vehicules/reserve")
public class ReserveCarburantControleur {

    private final ReserveCarburantService service;

    public ReserveCarburantControleur(ReserveCarburantService service) {
        this.service = service;
    }

    @GetMapping
    public SituationVue situation(@RequestParam LocalDate du, @RequestParam LocalDate au) {
        ReserveCarburantService.Situation s = service.situation(du, au);
        return new SituationVue(s.restes(), s.mouvements().stream().map(MouvementVue::de).toList());
    }

    @PostMapping("/achats")
    @ResponseStatus(HttpStatus.CREATED)
    public MouvementVue acheter(@RequestBody ReserveCarburantService.SaisieAchat s) {
        return MouvementVue.de(service.acheter(s));
    }

    @PutMapping("/achats/{id}")
    public MouvementVue modifier(@PathVariable Long id, @RequestBody ReserveCarburantService.SaisieAchat s) {
        return MouvementVue.de(service.modifierAchat(id, s));
    }

    @DeleteMapping("/achats/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id) {
        service.supprimerAchat(id);
    }

    @PostMapping("/controles")
    @ResponseStatus(HttpStatus.CREATED)
    public MouvementVue controler(@RequestBody ReserveCarburantService.SaisieControleReserve s) {
        return MouvementVue.de(service.controler(s));
    }

    public record SituationVue(List<Jauge> restes, List<MouvementVue> mouvements) {
    }

    public record MouvementVue(Long id, TypeMouvementReserve type, LocalDate date, Carburant carburant, BigDecimal gallons, BigDecimal montant,
                               BigDecimal mesure, BigDecimal ecartCumule, BigDecimal ecartAccepte, boolean anormal, String fournisseur, String facture, String observations, int version) {

        static MouvementVue de(MouvementReserve m) {
            return new MouvementVue(m.getId(), m.getType(), m.getDate(), m.getCarburant(), m.getGallons(), m.getMontant(), m.getMesure(),
                    m.getEcartCumule(), m.getEcartAccepte(), m.isAnormal(), m.getFournisseur(), m.getFacture(), m.getObservations(), m.getVersion());
        }
    }
}
