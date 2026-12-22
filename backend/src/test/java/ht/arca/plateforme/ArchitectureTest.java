package ht.arca.plateforme;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Règles d'architecture du monolithe modulaire (dossier de conception, section 8.1).
 */
@AnalyzeClasses(packages = "ht.arca.plateforme", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String[] MODULES_METIER = {
        "..agrement..", "..stock..", "..vehicules..", "..patrimoine..", "..rh..", "..archives..", "..evaluation.."
    };

    @ArchTest
    static final ArchRule le_socle_ne_depend_d_aucun_module_metier = noClasses()
            .that().resideInAPackage("ht.arca.plateforme.socle..")
            .should().dependOnClassesThat().resideInAnyPackage(MODULES_METIER)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule commun_ne_depend_d_aucun_module = noClasses()
            .that().resideInAPackage("ht.arca.plateforme.commun..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "ht.arca.plateforme.socle..", "ht.arca.plateforme.agrement..",
                    "ht.arca.plateforme.stock..", "ht.arca.plateforme.vehicules..",
                    "ht.arca.plateforme.patrimoine..", "ht.arca.plateforme.rh..",
                    "ht.arca.plateforme.archives..", "ht.arca.plateforme.evaluation..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule pas_de_cycle_entre_modules = slices()
            .matching("ht.arca.plateforme.(*)..")
            .should().beFreeOfCycles()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule le_depot_n_appelle_pas_l_api = noClasses()
            .that().resideInAPackage("..depot..")
            .should().dependOnClassesThat().resideInAnyPackage("..api..", "..service..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule le_domaine_n_appelle_ni_service_ni_api = noClasses()
            .that().resideInAPackage("..domaine..")
            .should().dependOnClassesThat().resideInAnyPackage("..api..", "..service..")
            .allowEmptyShould(true);
}
