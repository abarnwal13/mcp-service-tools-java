package com.anish.mcp;
/** Separate human channel demo. Never expose as MCP tool. Production: SSO approval UI. */
public final class HumanApprovalCli{
 public static void main(String[] args){
  String expected=System.getenv("MCP_HUMAN_APPROVAL_TOKEN");
  String provided=System.getenv("MCP_HUMAN_APPROVAL_TOKEN_PROVIDED");
  if(expected==null||expected.isBlank()||!expected.equals(provided)){System.err.println("Human approval token missing or wrong");System.exit(2);}
  if(args.length<1){System.err.println("Usage: list | approve <id> <approver> | reject <id> <approver>");System.exit(2);}
  ApprovalGate gate=new ApprovalGate();
  switch(args[0]){case "list"->gate.list().forEach(r->System.out.println(r.id()+" "+r.status()+" service="+r.service()+" evidence="+r.evidence()+" expires="+r.expiresAt()+" reason(untrusted)="+r.reason()));
   case "approve"->{var r=gate.approve(args[1],args[2]);System.out.println("{\"status\":\"restarted_simulated\",\"approval_id\":\""+r.id()+"\"}");}
   case "reject"->{var r=gate.reject(args[1],args[2]);System.out.println("{\"status\":\"rejected\",\"action\":\"none\",\"approval_id\":\""+r.id()+"\"}");}
   default->throw new IllegalArgumentException("Unknown command");}}}
