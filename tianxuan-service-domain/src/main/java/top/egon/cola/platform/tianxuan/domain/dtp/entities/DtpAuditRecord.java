package top.egon.cola.platform.tianxuan.domain.dtp.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;

/**
 * Durable PostgreSQL-backed audit record for dynamic thread pool governance operations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@Builder
public class DtpAuditRecord {

    private Long id;
    private String eventId;
    private String traceId;
    private String requestId;
    private String appName;
    private String instanceId;
    private String executorName;
    private String executorKind;
    private String operator;
    private String operationType;
    private String payloadJson;
    private String beforeSnapshotJson;
    private String afterSnapshotJson;
    private Long subscriberCount;
    private boolean success;
    private String errorMessage;
    private Instant occurredAt;
    private String traceUrl;
}
