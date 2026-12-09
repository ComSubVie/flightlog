package com.flightlog.backend.architecture;

import com.flightlog.backend.airfield.Airfield;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import static com.flightlog.backend.architecture.ArchitectureTestSupport.*;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayerBoundaryArchitectureTest {
    private static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_REPOSITORIES = noClasses()
            .that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAssignableTo(Repository.class);

    private static final ArchRule CONTROLLERS_DO_NOT_DEPEND_ON_ENTITIES = noClasses()
            .that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAnnotatedWith(Entity.class);

    private static final ArchRule SERVICES_DO_NOT_DEPEND_ON_CONTROLLERS = noClasses()
            .that().areAnnotatedWith(Service.class)
            .should().dependOnClassesThat().areAnnotatedWith(RestController.class);

    private static final ArchRule SERVICES_AND_CONTROLLERS_DO_NOT_DEPEND_ON_ENTITY_MANAGER = noClasses()
            .that().areAnnotatedWith(Service.class).or().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAssignableTo(EntityManager.class);

    private static final ArchRule REPOSITORIES_DO_NOT_DEPEND_ON_SERVICES = noClasses()
            .that().areInterfaces().and().areAssignableTo(Repository.class)
            .should().dependOnClassesThat().areAnnotatedWith(Service.class);

    private static final ArchRule REPOSITORIES_DO_NOT_DEPEND_ON_CONTROLLERS = noClasses()
            .that().areInterfaces().and().areAssignableTo(Repository.class)
            .should().dependOnClassesThat().areAnnotatedWith(RestController.class);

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
    void servicesAndControllersRejectEntityManagerButRepositoryAdaptersMayDependOnIt() {
        SERVICES_AND_CONTROLLERS_DO_NOT_DEPEND_ON_ENTITY_MANAGER.check(importProductionClasses());

        assertRuleRejects(
                SERVICES_AND_CONTROLLERS_DO_NOT_DEPEND_ON_ENTITY_MANAGER,
                importFixtures(ServiceWithEntityManager.class),
                ServiceWithEntityManager.class
        );
        assertRuleRejects(
                SERVICES_AND_CONTROLLERS_DO_NOT_DEPEND_ON_ENTITY_MANAGER,
                importFixtures(ControllerWithEntityManager.class),
                ControllerWithEntityManager.class
        );
        assertRuleAccepts(
                SERVICES_AND_CONTROLLERS_DO_NOT_DEPEND_ON_ENTITY_MANAGER,
                importFixtures(RepositoryAdapterWithEntityManager.class, ServiceFixture.class),
                RepositoryAdapterWithEntityManager.class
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

    @Service
    static class ServiceWithEntityManager {
        private EntityManager entityManager;
    }

    @RestController
    static class ControllerFixture {
    }

    @RestController
    static class ControllerWithEntityManager {
        private EntityManager entityManager;
    }

    @org.springframework.stereotype.Repository
    static class RepositoryAdapterWithEntityManager {
        private EntityManager entityManager;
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
