package ht.arca.plateforme.rh.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Agent désigné pour une formation ; {@code present} reste vide jusqu'à sa réalisation. */
@Embeddable
public record ParticipantFormation(@Column(name = "agent_id", nullable = false) Long agentId, Boolean present) {
}
