package com.marun.hotel;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.marun.hotel", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTests {

    @ArchTest
    static final ArchRule domainDoesNotDependOnOtherLayers = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.marun.hotel.persistence..", "com.marun.hotel.storage..", "com.marun.hotel.security..",
                    "com.marun.hotel.service..", "com.marun.hotel.web..", "com.marun.hotel.config..");

    /** Domain JPA anotasyonlarını kullanabilir, Spring'i kullanamaz. */
    @ArchTest
    static final ArchRule domainDoesNotDependOnSpring = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("org.springframework..");

    @ArchTest
    static final ArchRule webDoesNotAccessPersistence = noClasses()
            .that().resideInAPackage("..web..")
            .should().dependOnClassesThat().resideInAPackage("com.marun.hotel.persistence..");

    /** Servisler depolamayı yalnızca domain'deki FileStorage arayüzü üzerinden kullanır. */
    @ArchTest
    static final ArchRule serviceDoesNotDependOnStorage = noClasses()
            .that().resideInAPackage("com.marun.hotel.service..")
            .should().dependOnClassesThat().resideInAPackage("com.marun.hotel.storage..");

    /** Yetki kontrolü servisleri çağırmaz; servisler yetki kontrolünü çağırır. */
    @ArchTest
    static final ArchRule securityDoesNotDependOnServiceOrWeb = noClasses()
            .that().resideInAPackage("com.marun.hotel.security..")
            .should().dependOnClassesThat().resideInAnyPackage("com.marun.hotel.service..", "com.marun.hotel.web..");

    @ArchTest
    static final ArchRule onlyStorageUsesMinio = noClasses()
            .that().resideOutsideOfPackage("com.marun.hotel.storage..")
            .should().dependOnClassesThat().resideInAPackage("io.minio..");
}
