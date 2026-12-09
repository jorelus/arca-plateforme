package ht.arca.plateforme.socle.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Colonnes de suivi communes à toutes les tables métier (annexe A.1) et verrouillage optimiste.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class EntiteSuivie {

    @CreatedDate
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @CreatedBy
    @Column(name = "cree_par", updatable = false)
    private Long creePar;

    @LastModifiedDate
    @Column(name = "modifie_le", insertable = false)
    private Instant modifieLe;

    @LastModifiedBy
    @Column(name = "modifie_par", insertable = false)
    private Long modifiePar;

    @Version
    @Column(nullable = false)
    private int version;

    public Instant getCreeLe() { return creeLe; }
    public Long getCreePar() { return creePar; }
    public Instant getModifieLe() { return modifieLe; }
    public Long getModifiePar() { return modifiePar; }
    public int getVersion() { return version; }
}
