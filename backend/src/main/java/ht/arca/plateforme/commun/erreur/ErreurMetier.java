package ht.arca.plateforme.commun.erreur;

import org.springframework.http.HttpStatus;

/**
 * Erreur prévue par les règles de gestion, renvoyée à l'utilisateur avec un message en français.
 */
public class ErreurMetier extends RuntimeException {

    private final String code;
    private final HttpStatus statut;

    public ErreurMetier(String code, String message) {
        this(code, message, HttpStatus.UNPROCESSABLE_CONTENT);
    }

    public ErreurMetier(String code, String message, HttpStatus statut) {
        super(message);
        this.code = code;
        this.statut = statut;
    }

    public static ErreurMetier introuvable(String message) {
        return new ErreurMetier("INTROUVABLE", message, HttpStatus.NOT_FOUND);
    }

    public static ErreurMetier interdit(String message) {
        return new ErreurMetier("INTERDIT", message, HttpStatus.FORBIDDEN);
    }

    public String getCode() { return code; }
    public HttpStatus getStatut() { return statut; }
}
