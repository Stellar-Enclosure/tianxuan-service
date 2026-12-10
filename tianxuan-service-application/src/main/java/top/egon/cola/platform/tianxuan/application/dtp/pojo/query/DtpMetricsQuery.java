package top.egon.cola.platform.tianxuan.application.dtp.pojo.query;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@Builder
public class DtpMetricsQuery {

    @NotBlank
    private String appName;

    private String instanceId;

    @NotBlank
    private String executorName;

    private String range;

    private String step;
}
