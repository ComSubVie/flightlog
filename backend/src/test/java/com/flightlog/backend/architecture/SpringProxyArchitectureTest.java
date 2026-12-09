package com.flightlog.backend.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget.MethodCallTarget;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.ProxyRules;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

import static com.flightlog.backend.architecture.ArchitectureTestSupport.*;

class SpringProxyArchitectureTest {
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
