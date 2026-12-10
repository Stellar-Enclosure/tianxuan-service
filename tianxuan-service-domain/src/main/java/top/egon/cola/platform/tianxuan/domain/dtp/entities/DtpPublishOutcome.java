package top.egon.cola.platform.tianxuan.domain.dtp.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * Publication result for a DTP resize or virtual-limit command.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@Builder
public class DtpPublishOutcome {

    private String eventId;
    private String traceId;
    private String appName;
    private String instanceId;
    private String executorName;
    private long subscriberCount;
    private int targetInstances;
    private boolean published;
}
