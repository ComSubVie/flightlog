package com.flightlog.backend.architecture;

import com.flightlog.backend.airfield.Airfield;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static com.flightlog.backend.architecture.ArchitectureTestSupport.*;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringNamingArchitectureTest {
    private static final DescribedPredicate<JavaClass> SPRING_REST_CONTROLLERS =
            DescribedPredicate.describe("@RestController classes other than @RestControllerAdvice",
                    javaClass -> javaClass.isAnnotatedWith(RestController.class)
                            && !javaClass.isAnnotatedWith(RestControllerAdvice.class));

    private static final DescribedPredicate<JavaClass> SPRING_DATA_REPOSITORY_INTERFACES =
            DescribedPredicate.describe("interfaces assignable to Spring Data Repository",
                    javaClass -> javaClass.isInterface() && javaClass.isAssignableTo(Repository.class));

    private static final ArchRule REST_CONTROLLERS_HAVE_CONTROLLER_SUFFIX = classes()
            .that(SPRING_REST_CONTROLLERS)
            .should().haveSimpleNameEndingWith("Controller");

    private static final ArchRule SPRING_DATA_REPOSITORIES_HAVE_REPOSITORY_SUFFIX = classes()
            .that(SPRING_DATA_REPOSITORY_INTERFACES)
            .should().haveSimpleNameEndingWith("Repository");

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
}
