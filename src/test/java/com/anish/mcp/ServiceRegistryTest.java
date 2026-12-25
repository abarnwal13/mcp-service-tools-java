package com.anish.mcp;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ServiceRegistryTest {

    @Test
    void allowedServiceIsReturned() {
        ServiceRegistry registry = new ServiceRegistry(Set.of("login"));
        assertEquals("login", registry.require("login").name());
    }

    @Test
    void outOfScopeServiceIsRefused() {
        ServiceRegistry registry = new ServiceRegistry(Set.of("login"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> registry.require("payments"));
        assertTrue(e.getMessage().contains("not in allowed scope"));
    }

    @Test
    void unknownServiceIsRefused() {
        ServiceRegistry registry = new ServiceRegistry(Set.of("login", "payments"));
        assertThrows(IllegalArgumentException.class, () -> registry.require("does-not-exist"));
    }
}
