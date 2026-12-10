package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.Presence;
import ht.arca.plateforme.rh.domaine.SourcePresence;
import ht.arca.plateforme.rh.domaine.StatutPresence;
import ht.arca.plateforme.rh.service.PresenceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Présences et absences (RH-03, D-36). */
@RestController
@RequestMapping("/api/rh")
public class PresenceControleur {

    private static final String CONSULTER = "hasAnyAuthority('RH_PRESENCE_CONSULTER', 'RH_PRESENCE_SAISIR')";

    private final PresenceService service;

    public PresenceControleur(PresenceService service) {
        this.service = service;
    }

    @GetMapping("/presences")
    @PreAuthorize(CONSULTER)
    public List<LigneVue> feuille(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                  @RequestParam(required = false) Long directionId) {
        return service.feuille(date, directionId).stream().map(LigneVue::de).toList();
    }

    @PutMapping("/presences")
    @PreAuthorize("hasAuthority('RH_PRESENCE_SAISIR')")
    public Map<String, Integer> enregistrer(@Valid @RequestBody SaisieFeuille s) {
        return Map.of("enregistrees", service.enregistrer(s.date(), s.lignes().stream()
                .map(l -> new PresenceService.Saisie(l.agentId(), l.statut(), l.heureArrivee(), l.heureDepart(), l.motif()))
                .toList()));
    }

    @PostMapping("/presences/import")
    @PreAuthorize("hasAuthority('RH_PRESENCE_SAISIR')")
    public PresenceService.Import importer(@RequestParam("fichier") MultipartFile fichier) throws IOException {
        return service.importer(fichier.getBytes());
    }

    @GetMapping("/presences/recapitulatif")
    @PreAuthorize(CONSULTER)
    public List<RecapVue> recapitulatif(@RequestParam String mois, @RequestParam(required = false) Long directionId) {
        return service.recapitulatif(YearMonth.parse(mois), directionId).stream().map(RecapVue::de).toList();
    }

    @GetMapping("/agents/{id}/presences")
    public List<PresenceVue> historique(@PathVariable Long id,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return service.historique(id, du, au).stream().map(PresenceVue::de).toList();
    }

    public record SaisieLigne(@NotNull Long agentId, StatutPresence statut, LocalTime heureArrivee,
                              LocalTime heureDepart, @Size(max = 300) String motif) {
    }

    public record SaisieFeuille(@NotNull LocalDate date, @NotNull List<@Valid SaisieLigne> lignes) {
    }

    public record PresenceVue(Long id, LocalDate date, StatutPresence statut, LocalTime heureArrivee,
                              LocalTime heureDepart, String motif, SourcePresence source) {
        static PresenceVue de(Presence p) {
            return p == null ? null : new PresenceVue(p.getId(), p.getDate(), p.getStatut(), p.getHeureArrivee(),
                    p.getHeureDepart(), p.getMotif(), p.getSource());
        }
    }

    public record LigneVue(Long agentId, String matricule, String nom, String prenom, Long directionId,
                           PresenceVue presence, String conge) {
        static LigneVue de(PresenceService.Ligne l) {
            Agent a = l.agent();
            return new LigneVue(a.getId(), a.getMatricule(), a.getNom(), a.getPrenom(), a.getDirectionId(),
                    PresenceVue.de(l.presence()), l.conge());
        }
    }

    public record RecapVue(Long agentId, String matricule, String nom, String prenom, Map<StatutPresence, Integer> jours,
                           int joursConge, int joursOuvrables, int nonRenseignes) {
        static RecapVue de(PresenceService.Recapitulatif r) {
            Agent a = r.agent();
            return new RecapVue(a.getId(), a.getMatricule(), a.getNom(), a.getPrenom(), r.jours(), r.joursConge(),
                    r.joursOuvrables(), r.nonRenseignes());
        }
    }
}
