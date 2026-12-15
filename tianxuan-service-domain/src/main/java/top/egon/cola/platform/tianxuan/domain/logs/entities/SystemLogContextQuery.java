package top.egon.cola.platform.tianxuan.domain.logs.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Parameters for retrieving surrounding log lines around an anchor nanosecond timestamp on a specific Loki stream.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemLogContextQuery {

    private String anchorTimestampNs;
    private Integer windowSeconds;
    private Integer limit;
    private Map<String, String> streamLabels;
}
