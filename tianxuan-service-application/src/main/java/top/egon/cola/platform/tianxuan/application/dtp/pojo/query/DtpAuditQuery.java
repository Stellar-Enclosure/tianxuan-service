package top.egon.cola.platform.tianxuan.application.dtp.pojo.query;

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
public class DtpAuditQuery {

    private String appName;
    private String instanceId;
    private String executorName;
    private String operator;
    @Builder.Default
    private int page = 1;
    @Builder.Default
    private int size = 20;
}
