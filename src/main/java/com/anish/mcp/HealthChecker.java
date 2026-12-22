package com.anish.mcp;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read-only health check against a service's public status API.
 * This class never mutates anything: one GET, parse, return.
 */
public final class HealthChecker {

    public record Health(String service, String indicator, String description, long latencyMs) {}

    private static final Pattern INDICATOR = Pattern.compile("\"indicator\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern DESCRIPTION = Pattern.compile("\"description\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public Health check(ServiceRegistry.Service service) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(service.statusUrl()))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        long start = System.nanoTime();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        long latencyMs = (System.nanoTime() - start) / 1_000_000;
        if (response.statusCode() != 200) {
            throw new IllegalStateException(
                    "Status API for " + service.name() + " returned HTTP " + response.statusCode());
        }
        return new Health(service.name(),
                extract(INDICATOR, response.body(), "unknown"),
                extract(DESCRIPTION, response.body(), "no description"),
                latencyMs);
    }

    static String extract(Pattern pattern, String body, String fallback) {
        Matcher m = pattern.matcher(body);
        return m.find() ? m.group(1) : fallback;
    }
}
