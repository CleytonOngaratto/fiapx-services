package br.com.fiap.fiapx.notification.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("br.com.fiap.fiapx");

    @Test
    void domain_is_framework_free() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("jakarta..", "io.quarkus..", "io.micrometer..", "com.rabbitmq..",
                        "com.fasterxml..")
                .check(CLASSES);
    }

    @Test
    void domain_depends_only_on_java_and_on_itself() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat()
                .resideOutsideOfPackages("java..", "..domain..")
                .check(CLASSES);
    }

    @Test
    void the_packages_are_free_of_cycles() {
        slices().matching("br.com.fiap.fiapx.(*).(*).(*)..")
                .should().beFreeOfCycles()
                .check(CLASSES);
    }

    @Test
    void usecase_does_not_depend_on_infrastructure() {
        noClasses()
                .that().resideInAPackage("..usecase..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
                .check(CLASSES);
    }

    @Test
    void usecase_does_not_depend_on_adapter() {
        noClasses()
                .that().resideInAPackage("..usecase..")
                .should().dependOnClassesThat().resideInAPackage("..adapter..")
                .check(CLASSES);
    }

    @Test
    void domain_and_usecase_do_not_know_the_mail_client_or_the_broker() {
        noClasses()
                .that().resideInAnyPackage("..domain..", "..usecase..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("io.quarkus.mailer..", "com.rabbitmq..", "io.vertx..")
                .check(CLASSES);
    }

    // O DoD do B3 pede a contagem CONFERIDA, nao so "ArchUnit verde": sem esta asercao, apagar uma
    // regra por engano nao reprova nada. O numero inclui este proprio metodo.
    @Test
    void every_architecture_rule_is_still_declared() {
        assertEquals(8, Arrays.stream(ArchitectureTest.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(Test.class))
                .count());
    }

    @Test
    void interactors_carry_no_injection_annotation() {
        noClasses()
                .that().resideInAPackage("..usecase.interactor..")
                .should().beAnnotatedWith("jakarta.enterprise.context.ApplicationScoped")
                .orShould().beAnnotatedWith("jakarta.inject.Singleton")
                .check(CLASSES);
    }
}
