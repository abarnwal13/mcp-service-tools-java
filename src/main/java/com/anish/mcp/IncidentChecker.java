package com.anish.mcp;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read-only recent incidents from a service's public status API.
 * "Errors" here means provider-reported incidents: name, impact,
 * status, and when it started. Nothing is mutated.
 */
public final class IncidentChecker {

    public record Incident(String name, String impact, String status, String createdAt) {}

    private static final Pattern NAME = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern IMPACT = Pattern.compile("\"impact\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern STATUS = Pattern.compile("\"status\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern CREATED = Pattern.compile("\"created_at\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public List<Incident> recent(ServiceRegistry.Service service, int limit) throws Exception {
        if (limit < 1 || limit > 20) {
            throw new IllegalArgumentException("limit must be between 1 and 20");
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(service.incidentsUrl()))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException(
                    "Incidents API for " + service.name() + " returned HTTP " + response.statusCode());
        }
        return parse(response.body(), limit);
    }

    /** Parses the incidents array; the page header's name is skipped. */
    static List<Incident> parse(String body, int limit) {
        int start = body.indexOf("\"incidents\"");
        String tail = start >= 0 ? body.substring(start) : body;
        List<String> names = all(NAME, tail);
        List<String> impacts = all(IMPACT, tail);
        List<String> statuses = all(STATUS, tail);
        List<String> created = all(CREATED, tail);
        List<Incident> out = new ArrayList<>();
        for (int i = 0; i < names.size() && out.size() < limit; i++) {
            out.add(new Incident(names.get(i),
                    i < impacts.size() ? impacts.get(i) : "unknown",
                    i < statuses.size() ? statuses.get(i) : "unknown",
                    i < created.size() ? created.get(i) : "unknown"));
        }
        return out;
    }

    private static List<String> all(Pattern pattern, String body) {
        List<String> values = new ArrayList<>();
        Matcher m = pattern.matcher(body);
        while (m.find()) values.add(m.group(1));
        return values;
    }
}
