package com.anish.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/**
 * Human approval gate. MCP tools fetch facts and request writes;
 * the LLM summarizes/reasons. Approval decisions are NOT MCP
 * tools: an agent must never approve its own request. A human
 * is notified (simulated Slack/email alert) and decides through a separate authenticated channel (demo CLI;
 * production: SSO UI) sharing this durable request store.
 */
public final class ApprovalGate {
    public enum Status { PENDING, REJECTED, APPROVED_EXECUTED, EXPIRED }
    public record Request(String id,String service,String reason,String requestedBy,
        String evidence,Instant createdAt,Instant expiresAt,Status status,String decidedBy) {}
    private final Path auditFile,stateFile; private final Clock clock; private final Duration ttl; private final OnCallNotifier notifier;
    private final List<String> auditLines=new ArrayList<>(),restarted=new ArrayList<>();
    public ApprovalGate(){this(Path.of("audit.log"),Clock.systemUTC(),Duration.ofMinutes(15));}
    public ApprovalGate(Path auditFile){this(auditFile,Clock.systemUTC(),Duration.ofMinutes(15));}
    public ApprovalGate(Path auditFile,Clock clock,Duration ttl){this.auditFile=auditFile;this.clock=clock;this.ttl=ttl;
        Path parent=auditFile.toAbsolutePath().getParent(); stateFile=parent.resolve("approvals.tsv");
        String alertEnv=System.getenv("MCP_ONCALL_ALERT_FILE");
        notifier=new OnCallNotifier(alertEnv==null||alertEnv.isBlank()?parent.resolve("oncall-alerts.log"):Path.of(alertEnv));}
    public synchronized Request createRequest(String service,String reason,String requestedBy,String evidence){
        Map<String,Request> all=load(); String id="approval-"+(all.size()+1);
        Instant now=clock.instant(); Request r=new Request(id,clean(service),clean(reason==null||reason.isBlank()?"no reason given":reason),
          clean(requestedBy==null||requestedBy.isBlank()?"agent (untrusted label)":requestedBy),clean(evidence==null?"not captured":evidence),now,now.plus(ttl),Status.PENDING,null);
        all.put(id,r); save(all); audit(r,"requested",null,"approval_required"); notifier.notifyApprovalNeeded(r); return r;}
    public synchronized Request approve(String id,String approver){Request r=requirePending(id);
        Request d=decide(r,Status.APPROVED_EXECUTED,approver); restarted.add(d.service()); audit(d,"approved",approver,"restarted_simulated"); return d;}
    public synchronized Request reject(String id,String approver){Request r=requirePending(id);
        Request d=decide(r,Status.REJECTED,approver); audit(d,"rejected",approver,"none"); return d;}
    public synchronized List<Request> list(){Map<String,Request> all=load(); boolean changed=false;
        for(Request r:new ArrayList<>(all.values())) if(r.status()==Status.PENDING&&clock.instant().isAfter(r.expiresAt())){all.put(r.id(),decide(r,Status.EXPIRED,"system"));changed=true;}
        if(changed)save(all); return List.copyOf(all.values());}
    public synchronized Request get(String id){Request r=load().get(id); if(r==null)throw new IllegalArgumentException("Unknown approval_id: "+id); return r;}
    public synchronized List<String> auditLog(){return List.copyOf(auditLines);}
    public synchronized List<String> restartedServices(){return List.copyOf(restarted);}
    private Request decide(Request r,Status s,String by){Request d=new Request(r.id(),r.service(),r.reason(),r.requestedBy(),r.evidence(),r.createdAt(),r.expiresAt(),s,clean(by));
        Map<String,Request> all=load(); all.put(d.id(),d); save(all); return d;}
    private Request requirePending(String id){Request r=get(id);
        if(r.status()==Status.PENDING&&clock.instant().isAfter(r.expiresAt())){Request d=decide(r,Status.EXPIRED,"system");audit(d,"expired","system","none");throw new IllegalStateException("Approval "+id+" expired");}
        if(r.status()!=Status.PENDING)throw new IllegalStateException("Approval "+id+" already decided: "+r.status()); return r;}
    private Map<String,Request> load(){Map<String,Request> all=new LinkedHashMap<>(); if(!Files.exists(stateFile))return all;
        try{for(String line:Files.readAllLines(stateFile)){if(line.isBlank())continue; String[] p=line.split("\\t",-1);
          all.put(dec(p[0]),new Request(dec(p[0]),dec(p[1]),dec(p[2]),dec(p[3]),dec(p[4]),Instant.parse(dec(p[5])),Instant.parse(dec(p[6])),Status.valueOf(dec(p[7])),p[8].isEmpty()?null:dec(p[8])));}}catch(IOException e){throw new IllegalStateException(e);} return all;}
    private void save(Map<String,Request> all){try{Files.createDirectories(stateFile.getParent()); List<String> lines=new ArrayList<>();
        for(Request r:all.values())lines.add(String.join("\t",enc(r.id()),enc(r.service()),enc(r.reason()),enc(r.requestedBy()),enc(r.evidence()),enc(r.createdAt().toString()),enc(r.expiresAt().toString()),enc(r.status().name()),r.decidedBy()==null?"":enc(r.decidedBy())));
        Path tmp=stateFile.resolveSibling("approvals.tmp"); Files.write(tmp,lines); Files.move(tmp,stateFile,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(IOException e){throw new IllegalStateException(e);}}
    private void audit(Request r,String decision,String approver,String result){String line=clock.instant()+" approval_id="+r.id()+" service="+r.service()+" requested_by="+r.requestedBy()+" evidence="+r.evidence()+" expires_at="+r.expiresAt()+" decision="+decision+" approver="+(approver==null?"-":clean(approver))+" result="+result;
        auditLines.add(line); System.err.println("[audit] "+line); try{Files.createDirectories(auditFile.toAbsolutePath().getParent());Files.writeString(auditFile,line+System.lineSeparator(),StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(IOException e){System.err.println("[audit] write failed: "+e.getMessage());}}
    static String clean(String s){return s==null?"":s.replaceAll("[\\r\\n\\t]"," ").trim();}
    private static String enc(String s){return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
    private static String dec(String s){return new String(Base64.getUrlDecoder().decode(s),StandardCharsets.UTF_8);}
}
