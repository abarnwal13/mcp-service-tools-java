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
   and actions stay with a person. 

## How it works

![Architecture: agent, MCP server with scope check, public status APIs, human decision](docs/architecture.png)

The agent never talks to the APIs directly and never gets write
access. This server is the only door, it checks scope on every call,
and everything it returns is evidence for a human decision.

## Tools

| Tool | What it does |
|---|---|
| `list_services` | Lists services in the allowed scope |
| `get_service_health` | Live status from the service's public status API |
| `get_recent_errors` | Recent provider-reported incidents (name, impact, status, time) |
| `summarize_incident` | Evidence bundle + suggested next step, flagged for human approval when degraded |

Known services: `github`, `npm`, `cloudflare` (public Statuspage APIs).

## Run

Prerequisites: Java 21 and Maven 3.9+.

```bash
git clone https://github.com/abarnwal13/mcp-service-tools-java.git
cd mcp-service-tools-java
mvn package
MCP_ALLOWED_SERVICES=github,npm,cloudflare java -jar target/mcp-service-tools-0.1.0.jar
```

The server waits silently on stdin — that is expected. Paste one
JSON message per line; each reply is one JSON line on stdout.

Then speak MCP (JSON-RPC 2.0, one message per line) on stdin/stdout. Expected: initialize returns protocolVersion 2024-11-05, tools/list returns 4 read-only tools, health returns live status, and the unknown service is refused with "Service not in allowed scope" — that refusal proves scope enforcement:

```json
{"jsonrpc":"2.0","id":1,"method":"initialize"}
{"jsonrpc":"2.0","id":2,"method":"tools/list"}
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_service_health","arguments":{"service":"github"}}}
{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"get_service_health","arguments":{"service":"unknown-service"}}}
```

## Use it from an LLM host

This server has no LLM inside. An MCP host (Claude Code, Cursor,
or your own agent app) launches it, discovers its tools, and the
model decides when to call them. Example host configuration:
[`examples/mcp-host-config.json`](examples/mcp-host-config.json).

Sample conversation (illustrative):

> **You:** Are the services we depend on healthy?
>
> **Agent:** *(calls `list_services`, then `get_service_health`
> for each)* GitHub and Cloudflare are operational. npm reports a
> minor incident, so package installs may be slower than usual.
> I have not changed anything — want me to keep watching npm?

The model does the reasoning and the talking. This server only
supplies scoped, read-only evidence.

## Roadmap

- [x] `get_recent_errors` — recent incidents from the status API
- [x] `summarize_incident` — evidence bundle + suggested next step,
      flagged `requires_human_approval` when degraded
- [ ] Proper JSON library instead of hand-rolled parsing
- [x] Example agent client configuration

## Limitations

- Hand-rolled JSON parsing keeps dependencies at zero for now; it is
  intentionally simple and will be replaced.
- Status data comes from public status pages, so it shows provider
  health, not your own service telemetry.
