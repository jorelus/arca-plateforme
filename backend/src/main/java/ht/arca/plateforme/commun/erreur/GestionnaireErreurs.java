package ht.arca.plateforme.commun.erreur;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les erreurs en réponses RFC 9457 (ProblemDetail), avec des messages en français. */
@RestControllerAdvice
public class GestionnaireErreurs {

    private static final Logger LOG = LoggerFactory.getLogger(GestionnaireErreurs.class);

    /** Refus prévu par une règle de gestion : le statut, le code et les détails viennent de l'exception. */
    @ExceptionHandler(ErreurMetier.class)
    ProblemDetail erreurMetier(ErreurMetier e) {
        ProblemDetail pb = ProblemDetail.forStatusAndDetail(e.getStatut(), e.getMessage());
        pb.setProperty("code", e.getCode());
        e.getDetails().forEach(pb::setProperty);
        return pb;
    }

    /** Saisie invalide : renvoie, champ par champ, le premier message à afficher à côté du champ. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e) {
        Map<String, String> champs = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(f -> champs.putIfAbsent(f.getField(), f.getDefaultMessage()));
        ProblemDetail pb = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Certains champs sont invalides.");
        pb.setProperty("code", "VALIDATION");
        pb.setProperty("champs", champs);
        return pb;
    }

    /** Permission manquante : même message partout, sans dire laquelle manque. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail accesRefuse(AccessDeniedException e) {
        ProblemDetail pb = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "Vous n'avez pas la permission d'effectuer cette action.");
        pb.setProperty("code", "INTERDIT");
        return pb;
    }

    /** Deux personnes ont modifié la même fiche en même temps : la seconde doit recharger la page. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail conflit(OptimisticLockingFailureException e) {
        ProblemDetail pb = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Cette fiche a été modifiée entre-temps. Rechargez la page et recommencez.");
        pb.setProperty("code", "CONFLIT");
        return pb;
    }

    /**
     * Contrainte de la base refusée (doublon, chevauchement) : le détail technique va au journal du serveur
     * seulement.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrite(DataIntegrityViolationException e) {
        LOG.warn("Contrainte de base de données refusée : {}", e.getMostSpecificCause().getMessage());
        ProblemDetail pb = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "L'opération contredit une règle de gestion (doublon ou chevauchement).");
        pb.setProperty("code", "CONTRAINTE");
        return pb;
    }
}
