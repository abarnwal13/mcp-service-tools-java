package com.anish.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Example services for the demo story: login and payments.
 *
 * These are only example names inside this program. No command is
 * sent to a real login service or a real payments service, and
 * neither one can be restarted by this demo. Health and error-log
 * facts below are simulated so the story is repeatable: login
 * health fails, and its error logs show repeated database
 * connection timeouts. Payments is healthy.
 *
 * Scope is decided server-side by the operator through
 * MCP_ALLOWED_SERVICES (read) and MCP_RESTARTABLE_SERVICES
 * (may request a restart). The agent cannot widen either.
 * Story default: read login+payments, restart-request login only.
 */
public final class ServiceRegistry {

    public record Service(String name, String healthIndicator,
                          String healthDescription, List<String> errorLogs) {}

    private static final Map<String, Service> KNOWN = new LinkedHashMap<>();
    static {
        KNOWN.put("login", new Service("login", "failed",
                "Login health check failed (simulated example service)",
                List.of(
                    "ERROR login db connection timeout after 5000ms",
                    "ERROR login db connection timeout after 5000ms",
                    "ERROR login db connection timeout after 5000ms")));
        KNOWN.put("payments", new Service("payments", "operational",
                "Payments health check passed (simulated example service)",
                List.of()));
    }

    private final Set<String> allowed;
    private final Set<String> restartable;

    public ServiceRegistry(Set<String> allowed) { this(allowed, allowed); }
    public ServiceRegistry(Set<String> allowed, Set<String> restartable) {
        this.allowed = allowed; this.restartable = restartable;
    }

    public Service requireRestartable(String name) {
        Service s = require(name);
        if (!restartable.contains(s.name()))
            throw new IllegalArgumentException("Service not in restartable scope: " + name);
        return s;
    }

    public static ServiceRegistry fromEnvironment() {
        Set<String> names = parseList(System.getenv("MCP_ALLOWED_SERVICES"));
        if (names.isEmpty()) names = KNOWN.keySet();
        Set<String> write = parseList(System.getenv("MCP_RESTARTABLE_SERVICES"));
        return new ServiceRegistry(names, write);
    }

    private static Set<String> parseList(String raw) {
        Set<String> out = new java.util.LinkedHashSet<>();
        if (raw != null) for (String part : raw.split(",")) {
            String n = part.trim().toLowerCase();
            if (!n.isEmpty()) out.add(n);
        }
        return out;
    }

    public Set<String> allowedServices() { return allowed; }

    /** Returns the service, or throws if unknown or out of scope. */
    public Service require(String name) {
        String key = name == null ? "" : name.trim().toLowerCase();
        Service service = KNOWN.get(key);
        if (service == null)
            throw new IllegalArgumentException("Unknown service: " + name);
        if (!allowed.contains(key))
            throw new IllegalArgumentException("Service not in allowed scope: " + name);
        return service;
    }
}
