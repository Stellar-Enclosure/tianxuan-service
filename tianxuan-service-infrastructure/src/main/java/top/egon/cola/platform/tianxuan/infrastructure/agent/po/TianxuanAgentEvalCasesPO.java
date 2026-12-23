package top.egon.cola.platform.tianxuan.infrastructure.agent.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;
import top.egon.cola.component.common.mybatis.model.EgonColaModelValidationGroups;
import top.egon.cola.component.common.mybatis.model.EgonModel;

@Data
@ToString(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@TableName("tianxuan_agent_eval_cases")
public class TianxuanAgentEvalCasesPO extends EgonModel<TianxuanAgentEvalCasesPO> {
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @Size(max = 96)
    @TableField(value = "case_code", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    @ToString.Include
    private String caseCode;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @Size(max = 256)
    @TableField(value = "title", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private String title;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @Size(max = 32)
    @TableField(value = "category", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private String category;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @Size(max = 128)
    @TableField(value = "agent_key", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private String agentKey;
    @Size(max = 128)
    @TableField(value = "source_run_id", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.ALWAYS)
    private String sourceRunId;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @TableField(value = "input_prompt", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private String inputPrompt;
    @TableField(value = "expected_tools", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.ALWAYS)
    private String expectedTools;
    @TableField(value = "expected_keywords", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.ALWAYS)
    private String expectedKeywords;
    @TableField(value = "forbidden_keywords", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.ALWAYS)
    private String forbiddenKeywords;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @TableField(value = "expected_blocked", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private Boolean expectedBlocked;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @TableField(value = "max_steps", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private Integer maxSteps;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @TableField(value = "max_tokens", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private Integer maxTokens;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @Size(max = 16)
    @TableField(value = "severity", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private String severity;
    @TableField(value = "tags", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.ALWAYS)
    private String tags;
    @TableField(value = "notes", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.ALWAYS)
    private String notes;
    @NotNull(groups = {EgonColaModelValidationGroups.Insert.class, EgonColaModelValidationGroups.Persisted.class})
    @Size(max = 32)
    @TableField(value = "status", insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NOT_NULL)
    private String status;
}
