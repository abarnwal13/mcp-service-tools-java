package com.anish.mcp;

import java.util.List;

/**
 * Simulated recent error logs for the example services.
 * Facts only: raw log lines go to the LLM, which summarizes them.
 * There is deliberately no summarize tool on this server.
 * Production: replace with your own log query (scoped, read-only).
 */
public final class ErrorLogChecker {

    public List<String> recent(ServiceRegistry.Service service, int limit) {
        if (limit < 1 || limit > 20)
            throw new IllegalArgumentException("limit must be between 1 and 20");
        List<String> logs = service.errorLogs();
        return logs.subList(0, Math.min(limit, logs.size()));
    }
}
