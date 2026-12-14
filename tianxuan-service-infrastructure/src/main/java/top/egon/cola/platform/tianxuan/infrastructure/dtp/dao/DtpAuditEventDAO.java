package top.egon.cola.platform.tianxuan.infrastructure.dtp.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;

import java.util.List;

@Mapper
@Validated
public interface DtpAuditEventDAO extends EgonColaMapper<DtpAuditEventPO> {

    long countActivePage(@Param("appName") String appName,
                         @Param("instanceId") String instanceId,
                         @Param("executorName") String executorName,
                         @Param("operator") String operator);

    List<DtpAuditEventPO> selectActivePage(@Param("appName") String appName,
                                           @Param("instanceId") String instanceId,
                                           @Param("executorName") String executorName,
                                           @Param("operator") String operator,
                                           @Param("offset") long offset,
                                           @Param("limit") int limit);
}
