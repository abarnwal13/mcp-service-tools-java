package com.anish.mcp;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The set of services this MCP server is allowed to inspect.
 *
 * Scope is decided server-side, by the operator, through the
 * MCP_ALLOWED_SERVICES environment variable. The agent calling the
 * tools cannot widen its own access: a service that is not in the
 * allow-list is refused even if the agent asks for it by name.
 */
public final class ServiceRegistry {

    public record Service(String name, String statusUrl) {
        public String incidentsUrl() {
            return statusUrl.replace("/status.json", "/incidents.json");
        }
    }

    private static final Map<String, Service> KNOWN = new LinkedHashMap<>();
    static {
        KNOWN.put("github", new Service("github", "https://www.githubstatus.com/api/v2/status.json"));
        KNOWN.put("npm", new Service("npm", "https://status.npmjs.org/api/v2/status.json"));
        KNOWN.put("cloudflare", new Service("cloudflare", "https://www.cloudflarestatus.com/api/v2/status.json"));
    }

    private final Set<String> allowed;

    public ServiceRegistry(Set<String> allowed) {
        this.allowed = allowed;
    }

    public static ServiceRegistry fromEnvironment() {
        String raw = System.getenv("MCP_ALLOWED_SERVICES");
        if (raw == null || raw.isBlank()) {
            return new ServiceRegistry(KNOWN.keySet());
        }
        Set<String> names = new java.util.LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String name = part.trim().toLowerCase();
            if (!name.isEmpty()) names.add(name);
        }
        return new ServiceRegistry(names);
    }

    public Set<String> allowedServices() {
        return allowed;
    }

    /** Returns the service, or throws if unknown or out of scope. */
    public Service require(String name) {
        String key = name == null ? "" : name.trim().toLowerCase();
        Service service = KNOWN.get(key);
        if (service == null) {
            throw new IllegalArgumentException("Unknown service: " + name);
        }
        if (!allowed.contains(key)) {
            throw new IllegalArgumentException("Service not in allowed scope: " + name);
        }
        return service;
    }
}
