package top.egon.cola.platform.tianxuan.adapter.dtp.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
public class UpdateDtpVirtualLimitDTO {

    @NotNull
    @Positive
    @Schema(description = "Positive concurrency limit for bounded virtual thread executor", minimum = "1")
    private Integer concurrencyLimit;

    @Schema(description = "Optional fallback operator when not derived from authenticated principal")
    private String operator;
}
