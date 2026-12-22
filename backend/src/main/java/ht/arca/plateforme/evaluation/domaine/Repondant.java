package ht.arca.plateforme.evaluation.domaine;

/** Qui répond à la question : l'agent, son supérieur, ou les deux (autoévaluation puis évaluation). */
public enum Repondant {
    AGENT, SUPERIEUR, LES_DEUX;

    public boolean agentRepond() {
        return this != SUPERIEUR;
    }

    public boolean superieurRepond() {
        return this != AGENT;
    }
}
