package com.ligwen.suite.app;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** 检查编译后的类，而不只检查 POM。即使有人添加了传递依赖，也不能绕过业务边界。 */
class ModuleBoundariesTest {

    @Test
    void crmDomainAndApplicationDoNotDependOnStorageOrControllers() {
        var classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.ligwen.suite.crm");
        layeredArchitecture()
            .consideringOnlyDependenciesInAnyPackage("com.ligwen.suite.crm..")
            .layer("domain")
            .definedBy("..crm.domain..")
            .layer("ports")
            .definedBy("..crm.repository..")
            .layer("application")
            .definedBy("..crm.application..")
            .layer("storage")
            .definedBy("..crm.infrastructure..")
            .layer("web")
            .definedBy("..crm.controller..")
            .ensureAllClassesAreContainedInArchitecture()
            .whereLayer("domain")
            .mayNotAccessAnyLayer()
            .whereLayer("ports")
            .mayOnlyAccessLayers("domain")
            .whereLayer("application")
            .mayOnlyAccessLayers("domain", "ports")
            .whereLayer("storage")
            .mayOnlyAccessLayers("domain", "ports")
            .whereLayer("web")
            .mayOnlyAccessLayers("application", "domain")
            .check(classes);
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
            .that()
            .resideOutsideOfPackage("..crm.infrastructure..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework.jdbc..", "java.sql..", "javax.sql..")
            .check(classes);
    }

    @Test
    void businessModulesAreIndependentAndOnlyTheAppWiresEverything() {
        var classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.ligwen.suite");
        var architecture = layeredArchitecture()
            .consideringOnlyDependenciesInAnyPackage("com.ligwen.suite..")
            .layer("app")
            .definedBy("com.ligwen.suite", "com.ligwen.suite.app..")
            .layer("kernel")
            .definedBy("com.ligwen.suite.kernel..")
            .layer("crm")
            .definedBy("com.ligwen.suite.crm..")
            .layer("identity")
            .definedBy("com.ligwen.suite.identity..")
            .layer("operations")
            .definedBy("com.ligwen.suite.operations..")
            .layer("fulfillment")
            .definedBy("com.ligwen.suite.fulfillment..")
            .layer("finance")
            .definedBy("com.ligwen.suite.finance..")
            .layer("manufacturing")
            .definedBy("com.ligwen.suite.manufacturing..")
            .layer("reporting")
            .definedBy("com.ligwen.suite.reporting..")
            .layer("ai")
            .definedBy("com.ligwen.suite.ai..")
            .ensureAllClassesAreContainedInArchitecture()
            .whereLayer("app")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("kernel")
            .mayNotAccessAnyLayer()
            .whereLayer("reporting")
            .mayOnlyAccessLayers("kernel", "manufacturing", "finance")
            .whereLayer("ai")
            .mayOnlyAccessLayers("kernel", "reporting");
        for (var domain : java.util.List.of(
            "crm",
            "identity",
            "operations",
            "fulfillment",
            "finance",
            "manufacturing"
        )) {
            architecture = architecture.whereLayer(domain).mayOnlyAccessLayers("kernel");
        }
        architecture.check(classes);
    }
}
