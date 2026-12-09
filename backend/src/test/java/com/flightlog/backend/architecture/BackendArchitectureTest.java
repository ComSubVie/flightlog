package com.flightlog.backend.architecture;

import com.flightlog.backend.airfield.Airfield;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget.MethodCallTarget;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.library.ProxyRules;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackendArchitectureTest {
    private static final DescribedPredicate<JavaClass> SPRING_REST_CONTROLLERS =
            DescribedPredicate.describe("@RestController classes other than @RestControllerAdvice",
                    javaClass -> javaClass.isAnnotatedWith(RestController.class)
                            && !javaClass.isAnnotatedWith(RestControllerAdvice.class));

    private static final DescribedPredicate<JavaClass> SPRING_DATA_REPOSITORY_INTERFACES =
            DescribedPredicate.describe("interfaces assignable to Spring Data Repository",
                    javaClass -> javaClass.isInterface() && javaClass.isAssignableTo(Repository.class));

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

    private static final ArchRule SERVICES_HAVE_NO_DEPENDENCY_CYCLES = slices()
            .assignedFrom(new SliceAssignment() {
                @Override
                public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
                    return javaClass.isAnnotatedWith(Service.class)
                            ? SliceIdentifier.of(javaClass.getName()) : SliceIdentifier.ignore();
                }

                @Override
                public String getDescription() {
                    return "individual Spring services";
                }
            })
            .should().beFreeOfCycles();

    private static final ArchRule REPOSITORIES_DO_NOT_DEPEND_ON_SERVICES = noClasses()
            .that().areInterfaces().and().areAssignableTo(Repository.class)
            .should().dependOnClassesThat().areAnnotatedWith(Service.class);

    private static final ArchRule REPOSITORIES_DO_NOT_DEPEND_ON_CONTROLLERS = noClasses()
            .that().areInterfaces().and().areAssignableTo(Repository.class)
            .should().dependOnClassesThat().areAnnotatedWith(RestController.class);

    private static final DescribedPredicate<MethodCallTarget> SPRING_ADVISED_METHODS =
            DescribedPredicate.describe("advised by @Transactional or @PreAuthorize on its method or class",
                    target -> target.getOwner().isAnnotatedWith(Transactional.class)
                            || target.getOwner().isAnnotatedWith(PreAuthorize.class)
                            || target.resolveMember().map(method ->
                                    method.isAnnotatedWith(Transactional.class)
                                            || method.isAnnotatedWith(PreAuthorize.class))
                                    .orElse(false));

    private static final ArchRule NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS =
            ProxyRules.no_classes_should_directly_call_other_methods_declared_in_the_same_class_that(
                    SPRING_ADVISED_METHODS);

    private static final ArchRule REST_CONTROLLERS_HAVE_CONTROLLER_SUFFIX = classes()
            .that(SPRING_REST_CONTROLLERS)
            .should().haveSimpleNameEndingWith("Controller");

    private static final ArchRule SPRING_DATA_REPOSITORIES_HAVE_REPOSITORY_SUFFIX = classes()
            .that(SPRING_DATA_REPOSITORY_INTERFACES)
            .should().haveSimpleNameEndingWith("Repository");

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
            AllowedRepository.class,
            ChainServiceA.class,
            ChainServiceB.class,
            ChainServiceC.class,
            ChainNonService.class,
            CycleServiceA.class,
            CycleServiceB.class,
            CycleServiceC.class,
            MethodTransactionalSelfCall.class,
            ClassTransactionalSelfCall.class,
            MethodPreAuthorizeSelfCall.class,
            ClassPreAuthorizeSelfCall.class,
            UnadvisedSelfCall.class,
            AdvisedMethodTarget.class,
            CallOtherAdvisedMethod.class,
            ServiceWithEntityManager.class,
            ControllerWithEntityManager.class,
            RepositoryAdapterWithEntityManager.class,
            UnnamedRestHandler.class,
            NamedRestControllerController.class,
            AdviceEndpoint.class,
            PlainController.class,
            UnnamedDataStore.class,
            AirfieldRepository.class,
            PlainStore.class
    );

    @Test
    void productionNamingRulesPass() {
        JavaClasses production = importProductionClasses();

        REST_CONTROLLERS_HAVE_CONTROLLER_SUFFIX.check(production);
        SPRING_DATA_REPOSITORIES_HAVE_REPOSITORY_SUFFIX.check(production);
    }

    @Test
    void controllerNamingRuleRejectsMismatchedSpringController() {
        assertRuleRejects(
                REST_CONTROLLERS_HAVE_CONTROLLER_SUFFIX,
                importFixtures(UnnamedRestHandler.class),
                UnnamedRestHandler.class
        );
        assertRuleAccepts(
                REST_CONTROLLERS_HAVE_CONTROLLER_SUFFIX,
                importFixtures(NamedRestControllerController.class),
                NamedRestControllerController.class
        );
    }

    @Test
    void repositoryNamingRuleRejectsMismatchedSpringDataInterface() {
        assertRuleRejects(
                SPRING_DATA_REPOSITORIES_HAVE_REPOSITORY_SUFFIX,
                importFixtures(UnnamedDataStore.class),
                UnnamedDataStore.class
        );
        assertRuleAccepts(
                SPRING_DATA_REPOSITORIES_HAVE_REPOSITORY_SUFFIX,
                importFixtures(AirfieldRepository.class),
                AirfieldRepository.class
        );
    }

    @Test
    void controllerNamingRuleExcludesAdviceAndNonSpringClasses() {
        JavaClasses fixtures = importFixtures(
                NamedRestControllerController.class, AdviceEndpoint.class, PlainController.class);

        assertTrue(SPRING_REST_CONTROLLERS.test(fixtures.get(NamedRestControllerController.class)));
        assertFalse(SPRING_REST_CONTROLLERS.test(fixtures.get(AdviceEndpoint.class)));
        assertFalse(SPRING_REST_CONTROLLERS.test(fixtures.get(PlainController.class)));
        assertRuleAccepts(REST_CONTROLLERS_HAVE_CONTROLLER_SUFFIX, fixtures, NamedRestControllerController.class);
    }

    @Test
    void repositoryNamingRuleIgnoresNonSpringDataInterfaces() {
        JavaClasses fixtures = importFixtures(AirfieldRepository.class, PlainStore.class);

        assertTrue(SPRING_DATA_REPOSITORY_INTERFACES.test(fixtures.get(AirfieldRepository.class)));
        assertFalse(SPRING_DATA_REPOSITORY_INTERFACES.test(fixtures.get(PlainStore.class)));
        assertRuleAccepts(
                SPRING_DATA_REPOSITORIES_HAVE_REPOSITORY_SUFFIX, fixtures, AirfieldRepository.class);
    }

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
    void servicesHaveNoDependencyCycles() {
        SERVICES_HAVE_NO_DEPENDENCY_CYCLES.check(importProductionClasses());
    }

    @Test
    void springAdvisedMethodsRejectSameClassCalls() {
        NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS.check(importProductionClasses());

        assertRuleRejects(
                NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS,
                importFixtures(MethodTransactionalSelfCall.class),
                MethodTransactionalSelfCall.class
        );
        assertRuleRejects(
                NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS,
                importFixtures(ClassTransactionalSelfCall.class),
                ClassTransactionalSelfCall.class
        );
        assertRuleRejects(
                NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS,
                importFixtures(MethodPreAuthorizeSelfCall.class),
                MethodPreAuthorizeSelfCall.class
        );
        assertRuleRejects(
                NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS,
                importFixtures(ClassPreAuthorizeSelfCall.class),
                ClassPreAuthorizeSelfCall.class
        );
        assertRuleAccepts(
                NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS,
                importFixtures(UnadvisedSelfCall.class),
                UnadvisedSelfCall.class
        );
        assertRuleAccepts(
                NO_SAME_CLASS_CALLS_TO_SPRING_ADVISED_METHODS,
                importFixtures(AdvisedMethodTarget.class, CallOtherAdvisedMethod.class),
                CallOtherAdvisedMethod.class
        );
    }

    @Test
    void serviceCycleRuleCoversFixtureGraphs() {
        JavaClasses chain = importFixtures(
                ChainServiceA.class, ChainServiceB.class, ChainServiceC.class, ChainNonService.class);
        assertDependency(chain, ChainServiceA.class, ChainServiceB.class);
        assertDependency(chain, ChainServiceB.class, ChainServiceC.class);
        assertDependency(chain, ChainServiceC.class, ChainNonService.class);
        assertDependency(chain, ChainNonService.class, ChainServiceA.class);
        assertRuleAccepts(SERVICES_HAVE_NO_DEPENDENCY_CYCLES, chain, ChainServiceA.class);

        JavaClasses cycle = importFixtures(CycleServiceA.class, CycleServiceB.class, CycleServiceC.class);
        assertDependency(cycle, CycleServiceA.class, CycleServiceB.class);
        assertDependency(cycle, CycleServiceB.class, CycleServiceC.class);
        assertDependency(cycle, CycleServiceC.class, CycleServiceA.class);
        for (Class<?> service : List.of(CycleServiceA.class, CycleServiceB.class, CycleServiceC.class)) {
            assertRuleRejects(SERVICES_HAVE_NO_DEPENDENCY_CYCLES, cycle, service);
        }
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
        for (Class<?> fixture : fixtures) {
            assertTrue(TEST_FIXTURES.contains(fixture) || fixture == Airfield.class,
                    () -> "Not a test fixture or Airfield: " + fixture.getName());
        }
        return new ClassFileImporter().importClasses(fixtures);
    }

    private static void assertDependency(JavaClasses classes, Class<?> origin, Class<?> target) {
        assertTrue(classes.get(origin).getDirectDependenciesFromSelf().stream()
                        .anyMatch(dependency -> dependency.getTargetClass().getName().equals(target.getName())),
                () -> "Missing fixture dependency from " + origin.getName() + " to " + target.getName());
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

    @RestController
    static class UnnamedRestHandler {
    }

    @RestController
    static class NamedRestControllerController {
    }

    @RestController
    @RestControllerAdvice
    static class AdviceEndpoint {
    }

    static class PlainController {
    }

    interface UnnamedDataStore extends Repository<Airfield, Long> {
    }

    interface AirfieldRepository extends Repository<Airfield, Long> {
    }

    interface PlainStore {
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

    @Service
    static class ChainServiceA {
        private ChainServiceB next;
    }

    @Service
    static class ChainServiceB {
        private ChainServiceC next;
    }

    @Service
    static class ChainServiceC {
        private ChainNonService next;
    }

    static class ChainNonService {
        private ChainServiceA next;
    }

    @Service
    static class CycleServiceA {
        private CycleServiceB next;
    }

    @Service
    static class CycleServiceB {
        private CycleServiceC next;
    }

    @Service
    static class CycleServiceC {
        private CycleServiceA next;
    }

    static class MethodTransactionalSelfCall {
        void caller() {
            advised();
        }

        @Transactional
        void advised() {
        }
    }

    @Transactional
    static class ClassTransactionalSelfCall {
        void caller() {
            advised();
        }

        void advised() {
        }
    }

    static class MethodPreAuthorizeSelfCall {
        void caller() {
            advised();
        }

        @PreAuthorize("hasRole('ADMIN')")
        void advised() {
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    static class ClassPreAuthorizeSelfCall {
        void caller() {
            advised();
        }

        void advised() {
        }
    }

    static class UnadvisedSelfCall {
        void caller() {
            helper();
        }

        private void helper() {
        }
    }

    static class AdvisedMethodTarget {
        @Transactional
        void advised() {
        }
    }

    static class CallOtherAdvisedMethod {
        private final AdvisedMethodTarget target = new AdvisedMethodTarget();

        void caller() {
            target.advised();
        }
    }
}
