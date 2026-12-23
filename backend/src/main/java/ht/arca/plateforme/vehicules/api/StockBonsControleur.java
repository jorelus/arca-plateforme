package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.service.StockBonsService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Stock de bons de carburant de la logistique, par numéro de série. */
@RestController
@RequestMapping("/api/vehicules/stock-bons")
public class StockBonsControleur {

    private final StockBonsService service;

    public StockBonsControleur(StockBonsService service) {
        this.service = service;
    }

    @GetMapping
    public StockBonsService.Situation situation() {
        return service.situation();
    }

    /** Où est le bon qui porte ce numéro ? Plusieurs valeurs peuvent avoir le même. */
    @GetMapping("/numeros")
    public List<StockBonsService.Situe> chercher(@RequestParam String q) {
        return service.chercher(q);
    }

    @PostMapping("/achats")
    @ResponseStatus(HttpStatus.CREATED)
    public Cree acheter(@RequestBody StockBonsService.SaisieLot s) {
        return new Cree(service.acheter(s));
    }

    @DeleteMapping("/achats/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long id) {
        service.supprimerLot(id);
    }

    @PostMapping("/controle")
    public StockBonsService.Controle controler(@RequestBody StockBonsService.SaisieControle s) {
        return service.controler(s);
    }

    @PostMapping("/numeros/{id}/perte")
    public StockBonsService.Situe perdu(@PathVariable Long id, @RequestBody StockBonsService.SaisiePerte s) {
        return service.declarerPerdu(id, s);
    }

    @PostMapping("/numeros/{id}/retrouve")
    public StockBonsService.Situe retrouve(@PathVariable Long id) {
        return service.declarerRetrouve(id);
    }

    public record Cree(Long id) {
    }
}
