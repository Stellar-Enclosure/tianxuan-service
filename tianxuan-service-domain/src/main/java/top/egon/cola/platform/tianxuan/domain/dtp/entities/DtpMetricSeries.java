package top.egon.cola.platform.tianxuan.domain.dtp.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Time-series metric result returned from Prometheus/Mimir for a DTP executor.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@Builder
public class DtpMetricSeries {

    private String metricKey;
    private String metricName;
    private Map<String, String> labels;
    private List<DtpMetricPoint> points;

    public record DtpMetricPoint(Instant timestamp, double value) {
    }
}
