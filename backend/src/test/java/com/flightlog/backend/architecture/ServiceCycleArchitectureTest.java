package com.flightlog.backend.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Service;

import java.util.List;

import static com.flightlog.backend.architecture.ArchitectureTestSupport.*;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

class ServiceCycleArchitectureTest {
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

    @Test
    void servicesHaveNoDependencyCycles() {
        SERVICES_HAVE_NO_DEPENDENCY_CYCLES.check(importProductionClasses());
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
}
