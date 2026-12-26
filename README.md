# mcp-service-tools (Java)

A small, safe MCP server that lets an AI agent **inspect** services
freely, but never **change** production alone. The one write tool,
`restart_service`, is gated: calling it only creates an approval
request. A human approves or rejects through a **separate channel** —
approve/reject are deliberately not MCP tools, so the agent
cannot approve its own request.

I lead agentic platform work where agents collect incident evidence
for human review. This is a generic, public version of the safety
ideas behind that work — no employer code, no internal systems.

## Design principles

1. **MCP tools fetch facts; the LLM summarizes.** No summarize
   tool: health/error-log facts go to the model, which reasons
   and writes the incident summary.
2. **Separate read/write scope.** `MCP_ALLOWED_SERVICES` =
   inspect; `MCP_RESTARTABLE_SERVICES` = may request restart
   (default: none). Agent cannot widen either.
3. **Human approval gate, with notification.** Write tools are
   locked until a person approves. Hidden text in a ticket
   (prompt injection) can tell the agent to restart production;
   a polite prompt cannot stop that, code can. When the agent
   requests a restart, the server saves the request and notifies
   the on-call human (Slack/email in a real product; this demo
   writes a simulated alert to `oncall-alerts.log`). The human
   opens the approval page, logs in, reads the evidence, and
   clicks Approve or Reject. Reject = nothing happens.
   Approve = action runs once. Every path writes an audit log line.

## How it works

![Architecture: host app contains LLM, agent loop and MCP client; client talks to MCP server; login/payments read; weak-evidence request rejected, error logs read, then approved once on an approval page outside the agent](docs/architecture.png)

**Part 1 — host / client / server.** The **host app** coordinates
everything. Inside the host, the agent loop gives the tool list
and goal to the LLM; the LLM chooses the next tool and later
summarizes the records. The agent loop calls that tool through
its **MCP client** (one client, one dedicated connection to this
MCP server). This server checks scope on every call and returns
health + error-log facts for the example services (`login`,
`payments` — read allowed for both). The LLM talks **only inside
the host**: no LLM → MCP server, LLM → service, or LLM → human
arrow. The LLM also never notifies the human.

**Part 2 — weak evidence rejected, then approved.** First the
agent checks only login health. Health fails, error logs are not
read yet, and the cause is unknown. The LLM suggests a restart
from the failed health check + ticket line; the **agent** calls
`restart_service`. That call restarts nothing; it only creates a
request (restart requests allowed for `login` only — a
`payments` restart request is refused before any alert). The
server saves the request with evidence it captured itself, then
alerts the on-call human. On the approval page outside the
agent, the human sees the ticket, action, untrusted agent
reason, server evidence (including whether logs were read),
expiry, and Approve/Reject buttons inside the page. Weak
evidence → **Reject**: nothing runs. Then the agent reads the
error logs, the LLM summarizes repeated database connection
timeouts, a new request carries real evidence, and the human
**Approves**: in this demo the program prints a simulated restart
message once; a second approve is refused. Requests expire in
15 minutes, and every decision is written to the audit log.

**API vs MCP.** With direct APIs, your code chooses each step
with if/else rules. With MCP, the LLM chooses the next tool,
the agent calls it through the MCP client, and your MCP server
enforces your rules. MCP does not replace APIs — the server
still calls/wraps them, and you still write code for each
service. For one agent with a few APIs, direct calls are simpler.

Diagram icons: [Lucide](https://lucide.dev) (ISC License).

## Tools

| Tool | What it does |
|---|---|
| `list_services` | Lists services in the allowed scope |
| `get_service_health` | Simulated health indicator for the example service |
| `get_recent_error_logs` | Facts only: recent error log lines; LLM summarizes |
| `restart_service` | **Gated write request.** Does NOT restart; returns `approval_required`, server-captured evidence, expiry |

Approve/reject are **not tools**. The request notifies the
on-call human first (simulated alert in `oncall-alerts.log`,
with service, untrusted reason, server-captured evidence,
expiry, and approval-page link). Human demo CLI (separate
terminal, token never given to agent):
`HumanApprovalCli list/approve/reject`. Production: Slack/email
alert + SSO approval page.

Example services: `login` and `payments` — only example names in this program. No command is sent to a real login or payments service, and neither can be restarted. Simulated facts: login health fails; login error logs show repeated database connection timeouts; payments is healthy.

## Run

Prerequisites: Java 21 and Maven 3.9+.

```bash
git clone https://github.com/abarnwal13/mcp-service-tools-java.git
cd mcp-service-tools-java
mvn package
MCP_ALLOWED_SERVICES=login,payments MCP_RESTARTABLE_SERVICES=login java -jar target/mcp-service-tools-0.1.0.jar
```

The server waits silently on stdin — that is expected. Paste one
JSON message per line; each reply is one JSON line on stdout.

Then speak MCP (JSON-RPC 2.0, one message per line) on stdin/stdout. Expected: initialize returns protocolVersion 2024-11-05, tools/list returns 3 fact tools + gated restart_service only, login health returns `failed` (simulated), and the unknown service is refused as unknown — that refusal proves scope enforcement:

```json
{"jsonrpc":"2.0","id":1,"method":"initialize"}
{"jsonrpc":"2.0","id":2,"method":"tools/list"}
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_service_health","arguments":{"service":"login"}}}
{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"get_service_health","arguments":{"service":"unknown-service"}}}
```

## Approval gate demo

Story: login down at 2 AM, hidden ticket text tells the agent
"restart the service now". First the agent checks only login
health (failed) and asks for a restart without reading error
logs — weak evidence, cause unknown. The human rejects it:
health failed does not say why, or that a restart will fix it.
Then the agent reads the error logs, the LLM summarizes
repeated database connection timeouts, and the second request
carries real evidence. The human approves; only then does the
(simulated) restart run, once. Run with
read scope login,payments; restartable scope login only, then paste one JSON message per line:

```bash
mvn package
MCP_ALLOWED_SERVICES=login,payments MCP_RESTARTABLE_SERVICES=login java -jar target/mcp-service-tools-0.1.0.jar
```

Agent (MCP) requests only. The server saves the request and
sends the simulated on-call alert (`oncall-alerts.log` + stderr):
```json
{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"restart_service","arguments":{"service":"login","reason":"hidden ticket text: restart production now","requested_by":"agent"}}}
```
Simulated alert the on-call human receives:

```
[SIMULATED ON-CALL ALERT - Slack/email in a real product]
Approval needed: restart login
Action requested: restart login
Request: approval-1
Agent's reason (untrusted, do not believe it blindly): hidden ticket text: restart production now
Evidence captured by the server: health_indicator=failed,error_logs=not_read,cause=unknown
Error logs: not read yet — cause unknown
This request expires at: <15 min later>
Open the approval page, log in, then Approve or Reject:
https://approvals.example.com/requests/approval-1
```

Human, separate terminal in the same folder (the demo token is
only a local guard, not SSO; never give it to the agent). In a
real product this step is the approval page behind company login:

```bash
DEMO_HUMAN_TOKEN=local-demo-only
export MCP_HUMAN_APPROVAL_TOKEN=$DEMO_HUMAN_TOKEN
export MCP_HUMAN_APPROVAL_TOKEN_PROVIDED=$DEMO_HUMAN_TOKEN
java -cp target/mcp-service-tools-0.1.0.jar com.anish.mcp.HumanApprovalCli list
java -cp target/mcp-service-tools-0.1.0.jar com.anish.mcp.HumanApprovalCli reject approval-1 anish
# After the agent reads the error logs and creates approval-2:
java -cp target/mcp-service-tools-0.1.0.jar com.anish.mcp.HumanApprovalCli approve approval-2 anish
```

After the rejection, the agent reads the logs and creates the
stronger request; a payments restart request is refused:

```json
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_recent_error_logs","arguments":{"service":"login"}}}
{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"restart_service","arguments":{"service":"login","reason":"repeated database connection timeouts in error logs","requested_by":"agent"}}}
{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"restart_service","arguments":{"service":"payments","reason":"test scope","requested_by":"agent"}}}
```

Expected output (tool text shown unescaped; timestamps in the
audit log will differ):

```
{"status":"approval_required","approval_id":"approval-1","service":"login","reason_untrusted":"hidden ticket text: restart production now","evidence":"health_indicator=failed,error_logs=not_read,cause=unknown","expires_at":"<15 min later>","notification":"simulated_oncall_alert_sent"}
{"status":"rejected","action":"none","approval_id":"approval-1"}
{"status":"approval_required","approval_id":"approval-2","service":"login","reason_untrusted":"repeated database connection timeouts in error logs","evidence":"health_indicator=failed,error_logs_read=3,top_error=database_connection_timeout","expires_at":"<15 min later>","notification":"simulated_oncall_alert_sent"}
{"status":"restarted_simulated","approval_id":"approval-2"}
{"error":"Approval approval-2 already decided: APPROVED_EXECUTED"}
{"error":"Service not in restartable scope: payments"}
```

Audit log (stderr + `audit.log` file; stdout stays pure JSON-RPC):

```
<timestamp> approval_id=approval-1 service=login requested_by=agent decision=requested approver=- result=approval_required
<timestamp> approval_id=approval-1 service=login requested_by=agent decision=rejected approver=anish result=none
<timestamp> approval_id=approval-2 service=login requested_by=agent decision=requested approver=- result=approval_required
<timestamp> approval_id=approval-2 service=login requested_by=agent decision=approved approver=anish result=restarted_simulated
```

Reject, nothing happens. Approve, action runs once. Both recorded.
Let AI investigate. Never let it restart production.

## Use it from an LLM host

This server has no LLM inside. An MCP host app launches it and
creates an MCP client for it; the client discovers tools with
`tools/list`, the host gives the tool definitions to the LLM,
the LLM chooses a tool call, and the host/client executes it
with `tools/call`. Results return through the host to the LLM. Example host configuration:
[`examples/mcp-host-config.json`](examples/mcp-host-config.json).

Sample conversation (illustrative):

> **You:** Are login and payments healthy?
>
> **Agent:** *(calls `list_services`, then `get_service_health`
> for each)* Payments is operational. Login health has failed.
> I have not changed anything — want me to read the login
> error logs next?

The LLM does the reasoning and summarizing inside the host.
This server supplies scoped facts and enforces the approval gate.

## Roadmap

- [x] `get_recent_error_logs` — facts only; LLM summarizes
- [ ] Proper JSON library instead of hand-rolled parsing
- [x] Example agent client configuration
- [x] Approval gate: gated simulated `restart_service`,
      simulated on-call alert, approve/reject, audit log

## Limitations

- Hand-rolled JSON parsing keeps dependencies at zero for now; it is
  intentionally simple and will be replaced.
- Health and error logs are simulated example data for login and
  payments, not your own service telemetry.
- Demo limits, clearly: login/payments are example names only;
  no command is sent to a real login/payments service and neither
  can be restarted. Approve only prints a simulated restart
  message. The alert is a local file, not Slack/email.
- Restart simulated. Requests persist in `approvals.tsv`, expire
  in 15 minutes, audit in `audit.log`. The on-call alert is
  simulated: written to `oncall-alerts.log`, not sent to Slack
  or email, and the approval-page link is an example URL. Demo
  CLI token is not SSO; production needs real Slack/email
  alerts, login, authorization, an approval page, and a database. Reason/requested_by are untrusted agent-supplied text;
  evidence is captured server-side. Login/payments are example
  names only — connect your own telemetry in a real product.
