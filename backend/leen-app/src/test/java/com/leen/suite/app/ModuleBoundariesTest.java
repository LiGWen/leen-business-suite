package com.leen.suite.app;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.leen.suite.kernel.ErrorCode;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** 检查编译后的类，而不只检查 POM。即使有人添加了传递依赖，也不能绕过业务边界。 */
class ModuleBoundariesTest {

    @Test
    void crmDomainAndApplicationDoNotDependOnStorageOrControllers() {
        var classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.leen.suite.crm");
        layeredArchitecture()
            .consideringOnlyDependenciesInAnyPackage("com.leen.suite.crm..")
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
            .resideInAnyPackage(
                "org.springframework.jdbc..",
                "java.sql..",
                "javax.sql..",
                "com.baomidou..",
                "org.apache.ibatis..",
                "org.mybatis..",
                "com.leen.suite.persistence.."
            )
            .check(classes);
    }

    @Test
    void publicErrorCodesAreUniqueAcrossModules() {
        var classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.leen.suite");
        var names = new java.util.HashSet<String>();
        names.add("OK");
        for (var type : classes) {
            if (!type.isEnum() || !type.isAssignableTo(ErrorCode.class)) continue;
            for (var value : type.reflect().getEnumConstants()) {
                var code = (ErrorCode) value;
                org.assertj.core.api.Assertions.assertThat(names.add(code.name()))
                    .as("错误码重复：%s", code.name())
                    .isTrue();
                org.assertj.core.api.Assertions.assertThat(code.status()).isBetween(400, 599);
            }
        }
        org.assertj.core.api.Assertions.assertThat(names).contains(
            "FORBIDDEN",
            "CRM_INVALID_QUOTE",
            "IAM_DEPARTMENT_CONFLICT"
        );
    }

    @Test
    void businessModulesAreIndependentAndOnlyTheAppWiresEverything() {
        var classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.leen.suite");
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework.jdbc..", "java.sql..", "javax.sql..")
            .because("应用数据访问统一通过 Mapper；独立 JDBC 仅供测试夹具使用")
            .check(classes);
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
            .that()
            .resideInAnyPackage("..kernel..", "..domain..", "..controller..", "..application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                "org.apache.ibatis..",
                "com.baomidou..",
                "org.mybatis..",
                "com.leen.suite.persistence.."
            )
            .check(classes);
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
            .that()
            .resideInAnyPackage("..kernel..", "..domain..", "..application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework.web..", "org.springframework.http..", "org.mapstruct..")
            .because("业务拒绝使用错误码；HTTP 和对象映射留在适配层")
            .check(classes);
        var architecture = layeredArchitecture()
            .consideringOnlyDependenciesInAnyPackage("com.leen.suite..")
            .layer("app")
            .definedBy("com.leen.suite", "com.leen.suite.app..")
            .layer("storageSupport")
            .definedBy("com.leen.suite.persistence..")
            .layer("kernel")
            .definedBy("com.leen.suite.kernel..")
            .layer("crm")
            .definedBy("com.leen.suite.crm..")
            .layer("identity")
            .definedBy("com.leen.suite.identity..")
            .layer("operations")
            .definedBy("com.leen.suite.operations..")
            .layer("fulfillment")
            .definedBy("com.leen.suite.fulfillment..")
            .layer("finance")
            .definedBy("com.leen.suite.finance..")
            .layer("manufacturing")
            .definedBy("com.leen.suite.manufacturing..")
            .layer("reporting")
            .definedBy("com.leen.suite.reporting..")
            .layer("ai")
            .definedBy("com.leen.suite.ai..")
            .ensureAllClassesAreContainedInArchitecture()
            .whereLayer("app")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("storageSupport")
            .mayNotAccessAnyLayer()
            .whereLayer("storageSupport")
            .mayOnlyBeAccessedByLayers("app", "crm", "identity", "manufacturing")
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
            architecture = architecture.whereLayer(domain).mayOnlyAccessLayers("kernel", "storageSupport");
        }
        architecture.check(classes);
    }
}
