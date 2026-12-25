package com.anish.mcp;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ErrorLogCheckerTest {

    @Test
    void loginLogsShowDatabaseTimeouts() {
        var registry = new ServiceRegistry(Set.of("login", "payments"));
        var logs = new ErrorLogChecker().recent(registry.require("login"), 5);
        assertEquals(3, logs.size());
        assertTrue(logs.get(0).contains("db connection timeout"));
    }

    @Test
    void paymentsLogsAreEmptyAndLimitIsChecked() {
        var registry = new ServiceRegistry(Set.of("login", "payments"));
        assertTrue(new ErrorLogChecker().recent(registry.require("payments"), 5).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> new ErrorLogChecker().recent(registry.require("login"), 0));
    }

    @Test
    void loginHealthFailsPaymentsHealthy() {
        var registry = new ServiceRegistry(Set.of("login", "payments"));
        var checker = new HealthChecker();
        assertEquals("failed", checker.check(registry.require("login")).indicator());
        assertEquals("operational", checker.check(registry.require("payments")).indicator());
    }
}
