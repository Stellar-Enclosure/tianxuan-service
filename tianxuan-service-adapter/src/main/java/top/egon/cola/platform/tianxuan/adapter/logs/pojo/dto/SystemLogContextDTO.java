package top.egon.cola.platform.tianxuan.adapter.logs.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Input DTO for querying surrounding log context lines around an anchor timestamp on a Loki stream.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemLogContextDTO {

    @NotBlank(message = "anchorTimestampNs is required")
    private String anchorTimestampNs;

    private Integer windowSeconds;

    private Integer limit;

    @NotEmpty(message = "streamLabels is required")
    private Map<String, String> streamLabels;
}
