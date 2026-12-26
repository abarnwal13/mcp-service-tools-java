package com.anish.mcp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Tells the on-call human that an approval request is waiting.
 *
 * In a real product this sends a Slack message or an email with a
 * link to the approval page. This demo has no Slack workspace and
 * no mail server, so it writes the same message to a local file
 * (oncall-alerts.log) and prints it to stderr. The important part
 * is the flow: the agent asks, the server saves the request, and
 * then a human gets notified. The agent never approves anything.
 */
public final class OnCallNotifier {

    private final Path alertFile;
    private final String approvalPageBaseUrl;

    public OnCallNotifier(Path alertFile) {
        this(alertFile, System.getenv().getOrDefault(
                "MCP_APPROVAL_PAGE_BASE_URL", "https://approvals.example.com/requests"));
    }

    public OnCallNotifier(Path alertFile, String approvalPageBaseUrl) {
        this.alertFile = alertFile;
        this.approvalPageBaseUrl = approvalPageBaseUrl;
    }

    /** Sends (simulates) the on-call alert for one pending request. */
    public void notifyApprovalNeeded(ApprovalGate.Request request) {
        String message = """
                [SIMULATED ON-CALL ALERT - Slack/email in a real product]
                Approval needed: restart %s
                Action requested: restart %s
                Request: %s
                Agent's reason (untrusted, do not believe it blindly): %s
                Evidence captured by the server: %s
                Error logs: %s
                This request expires at: %s
                Open the approval page, log in, then Approve or Reject:
                %s/%s
                In this demo, decide with HumanApprovalCli in a separate terminal.
                """.formatted(
                request.service(),
                request.service(),
                request.id(),
                request.reason(),
                request.evidence(),
                request.evidence().contains("error_logs=not_read") ? "not read yet - cause unknown" : "read - see server evidence above",
                request.expiresAt(),
                approvalPageBaseUrl,
                request.id());
        System.err.print("[oncall-alert] " + message);
        try {
            Files.createDirectories(alertFile.toAbsolutePath().getParent());
            Files.writeString(alertFile, message + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("[oncall-alert] write failed: " + e.getMessage());
        }
    }

    public Path alertFile() {
        return alertFile;
    }
}
