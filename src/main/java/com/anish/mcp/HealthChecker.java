package com.anish.mcp;

/**
 * Simulated health check for the example services (login, payments).
 * No network call and no command to any real service: the facts are
 * fixed in ServiceRegistry so the demo story is repeatable.
 * Production: replace with your own health endpoint / telemetry.
 */
public final class HealthChecker {

    public record Health(String service, String indicator, String description, long latencyMs) {}

    public Health check(ServiceRegistry.Service service) {
        return new Health(service.name(), service.healthIndicator(),
                service.healthDescription(), 0);
    }
}
