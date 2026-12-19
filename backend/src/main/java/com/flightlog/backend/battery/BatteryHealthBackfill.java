package com.flightlog.backend.battery;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class BatteryHealthBackfill implements ApplicationRunner {
    private final BatteryHealthRecalculator recalculator;

    public BatteryHealthBackfill(BatteryHealthRecalculator recalculator) {
        this.recalculator = recalculator;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (arguments == null) {
            recalculator.recalculateOutdated();
            return;
        }
        recalculator.recalculateStartupOutdated();
    }
}
