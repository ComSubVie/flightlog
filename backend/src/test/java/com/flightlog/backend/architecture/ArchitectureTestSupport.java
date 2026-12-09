package com.flightlog.backend.architecture;

import com.flightlog.backend.airfield.Airfield;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;

import java.util.List;

import static com.flightlog.backend.architecture.LayerBoundaryArchitectureTest.*;
import static com.flightlog.backend.architecture.ServiceCycleArchitectureTest.*;
import static com.flightlog.backend.architecture.SpringNamingArchitectureTest.*;
import static com.flightlog.backend.architecture.SpringProxyArchitectureTest.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ArchitectureTestSupport {
    static final List<Class<?>> TEST_FIXTURES = List.of(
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

    private ArchitectureTestSupport() {
    }

    static JavaClasses importProductionClasses() {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.flightlog.backend");
    }

    static JavaClasses importFixtures(Class<?>... fixtures) {
        for (Class<?> fixture : fixtures) {
            assertTrue(TEST_FIXTURES.contains(fixture) || fixture == Airfield.class,
                    () -> "Not a test fixture or Airfield: " + fixture.getName());
        }
        return new ClassFileImporter().importClasses(fixtures);
    }

    static void assertDependency(JavaClasses classes, Class<?> origin, Class<?> target) {
        assertTrue(classes.get(origin).getDirectDependenciesFromSelf().stream()
                        .anyMatch(dependency -> dependency.getTargetClass().getName().equals(target.getName())),
                () -> "Missing fixture dependency from " + origin.getName() + " to " + target.getName());
    }

    static void assertRuleRejects(ArchRule rule, JavaClasses classes, Class<?> rejectedClass) {
        EvaluationResult result = rule.evaluate(classes);
        assertTrue(result.hasViolation(), () -> "Expected a violation for " + rejectedClass.getName());
        assertTrue(result.getFailureReport().getDetails().stream()
                        .anyMatch(detail -> detail.contains(rejectedClass.getName())),
                () -> "Violation did not name " + rejectedClass.getName() + ": " + result.getFailureReport());
    }

    static void assertRuleAccepts(ArchRule rule, JavaClasses classes, Class<?> allowedClass) {
        EvaluationResult result = rule.evaluate(classes);
        assertFalse(result.hasViolation(),
                () -> "Unexpected violation for allowed class " + allowedClass.getName() + ": "
                        + result.getFailureReport());
    }
}
