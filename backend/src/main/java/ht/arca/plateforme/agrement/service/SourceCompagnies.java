package ht.arca.plateforme.agrement.service;

import java.util.List;

/** Fournit la liste des compagnies de SYSADEC (CER-01). */
public interface SourceCompagnies {

    /** Description courte, inscrite avec chaque import (adresse de l'API ou « bouchon »). */
    String description();

    List<CompagnieSysadec> lire();
}
