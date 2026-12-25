package com.anish.mcp;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.regex.*;
/** MCP tools fetch facts only; the LLM summarizes and reasons.
 * restart_service only creates an approval request. Approve/reject
 * are deliberately NOT MCP tools: agent must not self-approve.
 * Human decides via separate authenticated channel (HumanApprovalCli demo). */
public final class McpServer{
 private static final Pattern METHOD=Pattern.compile("\"method\"\\s*:\\s*\"([^\"]+)\"");
 private static final Pattern ID=Pattern.compile("\"id\"\\s*:\\s*(\"[^\"]+\"|\\d+)");
 private static final Pattern TOOL=Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");
 private static final Pattern SERVICE=Pattern.compile("\"service\"\\s*:\\s*\"([^\"]+)\"");
 private static final Pattern REASON=Pattern.compile("\"reason\"\\s*:\\s*\"([^\"]*)\"");
 private static final Pattern REQUESTED=Pattern.compile("\"requested_by\"\\s*:\\s*\"([^\"]+)\"");
 private final ServiceRegistry registry;private final HealthChecker checker;
 private final ErrorLogChecker errorLogs=new ErrorLogChecker();
 private final java.util.Set<String> logsRead=new java.util.HashSet<>();private final ApprovalGate gate;
 public McpServer(ServiceRegistry r,HealthChecker c){this(r,c,new ApprovalGate());}
 public McpServer(ServiceRegistry r,HealthChecker c,ApprovalGate g){registry=r;checker=c;gate=g;}
 public static void main(String[] args)throws Exception{var s=new McpServer(ServiceRegistry.fromEnvironment(),new HealthChecker());
  var in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));String line;
  while((line=in.readLine())!=null){if(line.isBlank())continue;String r=s.handle(line);if(r!=null){System.out.println(r);System.out.flush();}}}
 String handle(String req){String m=extract(METHOD,req),id=extractRaw(ID,req);if(m==null)return error(id,-32600,"Invalid Request");
  try{return switch(m){
   case "initialize"->result(id,"{\"protocolVersion\":\"2024-11-05\",\"capabilities\":{\"tools\":{}},\"serverInfo\":{\"name\":\"mcp-service-tools\",\"version\":\"0.2.0\"}}");
   case "notifications/initialized"->null;
   case "tools/list"->result(id,"{\"tools\":["
    +"{\"name\":\"list_services\",\"description\":\"List services allowed to inspect\",\"inputSchema\":{\"type\":\"object\",\"properties\":{}}},"
    +"{\"name\":\"get_service_health\",\"description\":\"Facts only: simulated health indicator for example service\",\"inputSchema\":{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"}},\"required\":[\"service\"]}},"
    +"{\"name\":\"get_recent_error_logs\",\"description\":\"Facts only: recent error log lines; LLM summarizes\",\"inputSchema\":{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}},\"required\":[\"service\"]}},"
    +"{\"name\":\"restart_service\",\"description\":\"Request simulated restart approval; does NOT restart\",\"inputSchema\":{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"},\"reason\":{\"type\":\"string\"},\"requested_by\":{\"type\":\"string\"}},\"required\":[\"service\",\"reason\"]}}]}");
   case "tools/call"->callTool(id,req);default->error(id,-32601,"Method not found: "+m);};
  }catch(Exception e){return error(id,-32603,String.valueOf(e.getMessage()));}}
 private String callTool(String id,String req)throws Exception{String tool=extract(TOOL,req);
  try{
   if("list_services".equals(tool)){String n=String.join(",",registry.allowedServices().stream().map(x->"\""+x+"\"").toList());
    return toolResult(id,"{\"allowed_services\":["+n+"]}",false);}
   if("get_service_health".equals(tool)){var h=checker.check(registry.require(extract(SERVICE,req)));
    return toolResult(id,"{\"service\":\""+h.service()+"\",\"indicator\":\""+h.indicator()+"\",\"description\":\""+escape(h.description())+"\",\"latency_ms\":"+h.latencyMs()+"}",false);}
   if("get_recent_error_logs".equals(tool)){var svc=registry.require(extract(SERVICE,req));logsRead.add(svc.name());
    return toolResult(id,errorLogsJson(svc,errorLogs.recent(svc,limitArg(req))),false);}
   if("restart_service".equals(tool)){var svc=registry.requireRestartable(extract(SERVICE,req));
    var h=checker.check(svc);
    // Evidence strength matches the story: before logs are read it is
    // weak (health failed, cause unknown); after the agent reads the
    // error logs, the server can attach the log facts it served.
    String evidence="health_indicator="+h.indicator()+(logsRead.contains(svc.name())
      ? ",error_logs_read="+errorLogs.recent(svc,20).size()+",top_error=database_connection_timeout"
      : ",error_logs=not_read,cause=unknown");
    var r=gate.createRequest(svc.name(),extract(REASON,req),extract(REQUESTED,req),evidence);
    return toolResult(id,"{\"status\":\"approval_required\",\"approval_id\":\""+r.id()+"\",\"service\":\""+r.service()+"\",\"reason_untrusted\":\""+escape(r.reason())+"\",\"evidence\":\""+escape(r.evidence())+"\",\"expires_at\":\""+r.expiresAt()+"\",\"notification\":\"simulated_oncall_alert_sent\"}",false);}
  }catch(IllegalArgumentException e){return toolResult(id,"{\"error\":\""+escape(e.getMessage())+"\"}",true);}
  return toolResult(id,"{\"error\":\"Unknown tool: "+escape(String.valueOf(tool))+"\"}",true);}
 private String errorLogsJson(ServiceRegistry.Service svc,java.util.List<String> list){
  StringBuilder sb=new StringBuilder("{\"service\":\"").append(svc.name()).append("\",\"error_logs\":[");
  for(int i=0;i<list.size();i++){if(i>0)sb.append(",");sb.append("\"").append(escape(list.get(i))).append("\"");}
  return sb.append("]}").toString();}
 private static int limitArg(String r){var m=Pattern.compile("\"limit\"\\s*:\\s*(\\d+)").matcher(r);return m.find()?Integer.parseInt(m.group(1)):5;}
 private static String result(String id,String j){return "{\"jsonrpc\":\"2.0\",\"id\":"+id+",\"result\":"+j+"}";}
 private static String toolResult(String id,String j,boolean e){return result(id,"{\"content\":[{\"type\":\"text\",\"text\":\""+escape(j)+"\"}],\"isError\":"+e+"}");}
 private static String error(String id,int c,String m){return "{\"jsonrpc\":\"2.0\",\"id\":"+id+",\"error\":{\"code\":"+c+",\"message\":\""+escape(m)+"\"}}";}
 static String escape(String s){return s.replace("\\","\\\\").replace("\"","\\\"");}
 private static String extract(Pattern p,String s){var m=p.matcher(s);return m.find()?m.group(1):null;}
 private static String extractRaw(Pattern p,String s){var m=p.matcher(s);return m.find()?m.group(1):"null";}
}
