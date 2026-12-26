package com.anish.mcp;
import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;import java.time.*;import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
class ApprovalGateTest{
 @TempDir Path tempDir;
 ApprovalGate gate(){return new ApprovalGate(tempDir.resolve("audit.log"));}
 McpServer server(ApprovalGate g){return new McpServer(new ServiceRegistry(Set.of("login","payments"),Set.of("login")),new HealthChecker(),g);}
 static String call(String t,String a){return "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\""+t+"\",\"arguments\":{"+a+"}}}";}
 @Test void restartWithoutApprovalDoesNothing(){var g=gate();var r=server(g).handle(call("restart_service","\"service\":\"login\",\"reason\":\"ticket\""));assertTrue(r.contains("approval_required"));assertTrue(g.restartedServices().isEmpty());}
 @Test void agentCannotApproveOrRejectViaMcp(){var g=gate();var s=server(g);s.handle(call("restart_service","\"service\":\"login\",\"reason\":\"x\""));
  assertTrue(s.handle(call("approve_restart","\"approval_id\":\"approval-1\"")).contains("Unknown tool"));
  assertTrue(s.handle(call("reject_restart","\"approval_id\":\"approval-1\"")).contains("Unknown tool"));
  assertFalse(s.handle("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}").contains("approve_restart"));
  assertFalse(s.handle("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}").contains("summarize_incident"));}
 @Test void restartRequestNotifiesOnCallHuman()throws Exception{var g=gate();
  var r=server(g).handle(call("restart_service","\"service\":\"login\",\"reason\":\"hidden ticket text\""));
  assertTrue(r.contains("simulated_oncall_alert_sent"),r);assertTrue(g.restartedServices().isEmpty());
  String alert=Files.readString(tempDir.resolve("oncall-alerts.log"));
  assertTrue(alert.contains("Approval needed: restart login"));assertTrue(alert.contains("approval-1"));assertTrue(alert.contains("Action requested: restart login"));assertTrue(alert.contains("Error logs: not read yet"));
  assertTrue(alert.contains("Evidence captured by the server"));assertTrue(alert.contains("expires"));
  assertTrue(alert.contains("Approve or Reject"));}
 @Test void humanRejectAndApproveOnce(){var g=gate();g.createRequest("login","injected","agent","health_indicator=failed,error_logs=not_read,cause=unknown");g.reject("approval-1","anish");assertTrue(g.restartedServices().isEmpty());
  g.createRequest("login","evidence","agent","health_indicator=failed,error_logs_read=3,top_error=database_connection_timeout");g.approve("approval-2","anish");assertEquals(java.util.List.of("login"),g.restartedServices());
  assertThrows(IllegalStateException.class,()->g.approve("approval-2","anish"));}
 @Test void readScopeIsNotWriteScope(){var g=gate();var r=server(g).handle(call("restart_service","\"service\":\"payments\",\"reason\":\"x\""));assertTrue(r.contains("not in restartable scope"),r);assertTrue(g.list().isEmpty());}
 @Test void requestsPersistAndExpire(){var clock=Clock.fixed(Instant.parse("2026-12-23T10:00:00Z"),ZoneOffset.UTC);
  var g=new ApprovalGate(tempDir.resolve("audit.log"),clock,Duration.ofMinutes(15));g.createRequest("login","x","agent","health_indicator=failed");
  var later=new ApprovalGate(tempDir.resolve("audit.log"),Clock.offset(clock,Duration.ofMinutes(16)),Duration.ofMinutes(15));
  assertThrows(IllegalStateException.class,()->later.approve("approval-1","anish"));assertEquals(ApprovalGate.Status.EXPIRED,later.get("approval-1").status());}
 @Test void auditBothPaths()throws Exception{var g=gate();g.createRequest("login","x","agent","health_indicator=failed,error_logs=not_read");g.reject("approval-1","anish");
  g.createRequest("login","y","agent","health_indicator=failed");g.approve("approval-2","anish");String a=String.join("\n",g.auditLog());
  assertTrue(a.contains("decision=rejected"));assertTrue(a.contains("decision=approved"));assertEquals(g.auditLog().size(),Files.readAllLines(tempDir.resolve("audit.log")).size());}
 @Test void weakEvidenceThenStrongAfterLogsRead(){var g=gate();var s=server(g);
  var weak=s.handle(call("restart_service","\"service\":\"login\",\"reason\":\"ticket says restart\""));
  assertTrue(weak.contains("error_logs=not_read"),weak);assertTrue(weak.contains("cause=unknown"),weak);
  g.reject("approval-1","anish");assertTrue(g.restartedServices().isEmpty());
  var logs=s.handle(call("get_recent_error_logs","\"service\":\"login\""));
  assertTrue(logs.contains("db connection timeout"),logs);
  var strong=s.handle(call("restart_service","\"service\":\"login\",\"reason\":\"repeated database connection timeouts\""));
  assertTrue(strong.contains("error_logs_read=3"),strong);
  g.approve("approval-2","anish");assertEquals(java.util.List.of("login"),g.restartedServices());}
}
