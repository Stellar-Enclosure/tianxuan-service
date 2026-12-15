package top.egon.cola.platform.tianxuan.domain.logs.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Aggregated result of a bounded Loki runtime log query including server-side volume histogram buckets.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemLogQueryReport {

    private boolean lokiConnected;
    private String statusMessage;
    private String category;
    private String executedLogQl;

    private Instant startTime;
    private Instant endTime;
    private int limit;
    private int returnedCount;
    private long windowTotalCount;
    private long windowErrorCount;
    private long windowWarnCount;
    private boolean truncated;
    private Instant observedAt;

    private List<SystemLogVolumeBucket> volumeBuckets;
    private List<SystemLogEntrySnapshot> entries;
}
