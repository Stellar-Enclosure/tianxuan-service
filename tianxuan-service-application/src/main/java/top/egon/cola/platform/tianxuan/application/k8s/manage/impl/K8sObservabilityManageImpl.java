package top.egon.cola.platform.tianxuan.application.k8s.manage.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import top.egon.cola.platform.tianxuan.application.k8s.manage.K8sObservabilityManage;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sConfigMapSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sEventSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOperationOutcome;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOverviewReport;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodLogSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sServiceSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadDetail;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.service.K8sRuntimeDomainService;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service("k8sObservabilityManage")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class K8sObservabilityManageImpl implements K8sObservabilityManage {

    private static final Pattern K8S_NAME = Pattern.compile("^[a-z0-9](?:[a-z0-9._-]{0,251}[a-z0-9])?$");

    @Qualifier("k8sRuntimeDomainService")
    private final K8sRuntimeDomainService domainService;

    @Override
    public List<String> listNamespaces() {
        return domainService.listManagedNamespaces();
    }

    @Override
    public K8sOverviewReport getOverviewReport(String namespace) {
        return domainService.getOverviewReport(namespace);
    }

    @Override
    public List<K8sWorkloadSnapshot> listWorkloads(String namespace, String kind, String keyword) {
        return domainService.listWorkloads(namespace, kind, keyword);
    }

    @Override
    public Optional<K8sWorkloadDetail> getWorkloadDetail(String namespace, String kind, String name) {
        requireK8sName("namespace", namespace);
        requireK8sName("name", name);
        return domainService.getWorkloadDetail(namespace, kind, name);
    }

    @Override
    public List<K8sServiceSnapshot> listServices(String namespace, String appCode, String keyword) {
        return domainService.listServices(namespace, appCode, keyword);
    }

    @Override
    public List<K8sPodSnapshot> listPods(String namespace, String workload, String status, String keyword) {
        return domainService.listPods(namespace, workload, status, keyword);
    }

    @Override
    public K8sPodLogSnapshot getPodLogs(String namespace,
                                        String podName,
                                        String containerName,
                                        Integer tailLines,
                                        Integer sinceSeconds,
                                        boolean timestamps) {
        requireK8sName("namespace", namespace);
        requireK8sName("podName", podName);
        if (StringUtils.hasText(containerName)) {
            requireK8sName("containerName", containerName.trim());
        }
        return domainService.getPodLogs(namespace, podName, containerName, tailLines, sinceSeconds, timestamps);
    }

    @Override
    public List<K8sEventSnapshot> listEvents(String namespace,
                                             String type,
                                             String involvedKind,
                                             String involvedName,
                                             String keyword) {
        return domainService.listEvents(namespace, type, involvedKind, involvedName, keyword);
    }

    @Override
    public List<K8sConfigMapSnapshot> listConfigMaps(String namespace, String keyword) {
        return domainService.listConfigMaps(namespace, keyword);
    }

    @Override
    public Optional<K8sConfigMapSnapshot> getConfigMap(String namespace, String name) {
        requireK8sName("namespace", namespace);
        requireK8sName("name", name);
        return domainService.getConfigMap(namespace, name);
    }

    @Override
    public K8sOperationOutcome restartWorkload(String namespace, String kind, String name, String operator) {
        requireK8sName("namespace", namespace);
        requireK8sName("name", name);
        return domainService.restartWorkload(namespace, kind, name, operator);
    }

    @Override
    public K8sOperationOutcome triggerCronJob(String namespace, String name, String operator) {
        requireK8sName("namespace", namespace);
        requireK8sName("name", name);
        return domainService.triggerCronJob(namespace, name, operator);
    }

    private static void requireK8sName(String field, String value) {
        if (value == null || !K8S_NAME.matcher(value).matches()) {
            throw new OrganizationApplicationException(OrganizationFailureType.VALIDATION,
                    "K8S_INVALID_NAME", "Invalid Kubernetes " + field + ": " + value);
        }
    }
}
