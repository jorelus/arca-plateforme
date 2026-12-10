package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import java.util.Map;

/**
 * Un événement à inscrire au journal d'audit. Les valeurs avant/après ne contiennent
 * jamais de mot de passe, de secret ni de jeton.
 */
public record EvenementAudit(
        Module module,
        ActionAudit action,
        String entiteType,
        String entiteId,
        String resume,
        Map<String, Object> valeursAvant,
        Map<String, Object> valeursApres,
        boolean succes,
        Long utilisateurId,
        String identifiantSaisi) {

    public EvenementAudit avecResume(String nouveauResume) {
        return new EvenementAudit(module, action, entiteType, entiteId, nouveauResume, valeursAvant, valeursApres,
                succes, utilisateurId, identifiantSaisi);
    }

    public static Builder de(Module module, ActionAudit action, String resume) {
        return new Builder(module, action, resume);
    }

    public static final class Builder {
        private final Module module;
        private final ActionAudit action;
        private final String resume;
        private String entiteType;
        private String entiteId;
        private Map<String, Object> avant;
        private Map<String, Object> apres;
        private boolean succes = true;
        private Long utilisateurId;
        private String identifiantSaisi;

        private Builder(Module module, ActionAudit action, String resume) {
            this.module = module;
            this.action = action;
            this.resume = resume;
        }

        public Builder entite(String type, Object id) {
            this.entiteType = type;
            this.entiteId = id == null ? null : String.valueOf(id);
            return this;
        }

        public Builder avant(Map<String, Object> valeurs) { this.avant = valeurs; return this; }
        public Builder apres(Map<String, Object> valeurs) { this.apres = valeurs; return this; }
        public Builder echec() { this.succes = false; return this; }

        /** Auteur explicite (connexion, tâche système) ; sinon l'utilisateur connecté. */
        public Builder auteur(Long utilisateurId, String identifiantSaisi) {
            this.utilisateurId = utilisateurId;
            this.identifiantSaisi = identifiantSaisi;
            return this;
        }

        public EvenementAudit construire() {
            return new EvenementAudit(module, action, entiteType, entiteId, resume, avant, apres,
                    succes, utilisateurId, identifiantSaisi);
        }
    }
}
