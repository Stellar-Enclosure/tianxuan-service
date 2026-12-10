package top.egon.cola.platform.tianxuan.infrastructure.dtp.dao;

import org.apache.ibatis.annotations.Mapper;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;

@Mapper
@Validated
public interface DtpAuditEventDAO extends EgonColaMapper<DtpAuditEventPO> {
}
