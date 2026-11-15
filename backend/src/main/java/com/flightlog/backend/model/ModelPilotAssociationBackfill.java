package com.flightlog.backend.model;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ModelPilotAssociationBackfill implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public ModelPilotAssociationBackfill(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        jdbc.execute("CREATE TABLE IF NOT EXISTS model_pilot_backfill (id INTEGER PRIMARY KEY)");
        Integer completed = jdbc.queryForObject("SELECT COUNT(*) FROM model_pilot_backfill", Integer.class);
        if (completed != null && completed == 0) {
            jdbc.update("""
                    INSERT INTO model_pilots (model_id, pilot_id)
                    SELECT m.id, m.pilot_id FROM models m
                    WHERE NOT EXISTS (
                        SELECT 1 FROM model_pilots mp
                        WHERE mp.model_id = m.id AND mp.pilot_id = m.pilot_id
                    )
                    """);
            jdbc.update("INSERT INTO model_pilot_backfill (id) VALUES (1)");
        }
    }
}
