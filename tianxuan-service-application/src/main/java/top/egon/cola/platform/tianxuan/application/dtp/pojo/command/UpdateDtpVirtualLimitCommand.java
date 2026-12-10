package top.egon.cola.platform.tianxuan.application.dtp.pojo.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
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
public class UpdateDtpVirtualLimitCommand {

    @NotBlank
    private String appName;

    @NotBlank
    private String instanceId;

    @NotBlank
    private String executorName;

    @NotNull
    @Positive
    private Integer concurrencyLimit;

    @NotBlank
    private String operator;
}
