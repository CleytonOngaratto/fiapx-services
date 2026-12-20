package br.com.fiap.fiapx.processing.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

@AnalyzeClasses(packages = "br.com.fiap.fiapx",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domain_is_free_of_frameworks = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("jakarta..", "io.quarkus..", "org.hibernate..", "com.fasterxml..");

    @ArchTest
    static final ArchRule domain_depends_only_on_java_and_on_itself = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat()
            .resideOutsideOfPackages("java..", "..domain..");

    @ArchTest
    static final ArchRule packages_are_free_of_cycles =
            slices().matching("br.com.fiap.fiapx.(*).(*).(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule usecase_does_not_see_infrastructure = noClasses()
            .that().resideInAPackage("..usecase..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule usecase_does_not_see_adapters = noClasses()
            .that().resideInAPackage("..usecase..")
            .should().dependOnClassesThat().resideInAPackage("..adapter..");

    @ArchTest
    static final ArchRule domain_and_usecase_do_not_see_vendor_sdks = noClasses()
            .that().resideInAnyPackage("..domain..", "..usecase..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("software.amazon..", "com.rabbitmq..", "io.vertx..", "redis.clients..");

    @ArchTest
    static final ArchRule interactors_are_plain_classes = noClasses()
            .that().resideInAPackage("..usecase.interactor..")
            .should().beAnnotatedWith("jakarta.enterprise.context.ApplicationScoped")
            .orShould().beAnnotatedWith("jakarta.inject.Singleton");

    // O DoD do B3 pede a contagem CONFERIDA, nao so "ArchUnit verde": sem esta asercao, apagar uma
    // regra por engano nao reprova nada.
    @Test
    void every_architecture_rule_is_still_declared() {
        assertEquals(7, Arrays.stream(ArchitectureTest.class.getDeclaredFields())
                .filter(field -> field.isAnnotationPresent(ArchTest.class))
                .count());
    }
}
