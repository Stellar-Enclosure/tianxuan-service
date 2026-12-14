package top.egon.cola.platform.tianxuan.infrastructure.dtp.repo;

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
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.component.common.mybatis.extension.EgonColaRepository;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.dao.DtpAuditEventDAO;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;

import java.util.List;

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
        EgonColaTenantIdProvider.currentTenantId();
        int maxPageSize = properties != null && properties.getPagination() != null
                ? properties.getPagination().getMaxPageSize()
                : 500;
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), maxPageSize);
        String normalizedApp = StringUtils.hasText(appName) ? appName.trim() : null;
        String normalizedInstance = StringUtils.hasText(instanceId) ? instanceId.trim() : null;
        String normalizedExecutor = StringUtils.hasText(executorName) ? executorName.trim() : null;
        String normalizedOperator = StringUtils.hasText(operator) ? operator.trim() : null;

        long total = baseMapper.countActivePage(normalizedApp, normalizedInstance, normalizedExecutor, normalizedOperator);
        Page<DtpAuditEventPO> result = Page.of(safePage, safeSize, total);
        if (total <= 0L) {
            result.setRecords(List.of());
            return result;
        }
        long offset = (long) (safePage - 1) * safeSize;
        result.setRecords(baseMapper.selectActivePage(
                normalizedApp, normalizedInstance, normalizedExecutor, normalizedOperator, offset, safeSize));
        return result;
    }
}
