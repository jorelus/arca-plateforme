package ht.arca.plateforme.agrement.api;

import ht.arca.plateforme.agrement.domaine.Compagnie;
import ht.arca.plateforme.agrement.domaine.StatutCertificat;
import ht.arca.plateforme.agrement.domaine.StatutCompagnie;
import ht.arca.plateforme.agrement.service.CertificatService;
import ht.arca.plateforme.agrement.service.PermissionsAgrement;
import org.springframework.stereotype.Component;

/** Ajoute à la fiche d'une compagnie ses certificats et l'action « générer » quand elle est possible. */
@Component
class CertificatsDeLaFiche implements CompagnieControleur.ComplementFiche {

    private final CertificatService certificats;

    CertificatsDeLaFiche(CertificatService certificats) {
        this.certificats = certificats;
    }

    /**
     * Ajoute les certificats à la fiche de la compagnie, et l'action de générer si l'approbation en vigueur n'a pas
     * encore le sien.
     */
    @Override
    public void completer(Compagnie c, CompagnieControleur.FicheVue fiche) {
        var liste = certificats.deLaCompagnie(c.getId()).stream().map(CertificatControleur.CertificatVue::de).toList();
        fiche.complements().put("certificats", liste);
        boolean dejaPourApprobation = fiche.approbationEnVigueur() != null && certificats.deLaCompagnie(c.getId()).stream()
                .anyMatch(x -> x.getStatut() != StatutCertificat.ANNULE
                        && x.getDecisionId().equals(fiche.approbationEnVigueur().id()));
        if (c.getStatut() == StatutCompagnie.AGREEE && c.isFicheControlee() && fiche.approbationEnVigueur() != null
                && !dejaPourApprobation && certificats.peut(PermissionsAgrement.CERTIFICAT_GENERER, c.getDirectionId())) {
            fiche.actions().add("GENERER_CERTIFICAT");
        }
    }
}
