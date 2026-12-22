package com.anish.mcp;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ServiceRegistryTest {

    @Test
    void allowedServiceIsReturned() {
        ServiceRegistry registry = new ServiceRegistry(Set.of("github"));
        assertEquals("github", registry.require("github").name());
    }

    @Test
    void outOfScopeServiceIsRefused() {
        ServiceRegistry registry = new ServiceRegistry(Set.of("github"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> registry.require("npm"));
        assertTrue(e.getMessage().contains("not in allowed scope"));
    }

    @Test
    void unknownServiceIsRefused() {
        ServiceRegistry registry = new ServiceRegistry(Set.of("github", "npm", "cloudflare"));
        assertThrows(IllegalArgumentException.class, () -> registry.require("does-not-exist"));
    }
}
