package top.egon.cola.platform.tianxuan.domain.logs.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Parsed and normalized runtime log entry across Kubernetes Pods, platform services, Ceph, and Rocky Linux 10 / PVE OS.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemLogEntrySnapshot {

    private String timestampNs;
    private Instant timestamp;
    private String level;
    private String category;
    private String sourceLabel;
    private String message;
    private String rawLine;

    private String traceId;
    private String spanId;
    private String requestId;
    private String tenantId;
    private String logger;
    private String thread;
    private String stackTrace;

    private Map<String, String> labels;
}
