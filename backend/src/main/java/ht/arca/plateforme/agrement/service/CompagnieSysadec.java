package ht.arca.plateforme.agrement.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Une compagnie d'assurance ou un intermédiaire tels que SYSADEC les décrit ;
 * {@link SysadecClient} ramène les deux listes de SYSADEC à cette forme.
 */
public record CompagnieSysadec(String id, String raisonSociale, String sigle, String type, String identifiantLegal,
                               String adresse, String telephone, String courriel, boolean active) {

    /** Champs comparés au registre, dans l'ordre d'affichage. */
    public Map<String, Object> versDonnees() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("raison_sociale", raisonSociale);
        m.put("sigle", sigle);
        m.put("type", type);
        m.put("identifiant_legal", identifiantLegal);
        m.put("adresse", adresse);
        m.put("telephone", telephone);
        m.put("courriel", courriel);
        m.put("active", active);
        return m;
    }
}
