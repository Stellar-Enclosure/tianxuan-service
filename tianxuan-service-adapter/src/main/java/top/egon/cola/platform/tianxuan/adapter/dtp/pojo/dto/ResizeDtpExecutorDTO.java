package top.egon.cola.platform.tianxuan.adapter.dtp.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
public class ResizeDtpExecutorDTO {

    @NotBlank
    @Schema(description = "PLATFORM_THREAD_POOL or SPRING_THREAD_POOL_TASK_EXECUTOR")
    private String executorKind;

    @NotNull
    @Positive
    @Schema(minimum = "1")
    private Integer corePoolSize;

    @NotNull
    @Positive
    @Schema(minimum = "1")
    private Integer maximumPoolSize;

    @PositiveOrZero
    private Long keepAliveSeconds;

    private Boolean allowCoreThreadTimeOut;

    @Positive
    @Schema(description = "Optional actual queue capacity for resizable queues", nullable = true, minimum = "1")
    private Integer queueCapacity;

    @Schema(description = "Optional fallback operator when not derived from authenticated principal")
    private String operator;
}
