package com.ledger.gateway.observability;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import javax.sql.DataSource;
import java.sql.Connection;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

@RestController
public class DiagnosticsController {
    private final DataSource dataSource;
    private static final AtomicLong totalRequestsHandled = new AtomicLong(0);

    public DiagnosticsController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> fetchHealthStatus() {
        Map<String, Object> details = new LinkedHashMap<>();
        totalRequestsHandled.incrementAndGet();

        boolean dbUp = checkDatabaseConnectivity();
        details.put("status", dbUp ? "UP" : "DOWN");
        details.put("timestamp", System.currentTimeMillis());

        Map<String, Object> metrics = new HashMap<>();
        metrics.put("requests_measured", totalRequestsHandled.get());
        metrics.put("database_connected", dbUp);
        details.put("diagnostics", metrics);

        return dbUp ? ResponseEntity.ok(details) : ResponseEntity.status(503).body(details);
    }

    private boolean checkDatabaseConnectivity() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        } catch (Exception e) {
            return false;
        }
    }
}