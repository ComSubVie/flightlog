package com.flightlog.backend.battery;

import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.jpa.hibernate.ddl-auto", havingValue = "update")
public class BatteryNullableSchemaUpgrade implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public BatteryNullableSchemaUpgrade(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        for (String column : List.of("c_rating", "cycles", "purchase_date")) {
            jdbc.execute("ALTER TABLE batteries ALTER COLUMN " + column + " DROP NOT NULL");
        }
    }
}
