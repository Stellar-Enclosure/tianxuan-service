package top.egon.cola.platform.tianxuan.domain.logs.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Validated search parameters for multi-domain runtime log querying.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemLogSearchCriteria {

    private String category;
    private String platformSource;
    private String osSource;

    private String namespace;
    private String pod;
    private String container;

    private String host;
    private String service;

    private String node;
    private String unit;
    private String cephDaemon;

    private String level;
    private String traceId;
    private String keyword;

    private Instant startTime;
    private Instant endTime;
    private Integer lookbackMinutes;
    private Integer limit;
    private String direction;
}
