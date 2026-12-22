package ht.arca.plateforme.rh.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;

/** Prime d'un agent, en gourdes (responsabilité, transport, fin d'année…). */
@Embeddable
public record Prime(@Column(nullable = false, length = 100) String libelle,
                    @Column(nullable = false, precision = 14, scale = 2) BigDecimal montant,
                    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) Periodicite periodicite) {

    public enum Periodicite { MENSUELLE, ANNUELLE, PONCTUELLE }
}
