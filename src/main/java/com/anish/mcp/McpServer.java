package com.anish.mcp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal MCP server over stdio (JSON-RPC 2.0, one message per line).
 *
 * Tools exposed to the agent:
 *   list_services       - which services am I allowed to inspect?
 *   get_service_health  - live status of one allowed service
 *
 * Both tools are read-only. There is deliberately no tool that can
 * change anything; a human stays in charge of every action.
 */
public final class McpServer {

    private static final Pattern METHOD = Pattern.compile("\"method\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*(\"[^\"]+\"|\\d+)");
    private static final Pattern TOOL_NAME = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern SERVICE_ARG = Pattern.compile("\"service\"\\s*:\\s*\"([^\"]+)\"");

    private final ServiceRegistry registry;
    private final HealthChecker checker;
    private final IncidentChecker incidents = new IncidentChecker();

    public McpServer(ServiceRegistry registry, HealthChecker checker) {
        this.registry = registry;
        this.checker = checker;
    }

    public static void main(String[] args) throws Exception {
        McpServer server = new McpServer(ServiceRegistry.fromEnvironment(), new HealthChecker());
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            if (line.isBlank()) continue;
            String response = server.handle(line);
            if (response != null) {
                System.out.println(response);
                System.out.flush();
            }
        }
    }

    String handle(String request) {
        String method = extract(METHOD, request);
        String id = extractRaw(ID, request);
        if (method == null) return error(id, -32600, "Invalid Request");
        try {
            return switch (method) {
                case "initialize" -> result(id, """
                        {"protocolVersion":"2024-11-05","capabilities":{"tools":{}},\
                        "serverInfo":{"name":"mcp-service-tools","version":"0.1.0"}}""");
                case "notifications/initialized" -> null;
                case "tools/list" -> result(id, """
                        {"tools":[\
                        {"name":"list_services","description":"List services this server is allowed to inspect",\
                        "inputSchema":{"type":"object","properties":{}}},\
                        {"name":"get_service_health","description":"Live read-only health status of one allowed service",\
                        "inputSchema":{"type":"object","properties":{"service":{"type":"string"}},"required":["service"]}},\
                        {"name":"get_recent_errors","description":"Recent provider-reported incidents for one allowed service",\
                        "inputSchema":{"type":"object","properties":{"service":{"type":"string"},"limit":{"type":"integer"}},"required":["service"]}},\
                        {"name":"summarize_incident","description":"Evidence bundle for one service with suggested next step; always requires human approval",\
                        "inputSchema":{"type":"object","properties":{"service":{"type":"string"}},"required":["service"]}}]}""");
                case "tools/call" -> callTool(id, request);
                default -> error(id, -32601, "Method not found: " + method);
            };
        } catch (Exception e) {
            return error(id, -32603, String.valueOf(e.getMessage()));
        }
    }

    private String callTool(String id, String request) throws Exception {
        String tool = extract(TOOL_NAME, request);
        if ("list_services".equals(tool)) {
            String names = String.join(",", registry.allowedServices().stream()
                    .map(n -> "\"" + n + "\"").toList());
            return toolResult(id, "{\"allowed_services\":[" + names + "]}", false);
        }
        if ("get_service_health".equals(tool)) {
            String service = extract(SERVICE_ARG, request);
            try {
                HealthChecker.Health h = checker.check(registry.require(service));
                String json = "{\"service\":\"" + h.service() + "\",\"indicator\":\"" + h.indicator()
                        + "\",\"description\":\"" + escape(h.description())
                        + "\",\"latency_ms\":" + h.latencyMs() + "}";
                return toolResult(id, json, false);
            } catch (IllegalArgumentException e) {
                return toolResult(id, "{\"error\":\"" + escape(e.getMessage()) + "\"}", true);
            }
        }
        if ("get_recent_errors".equals(tool) || "summarize_incident".equals(tool)) {
            String service = extract(SERVICE_ARG, request);
            try {
                ServiceRegistry.Service svc = registry.require(service);
                if ("get_recent_errors".equals(tool)) {
                    return toolResult(id, incidentsJson(svc, incidents.recent(svc, limitArg(request))), false);
                }
                return toolResult(id, summaryJson(svc), false);
            } catch (IllegalArgumentException e) {
                return toolResult(id, "{\"error\":\"" + escape(e.getMessage()) + "\"}", true);
            }
        }
        return toolResult(id, "{\"error\":\"Unknown tool: " + escape(String.valueOf(tool)) + "\"}", true);
    }

    private String incidentsJson(ServiceRegistry.Service svc,
                                 java.util.List<IncidentChecker.Incident> list) {
        StringBuilder sb = new StringBuilder("{\"service\":\"").append(svc.name())
                .append("\",\"incidents\":[");
        for (int i = 0; i < list.size(); i++) {
            IncidentChecker.Incident in = list.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"name\":\"").append(escape(in.name()))
              .append("\",\"impact\":\"").append(in.impact())
              .append("\",\"status\":\"").append(in.status())
              .append("\",\"created_at\":\"").append(in.createdAt()).append("\"}");
        }
        return sb.append("]}").toString();
    }

    private String summaryJson(ServiceRegistry.Service svc) throws Exception {
        HealthChecker.Health h = checker.check(svc);
        java.util.List<IncidentChecker.Incident> recent = incidents.recent(svc, 3);
        boolean degraded = !"none".equals(h.indicator());
        String next = degraded
                ? "Escalate to the service owner with this evidence; consider pausing deploys that depend on " + svc.name()
                : "No action needed; keep monitoring";
        return "{\"service\":\"" + svc.name() + "\",\"indicator\":\"" + h.indicator()
                + "\",\"description\":\"" + escape(h.description())
                + "\",\"recent_incidents\":" + recent.size()
                + ",\"suggested_next_step\":\"" + escape(next)
                + "\",\"requires_human_approval\":" + degraded + "}";
    }

    private static int limitArg(String request) {
        Matcher m = Pattern.compile("\"limit\"\\s*:\\s*(\\d+)").matcher(request);
        return m.find() ? Integer.parseInt(m.group(1)) : 5;
    }

    private static String result(String id, String resultJson) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"result\":" + resultJson + "}";
    }

    private static String toolResult(String id, String textJson, boolean isError) {
        return result(id, "{\"content\":[{\"type\":\"text\",\"text\":\""
                + escape(textJson) + "\"}],\"isError\":" + isError + "}");
    }

    private static String error(String id, int code, String message) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"error\":{\"code\":" + code
                + ",\"message\":\"" + escape(message) + "\"}}";
    }

    static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String extract(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1) : null;
    }

    private static String extractRaw(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1) : "null";
    }
}
