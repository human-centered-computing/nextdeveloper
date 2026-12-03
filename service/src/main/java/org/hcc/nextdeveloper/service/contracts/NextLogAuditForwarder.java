package org.hcc.nextdeveloper.service.contracts;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hcc.nextdeveloper.core.model.AuditEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Optional fail-safe audit event forwarder to NextLog (/api/audit-events) when
 * NEXTLOG_AUDIT_URL and NEXTLOG_INGEST_API_KEY are configured inside NextLife.
 * Never transmits secrets or raw prompts; NextLog unavailability never blocks core workflow.
 */
@Component
public class NextLogAuditForwarder {

    private static final Logger log = LoggerFactory.getLogger(NextLogAuditForwarder.class);

    private final String auditUrl;
    private final String apiKey;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private volatile String deliveryStatus="NOT_TESTED";
    public String deliveryStatus(){return deliveryStatus;}

    public NextLogAuditForwarder(
            @Value("${nextdeveloper.audit.nextlog-url:}") String auditUrl,
            @Value("${nextdeveloper.audit.nextlog-api-key:}") String apiKey,
            ObjectMapper objectMapper
    ) {
        this.auditUrl = auditUrl;
        this.apiKey = apiKey;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    public boolean isConfigured() {
        return auditUrl != null && !auditUrl.isBlank() && apiKey != null && !apiKey.isBlank();
    }

    public void forwardQuietly(AuditEvent event) {
        if (!isConfigured() || event == null) {
            return;
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("module", "nextdeveloper");
            body.put("eventType",event.eventType());body.put("action",event.eventType());
            body.put("actorUserId",event.actorId());body.put("actorUsername",event.actorId());
            body.put("targetType","FactoryTask");body.put("targetId",event.taskId());
            body.put("requestId",event.eventId());body.put("correlationId",event.taskId());
            body.put("eventTime",event.occurredAt().toString());body.put("status","SUCCESS");
            body.put("message",event.eventType()+" -> "+event.toState());
            var metadata=new LinkedHashMap<String,Object>();
            metadata.put("eventId",event.eventId());metadata.put("projectId",event.projectId());
            metadata.put("revisionId",event.revisionId());metadata.put("payloadDigest",event.payloadDigest());
            metadata.put("actorType",event.actorType().name());
            body.put("metadataJson",objectMapper.writeValueAsString(metadata));

            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(auditUrl))
                    .timeout(Duration.ofSeconds(2))
                    .header("Content-Type", "application/json")
                    .header("X-NextLog-Api-Key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            deliveryStatus=response.statusCode()<300?"DELIVERED":"HTTP_"+response.statusCode();
            if (response.statusCode() >= 400) {
                log.warn("NextLog audit forward returned HTTP {} for event {}", response.statusCode(), event.eventId());
            }
        } catch (Exception ex) {
            deliveryStatus="UNAVAILABLE";
            log.debug("NextLog audit forward unavailable for event {}: {}", event.eventId(), ex.getMessage());
        }
    }
}
