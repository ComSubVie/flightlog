package com.flightlog.backend.architecture;

import com.flightlog.backend.airfield.Airfield;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackendArchitectureTest {
    private static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORIES = noClasses()
            .that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAssignableTo(Repository.class);

    private static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_ENTITIES = noClasses()
            .that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAnnotatedWith(Entity.class);

    private static final ArchRule SERVICES_DO_NOT_DEPEND_ON_CONTROLLERS = noClasses()
            .that().areAnnotatedWith(Service.class)
            .should().dependOnClassesThat().areAnnotatedWith(RestController.class);

    private static final ArchRule REPOSITORIES_DO_NOT_DEPEND_ON_SERVICES = noClasses()
            .that().areInterfaces().and().areAssignableTo(Repository.class)
            .should().dependOnClassesThat().areAnnotatedWith(Service.class);

    private static final ArchRule REPOSITORIES_DO_NOT_DEPEND_ON_CONTROLLERS = noClasses()
            .that().areInterfaces().and().areAssignableTo(Repository.class)
            .should().dependOnClassesThat().areAnnotatedWith(RestController.class);

    private static final List<Class<?>> TEST_FIXTURES = List.of(
            ControllerWithRepository.class,
            ControllerWithEntity.class,
            ControllerWithService.class,
            FixtureRepository.class,
            ServiceWithController.class,
            ServiceWithRepository.class,
            ControllerFixture.class,
            ServiceFixture.class,
            RepositoryWithService.class,
            RepositoryWithController.class,
            AllowedRepository.class
    );

    @Test
    void controllersRejectRepositoriesAndEntities() {
        CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORIES.check(importProductionClasses());
        CONTROLLERS_DO_NOT_DEPEND_ON_ENTITIES.check(importProductionClasses());

        assertRuleRejects(
                CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORIES,
                importFixtures(ControllerWithRepository.class, FixtureRepository.class),
                ControllerWithRepository.class
        );
        assertRuleRejects(
                CONTROLLERS_DO_NOT_DEPEND_ON_ENTITIES,
                importFixtures(ControllerWithEntity.class, Airfield.class),
                ControllerWithEntity.class
        );
        assertRuleAccepts(
                CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORIES,
                importFixtures(ControllerWithService.class, ServiceFixture.class),
                ControllerWithService.class
        );
        assertRuleAccepts(
                CONTROLLERS_DO_NOT_DEPEND_ON_ENTITIES,
                importFixtures(ControllerWithService.class, ServiceFixture.class),
                ControllerWithService.class
        );
    }

    @Test
    void servicesRejectControllers() {
        SERVICES_DO_NOT_DEPEND_ON_CONTROLLERS.check(importProductionClasses());

        assertRuleRejects(
                SERVICES_DO_NOT_DEPEND_ON_CONTROLLERS,
                importFixtures(ServiceWithController.class, ControllerFixture.class),
                ServiceWithController.class
        );
        assertRuleAccepts(
                SERVICES_DO_NOT_DEPEND_ON_CONTROLLERS,
                importFixtures(ServiceWithRepository.class, FixtureRepository.class, Airfield.class),
                ServiceWithRepository.class
        );
    }

    @Test
    void repositoriesRejectServicesAndControllers() {
        REPOSITORIES_DO_NOT_DEPEND_ON_SERVICES.check(importProductionClasses());
        REPOSITORIES_DO_NOT_DEPEND_ON_CONTROLLERS.check(importProductionClasses());

        assertRuleRejects(
                REPOSITORIES_DO_NOT_DEPEND_ON_SERVICES,
                importFixtures(RepositoryWithService.class, ServiceFixture.class, Airfield.class),
                RepositoryWithService.class
        );
        assertRuleRejects(
                REPOSITORIES_DO_NOT_DEPEND_ON_CONTROLLERS,
                importFixtures(RepositoryWithController.class, ControllerFixture.class, Airfield.class),
                RepositoryWithController.class
        );
        assertRuleAccepts(
                REPOSITORIES_DO_NOT_DEPEND_ON_SERVICES,
                importFixtures(AllowedRepository.class, Airfield.class),
                AllowedRepository.class
        );
        assertRuleAccepts(
                REPOSITORIES_DO_NOT_DEPEND_ON_CONTROLLERS,
                importFixtures(AllowedRepository.class, Airfield.class),
                AllowedRepository.class
        );
    }

    @Test
    void productionAnalysisExcludesTestFixtures() {
        JavaClasses production = importProductionClasses();

        assertFalse(production.isEmpty(), "Production analysis imported no classes");
        assertTrue(production.stream().allMatch(javaClass ->
                        javaClass.getPackageName().equals("com.flightlog.backend")
                                || javaClass.getPackageName().startsWith("com.flightlog.backend.")),
                "Production analysis imported a class outside com.flightlog.backend");
        for (Class<?> fixture : TEST_FIXTURES) {
            assertFalse(production.stream().anyMatch(javaClass -> javaClass.getName().equals(fixture.getName())),
                    () -> "Production analysis imported test fixture " + fixture.getName());
        }
    }

    private static JavaClasses importProductionClasses() {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.flightlog.backend");
    }

    private static JavaClasses importFixtures(Class<?>... fixtures) {
        return new ClassFileImporter().importClasses(fixtures);
    }

    private static void assertRuleRejects(ArchRule rule, JavaClasses classes, Class<?> rejectedClass) {
        EvaluationResult result = rule.evaluate(classes);
        assertTrue(result.hasViolation(), () -> "Expected a violation for " + rejectedClass.getName());
        assertTrue(result.getFailureReport().getDetails().stream()
                        .anyMatch(detail -> detail.contains(rejectedClass.getName())),
                () -> "Violation did not name " + rejectedClass.getName() + ": " + result.getFailureReport());
    }

    private static void assertRuleAccepts(ArchRule rule, JavaClasses classes, Class<?> allowedClass) {
        EvaluationResult result = rule.evaluate(classes);
        assertFalse(result.hasViolation(),
                () -> "Unexpected violation for allowed class " + allowedClass.getName() + ": "
                        + result.getFailureReport());
    }

    interface FixtureRepository extends Repository<Airfield, Long> {
        Airfield findFixtureEntity();
    }

    @RestController
    static class ControllerWithRepository {
        private FixtureRepository repository;
    }

    @RestController
    static class ControllerWithEntity {
        private Airfield entity;
    }

    @RestController
    static class ControllerWithService {
        private ServiceFixture service;
    }

    @Service
    static class ServiceFixture {
    }

    @Service
    static class ServiceWithController {
        private ControllerFixture controller;
    }

    @Service
    static class ServiceWithRepository {
        private FixtureRepository repository;
    }

    @RestController
    static class ControllerFixture {
    }

    interface RepositoryWithService extends Repository<Airfield, Long> {
        ServiceFixture findService();
    }

    interface RepositoryWithController extends Repository<Airfield, Long> {
        ControllerFixture findController();
    }

    interface AllowedRepository extends Repository<Airfield, Long> {
        Airfield findFixtureEntity();
    }
}
