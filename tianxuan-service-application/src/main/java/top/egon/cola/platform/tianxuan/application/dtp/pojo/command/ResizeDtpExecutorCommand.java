package top.egon.cola.platform.tianxuan.application.dtp.pojo.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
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
public class ResizeDtpExecutorCommand {

    @NotBlank
    private String appName;

    private String instanceId;

    @NotBlank
    private String executorName;

    @NotBlank
    private String executorKind;

    @NotNull
    @Positive
    private Integer corePoolSize;

    @NotNull
    @Positive
    private Integer maximumPoolSize;

    @PositiveOrZero
    private Long keepAliveSeconds;

    private Boolean allowCoreThreadTimeOut;

    @Positive
    private Integer queueCapacity;

    @NotBlank
    private String operator;
}
