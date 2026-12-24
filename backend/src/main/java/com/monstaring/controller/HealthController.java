package com.monstaring.controller;

import com.monstaring.db.Database;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.Map;

/** Cho Docker và công cụ giám sát biết backend còn sống và còn nối được database. */
@RestController
public class HealthController {

    private final Database db;

    public HealthController(Database db) { this.db = db; }

    @GetMapping("/api/health")
    public Map<String, String> health() throws SQLException {
        db.run(c -> c.createStatement().execute("SELECT 1"));
        return Map.of("status", "ok");
    }
}
