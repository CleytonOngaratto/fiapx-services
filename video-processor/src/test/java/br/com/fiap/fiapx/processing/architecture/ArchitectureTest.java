package br.com.fiap.fiapx.processing.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "br.com.fiap.fiapx.processing",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domain_is_free_of_frameworks = noClasses()
            .that().resideInAPackage("..processing.domain..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("jakarta..", "io.quarkus..", "org.hibernate..", "com.fasterxml..");

    @ArchTest
    static final ArchRule usecase_does_not_see_infrastructure = noClasses()
            .that().resideInAPackage("..processing.usecase..")
            .should().dependOnClassesThat().resideInAPackage("..processing.infrastructure..");

    @ArchTest
    static final ArchRule usecase_does_not_see_adapters = noClasses()
            .that().resideInAPackage("..processing.usecase..")
            .should().dependOnClassesThat().resideInAPackage("..processing.adapter..");

    @ArchTest
    static final ArchRule domain_and_usecase_do_not_see_vendor_sdks = noClasses()
            .that().resideInAnyPackage("..processing.domain..", "..processing.usecase..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("software.amazon..", "com.rabbitmq..", "io.vertx..", "redis.clients..");

    @ArchTest
    static final ArchRule interactors_are_plain_classes = noClasses()
            .that().resideInAPackage("..processing.usecase.interactor..")
            .should().beAnnotatedWith("jakarta.enterprise.context.ApplicationScoped")
            .orShould().beAnnotatedWith("jakarta.inject.Singleton");
}
