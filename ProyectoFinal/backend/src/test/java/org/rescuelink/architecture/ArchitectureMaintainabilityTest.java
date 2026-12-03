package org.rescuelink.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Verificación Automatizada de Mantenibilidad y Flexibilidad (ISO/IEC 25010:2023 - Unidad 4).
 * Certifica Modularidad, Modificabilidad (Inversión de Dependencias Hexagonal), Ausencia de Ciclos
 * y Estandarización Estructural mediante ArchUnit.
 */
@DisplayName("ISO 25010 Mantenibilidad & Flexibilidad: Reglas Arquitectónicas con ArchUnit")
class ArchitectureMaintainabilityTest {

    private static JavaClasses importedClasses;

    @BeforeAll
    static void importProductionClasses() {
        importedClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("org.rescuelink");
    }

    @Test
    @DisplayName("1. [Modificabilidad - Hexagonal] Los servicios de negocio nunca dependen de adaptadores concretos ni controladores")
    void serviciosNoDebenDependerDeAdaptadoresNiControladores() {
        noClasses()
                .that().resideInAPackage("..service..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..adapter..", "..controller..", "..config..")
                .because("El núcleo de dominio solo debe acoplarse a puertos (interfaces), preservando el principio Open/Closed (OCP)")
                .check(importedClasses);
    }

    @Test
    @DisplayName("2. [Modularidad - Puertos] Los puertos hexagonales deben ser interfaces puras libres de infraestructura")
    void puertosDebenSerInterfacesDesacopladas() {
        noClasses()
                .that().resideInAPackage("..port..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..adapter..", "..service..", "..controller..", "..repository..")
                .check(importedClasses);
    }

    @Test
    @DisplayName("3. [Adaptabilidad - Adaptadores] Los adaptadores secundarios no deben invocar controladores ni repositorios")
    void adaptadoresAisladosDeCapasWebYPersistencia() {
        noClasses()
                .that().resideInAPackage("..adapter..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..controller..", "..repository..", "..service..")
                .check(importedClasses);
    }

    @Test
    @DisplayName("4. [Modularidad - Capas Web] Los controladores de dominio delegan en servicios sin saltar a repositorios")
    void controladoresDeDominioNoAccedenDirectamenteARepositorios() {
        noClasses()
                .that().resideInAPackage("..controller..")
                .and().doNotHaveSimpleName("AuthController")
                .should().dependOnClassesThat()
                .resideInAPackage("..repository..")
                .check(importedClasses);
    }

    @Test
    @DisplayName("5. [Mantenibilidad - Convenciones] Cohesión semántica en controladores REST y servicios de dominio")
    void convencionDeNombresYEstereotipos() {
        classes()
                .that().areAnnotatedWith(RestController.class)
                .should().resideInAPackage("..controller..")
                .andShould().haveSimpleNameEndingWith("Controller")
                .check(importedClasses);

        classes()
                .that().areAnnotatedWith(Service.class)
                .and().resideInAPackage("..service..")
                .should().haveSimpleNameEndingWith("Service")
                .check(importedClasses);
    }

    @Test
    @DisplayName("6. [Modularidad - Grafo Acíclico] Ausencia total de dependencias circulares entre paquetes del sistema")
    void paquetesLibresDeDependenciasCirculares() {
        SlicesRuleDefinition.slices()
                .matching("org.rescuelink.(*)..")
                .should().beFreeOfCycles()
                .check(importedClasses);
    }
}
