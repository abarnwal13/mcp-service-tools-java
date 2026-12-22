# mcp-service-tools (Java)

A small, safe MCP server that lets an AI agent **inspect** services
without being able to **change** anything.

I lead agentic platform work where agents collect incident evidence
for human review. This is a generic, public version of the safety
ideas behind that work — no employer code, no internal systems.

## Design principles

1. **Read-only tools.** The agent can look, never touch.
2. **Server-side scope.** The operator decides which services the
   agent may inspect (`MCP_ALLOWED_SERVICES`). The agent cannot
   widen its own access.
3. **Human approval.** Evidence collection is automated; decisions
   and actions stay with a person. (Incident summary tool: planned.)

## Tools (v0.1)

| Tool | What it does |
|---|---|
| `list_services` | Lists services in the allowed scope |
| `get_service_health` | Live status from the service's public status API |

Known services: `github`, `npm`, `cloudflare` (public Statuspage APIs).

## Run

```bash
mvn package
MCP_ALLOWED_SERVICES=github,npm java -jar target/mcp-service-tools-0.1.0.jar
```

Then speak MCP (JSON-RPC 2.0, one message per line) on stdin/stdout:

```json
{"jsonrpc":"2.0","id":1,"method":"initialize"}
{"jsonrpc":"2.0","id":2,"method":"tools/list"}
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_service_health","arguments":{"service":"github"}}}
```

## Roadmap

- [ ] `get_recent_errors` — recent incidents from the status API
- [ ] `summarize_incident` — evidence bundle + suggested next step,
      always flagged `requires_human_approval`
- [ ] Proper JSON library instead of hand-rolled parsing
- [ ] Example agent client configuration

## Limitations

- Hand-rolled JSON parsing keeps dependencies at zero for now; it is
  intentionally simple and will be replaced.
- Status data comes from public status pages, so it shows provider
  health, not your own service telemetry.
