package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import ht.arca.plateforme.socle.service.PhotoService;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Page « Organigramme de l'ARCA » (D-56) : le schéma des entités actives et de leurs responsables,
 * ouvert en lecture à tout agent connecté. L'organigramme n'est pas une donnée métier cloisonnée ;
 * seuls le nom, la fonction et la photo du responsable sont montrés, rien d'autre de son compte.
 */
@RestController
public class OrganigrammeArcaControleur {

    private final OrganigrammeService organigramme;
    private final UtilisateurDepot utilisateurs;
    private final PhotoService photos;

    public OrganigrammeArcaControleur(OrganigrammeService organigramme, UtilisateurDepot utilisateurs,
                                      PhotoService photos) {
        this.organigramme = organigramme;
        this.utilisateurs = utilisateurs;
        this.photos = photos;
    }

    /** Entités actives avec leur responsable et leur adjoint ; un compte désactivé n'est pas montré. */
    @GetMapping("/api/organigramme")
    @Transactional(readOnly = true)
    public List<EntiteVue> schema() {
        List<Direction> actives = organigramme.lister().stream().filter(Direction::isActif).toList();
        Set<Long> ids = actives.stream().flatMap(d -> java.util.stream.Stream.of(d.getResponsableId(), d.getAdjointId()))
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Utilisateur> responsables = utilisateurs.findAllById(ids).stream()
                .filter(u -> u.getStatut() != StatutUtilisateur.DESACTIVE)
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        Map<Long, Long> versionsPhoto = photos.versions(responsables.keySet());
        return actives.stream().map(d -> {
            Utilisateur r = d.getResponsableId() == null ? null : responsables.get(d.getResponsableId());
            Utilisateur a = d.getAdjointId() == null ? null : responsables.get(d.getAdjointId());
            Long parentId = d.getParent() == null ? null : d.getParent().getId();
            return new EntiteVue(d.getId(), d.getCode(), d.getLibelle(), d.getSigle(), d.getType(), parentId,
                    d.getType().titreResponsable(),
                    vue(r, versionsPhoto), d.getType().titreAdjoint(), vue(a, versionsPhoto));
        }).toList();
    }

    private static ResponsableVue vue(Utilisateur u, Map<Long, Long> versionsPhoto) {
        return u == null ? null
                : new ResponsableVue(u.getId(), u.getPrenom(), u.getNom(), u.getFonction(), versionsPhoto.get(u.getId()));
    }

    public record EntiteVue(Long id, String code, String libelle, String sigle, TypeDirection type, Long parentId,
                            String titreResponsable, ResponsableVue responsable,
                            String titreAdjoint, ResponsableVue adjoint) {
    }

    public record ResponsableVue(Long id, String prenom, String nom, String fonction, Long photoVersion) {
    }
}
