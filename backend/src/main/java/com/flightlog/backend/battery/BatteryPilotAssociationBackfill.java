package com.flightlog.backend.battery;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class BatteryPilotAssociationBackfill implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public BatteryPilotAssociationBackfill(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        jdbc.execute("CREATE TABLE IF NOT EXISTS battery_pilot_backfill (id INTEGER PRIMARY KEY)");
        Integer completed = jdbc.queryForObject("SELECT COUNT(*) FROM battery_pilot_backfill", Integer.class);
        if (completed != null && completed == 0) {
            jdbc.update("""
                    INSERT INTO battery_pilots (battery_id, pilot_id)
                    SELECT b.id, b.pilot_id FROM batteries b
                    WHERE NOT EXISTS (
                        SELECT 1 FROM battery_pilots bp
                        WHERE bp.battery_id = b.id AND bp.pilot_id = b.pilot_id
                    )
                    """);
            jdbc.update("INSERT INTO battery_pilot_backfill (id) VALUES (1)");
        }
    }
}
