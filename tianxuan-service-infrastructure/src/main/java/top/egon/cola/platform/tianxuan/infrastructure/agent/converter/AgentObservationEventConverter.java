package top.egon.cola.platform.tianxuan.infrastructure.agent.converter;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import top.egon.cola.component.common.core.converter.BaseForwardConverter;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentObservationEventsPO;

@Mapper(componentModel = "spring")
public interface AgentObservationEventConverter
        extends BaseForwardConverter<AgentObservationEventVO, TianxuanAgentObservationEventsPO> {
    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "content", ignore = true)
    @Mapping(target = "digest", ignore = true)
    @Mapping(target = "createUserId", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "updateUserId", ignore = true)
    @Mapping(target = "updateTime", ignore = true)
    @Mapping(target = "deletedAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    TianxuanAgentObservationEventsPO toTarget(AgentObservationEventVO event);
}
