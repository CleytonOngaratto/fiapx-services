package br.com.fiap.fiapx.video.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.fiap.fiapx.video.infrastructure.messaging.EventPublisher;
import br.com.fiap.fiapx.video.infrastructure.messaging.OutboxRelay;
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
                .resideInAnyPackage("jakarta..", "io.quarkus..", "org.hibernate..", "org.mapstruct..",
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

    // O DoD do B3 pede a contagem CONFERIDA, nao so "ArchUnit verde": sem esta asercao, apagar uma
    // regra por engano nao reprova nada. O numero inclui este proprio metodo.
    @Test
    void every_architecture_rule_is_still_declared() {
        assertEquals(13, Arrays.stream(ArchitectureTest.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(Test.class))
                .count());
    }

    @Test
    void usecase_does_not_depend_on_adapter() {
        noClasses()
                .that().resideInAPackage("..usecase..")
                .should().dependOnClassesThat().resideInAPackage("..adapter..")
                .check(CLASSES);
    }

    @Test
    void domain_and_usecase_do_not_know_external_providers() {
        noClasses()
                .that().resideInAnyPackage("..domain..", "..usecase..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("software.amazon..", "com.rabbitmq..", "io.vertx..", "redis.clients..")
                .check(CLASSES);
    }

    @Test
    void interactors_carry_no_injection_annotation() {
        noClasses()
                .that().resideInAPackage("..usecase.interactor..")
                .should().beAnnotatedWith("jakarta.enterprise.context.ApplicationScoped")
                .orShould().beAnnotatedWith("jakarta.inject.Singleton")
                .check(CLASSES);
    }

    @Test
    void identity_and_video_do_not_know_each_other() {
        noClasses()
                .that().resideInAPackage("..identity..")
                .should().dependOnClassesThat().resideInAPackage("..video..")
                .check(CLASSES);

        noClasses()
                .that().resideInAPackage("..video..")
                .should().dependOnClassesThat().resideInAPackage("..identity..")
                .check(CLASSES);
    }

    @Test
    void domain_and_usecase_do_not_know_jpa() {
        noClasses()
                .that().resideInAnyPackage("..domain..", "..usecase..")
                .should().dependOnClassesThat().resideInAPackage("jakarta.persistence..")
                .check(CLASSES);
    }

    // ..infrastructure.. entra na lista permitida porque o VideoEntityMapper mora em
    // infrastructure.mapper e toca VideoJpaEntity legitimamente: sem isso a regra reprovaria
    // codigo correto.
    @Test
    void only_gateways_and_infrastructure_touch_persistence_entities() {
        noClasses()
                .that().resideOutsideOfPackages("..adapter.gateway..", "..infrastructure..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure.persistence..")
                .check(CLASSES);
    }

    @Test
    void only_the_outbox_relay_publishes() {
        noClasses()
                .that().doNotHaveFullyQualifiedName(OutboxRelay.class.getName())
                .and().doNotHaveFullyQualifiedName(EventPublisher.class.getName())
                .should().dependOnClassesThat()
                .haveFullyQualifiedName(EventPublisher.class.getName())
                .check(CLASSES);
    }

    // Substitui quarkus.security.jaxrs.deny-unannotated-endpoints, que fica no default: se o
    // health passasse a exigir token a startupProbe falharia 30 vezes e o pod entraria em
    // CrashLoop. Aqui a mesma protecao sai sem risco de runtime.
    //
    // A anotacao e exigida na CLASSE de proposito. Um resource que anotasse so os metodos
    // (@RolesAllowed por operacao, que e idiomatico) seria seguro e esta regra o reprovaria:
    // a postura e "todo controller declara seu default na classe", que e mais forte do que o
    // flag que ela substitui. Nao enfraqueca a regra para acomodar tal resource — anote a
    // classe tambem.
    @Test
    void every_controller_declares_its_authentication_default() {
        classes()
                .that().resideInAPackage("..adapter.controller..")
                .should().beAnnotatedWith("io.quarkus.security.Authenticated")
                .orShould().beAnnotatedWith("jakarta.annotation.security.PermitAll")
                .check(CLASSES);
    }
}
