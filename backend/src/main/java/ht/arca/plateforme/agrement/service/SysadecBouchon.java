package ht.arca.plateforme.agrement.service;

import java.util.List;

/**
 * Bouchon de SYSADEC, utilisé tant que l'adresse de son API n'est pas configurée
 * ({@code arca.agrement.sysadec.url} vide) : quelques compagnies fictives pour essayer la reprise.
 */
public class SysadecBouchon implements SourceCompagnies {

    @Override
    public String description() {
        return "Bouchon (SYSADEC non branché)";
    }

    /** Compagnies fictives, pour essayer la reprise sans SYSADEC. */
    @Override
    public List<CompagnieSysadec> lire() {
        return List.of(
                new CompagnieSysadec("C-DEMO-1", "Compagnie Exemple d'Assurances S.A.", "CEA", "ASSUREUR",
                        "000-000-001", "Port-au-Prince", null, null, true),
                new CompagnieSysadec("C-DEMO-2", "Assurances du Nord Exemple S.A.", "ANE", "ASSUREUR",
                        "000-000-002", "Port-au-Prince", null, null, true),
                new CompagnieSysadec("I-DEMO-3", "Cabinet de Courtage Exemple", null, "COURTIER",
                        "000-000-003", "Pétion-Ville", null, null, true),
                new CompagnieSysadec("I-DEMO-4", "Agence Générale Exemple", null, "AGENT_GENERAL",
                        "000-000-004", "Cap-Haïtien", null, null, true),
                new CompagnieSysadec("C-DEMO-5", "Ancienne Compagnie Exemple", null, "ASSUREUR",
                        "000-000-005", "Port-au-Prince", null, null, false));
    }
}
