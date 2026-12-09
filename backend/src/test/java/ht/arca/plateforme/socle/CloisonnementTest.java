package ht.arca.plateforme.socle;

import static ht.arca.plateforme.socle.domaine.TypeDirection.DIRECTION;
import static ht.arca.plateforme.socle.domaine.TypeDirection.SERVICE;
import static ht.arca.plateforme.socle.domaine.TypeDirection.SECTION;
import static org.assertj.core.api.Assertions.assertThat;

import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** RG-05 et annexe A.6 : un agent voit les directions que ses rôles actifs couvrent. */
class CloisonnementTest extends TestSocleBase {

    @Autowired CloisonnementService cloisonnement;

    Direction daf, dafLogistique, dafLogistiqueMagasin, dj;

    @BeforeEach
    void organigramme() {
        daf = creerDirection("DAF", DIRECTION, dg());
        dafLogistique = creerDirection("SL", SERVICE, daf);
        dafLogistiqueMagasin = creerDirection("MAG", SECTION, dafLogistique);
        dj = creerDirection("DJ", DIRECTION, dg());
    }

    private Perimetre perimetre(Utilisateur u, String permission) {
        return cloisonnement.perimetre(droits.charger(utilisateurs.findById(u.getId()).orElseThrow()), permission);
    }

    @Test
    void laPorteeDescendDansLArbre() {
        Utilisateur u = creerUtilisateur(identifiantUnique("lecteur"), "MotDePasse-2026", false);
        attribuer(u, "DIRECTION_GENERALE", daf, LocalDate.now(), null);

        Perimetre p = perimetre(u, "SOCLE_ORGANIGRAMME_LIRE");
        assertThat(p.touteLArca()).isFalse();
        assertThat(p.directions()).containsExactlyInAnyOrder(daf.getId(), dafLogistique.getId(), dafLogistiqueMagasin.getId());
        assertThat(p.couvre(dj.getId())).isFalse();
    }

    @Test
    void sansSousDirectionsLaPorteeSeLimiteALaDirection() {
        Utilisateur u = creerUtilisateur(identifiantUnique("lecteur"), "MotDePasse-2026", false);
        AttributionRole a = attribuer(u, "DIRECTION_GENERALE", daf, LocalDate.now(), null);
        a.setInclutSousDirections(false);
        attributions.save(a);

        assertThat(perimetre(u, "SOCLE_ORGANIGRAMME_LIRE").directions()).containsExactly(daf.getId());
    }

    @Test
    void uneAttributionSansDirectionCouvreToutLArca() {
        Utilisateur u = creerUtilisateur(identifiantUnique("auditeur"), "MotDePasse-2026", false);
        attribuer(u, "AUDITEUR_INTERNE", null, LocalDate.now(), null);
        assertThat(perimetre(u, "SOCLE_AUDIT_LIRE").touteLArca()).isTrue();
    }

    @Test
    void unePermissionNeVautQueSurLaPorteeDuRoleQuiLApporte() {
        Utilisateur u = creerUtilisateur(identifiantUnique("mixte"), "MotDePasse-2026", false);
        attribuer(u, "AUDITEUR_INTERNE", dj, LocalDate.now(), null);      // audit sur la DJ
        attribuer(u, "DIRECTION_GENERALE", null, LocalDate.now(), null);  // organigramme partout

        assertThat(perimetre(u, "SOCLE_AUDIT_LIRE").directions()).containsExactly(dj.getId());
        assertThat(perimetre(u, "SOCLE_ORGANIGRAMME_LIRE").touteLArca()).isTrue();
        assertThat(perimetre(u, "SOCLE_UTILISATEUR_GERER").estVide()).isTrue();
    }

    @Test
    void lesRolesEchusOuRetiresNeComptentPas() {
        Utilisateur u = creerUtilisateur(identifiantUnique("ancien"), "MotDePasse-2026", false);
        attribuer(u, "AUDITEUR_INTERNE", daf, LocalDate.now().minusDays(10), LocalDate.now().minusDays(1));
        AttributionRole retiree = attribuer(u, "AUDITEUR_INTERNE", dj, LocalDate.now(), null);
        retiree.retirer(java.time.Instant.now(), null);
        attributions.save(retiree);
        assertThat(perimetre(u, "SOCLE_AUDIT_LIRE").estVide()).isTrue();
    }
}
