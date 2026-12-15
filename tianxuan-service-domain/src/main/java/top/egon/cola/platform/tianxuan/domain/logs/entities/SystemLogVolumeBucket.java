package top.egon.cola.platform.tianxuan.domain.logs.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Server-side time-bucketed log volume summary grouped by severity.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemLogVolumeBucket {

    private Instant bucketStart;
    private long totalCount;
    private long errorCount;
    private long warnCount;
}
