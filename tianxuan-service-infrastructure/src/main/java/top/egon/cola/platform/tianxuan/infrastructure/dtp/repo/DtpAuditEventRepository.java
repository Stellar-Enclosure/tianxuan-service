package top.egon.cola.platform.tianxuan.infrastructure.dtp.repo;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.common.mybatis.extension.EgonColaRepository;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.dao.DtpAuditEventDAO;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;

@Validated
@Repository("dtpAuditEventRepository")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DtpAuditEventRepository extends EgonColaRepository<DtpAuditEventDAO, DtpAuditEventPO> {

    @Getter
    @Qualifier("dtpAuditEventDAO")
    private final DtpAuditEventDAO baseMapper;

    @Getter(AccessLevel.PROTECTED)
    private final EgonColaMybatisPlusProperties properties;

    public Page<DtpAuditEventPO> queryPage(String appName,
                                           String instanceId,
                                           String executorName,
                                           String operator,
                                           int page,
                                           int size) {
        LambdaQueryWrapper<DtpAuditEventPO> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(appName)) {
            wrapper.eq(DtpAuditEventPO::getAppName, appName);
        }
        if (StringUtils.hasText(instanceId)) {
            wrapper.eq(DtpAuditEventPO::getInstanceId, instanceId);
        }
        if (StringUtils.hasText(executorName)) {
            wrapper.eq(DtpAuditEventPO::getExecutorName, executorName);
        }
        if (StringUtils.hasText(operator)) {
            wrapper.eq(DtpAuditEventPO::getOperator, operator);
        }
        wrapper.orderByDesc(DtpAuditEventPO::getOccurredAt, DtpAuditEventPO::getId);
        return page(Page.of(page, size), wrapper);
    }
}
