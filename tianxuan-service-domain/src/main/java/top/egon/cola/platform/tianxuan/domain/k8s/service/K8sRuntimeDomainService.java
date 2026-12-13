package top.egon.cola.platform.tianxuan.domain.k8s.service;

import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sConfigMapSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sEventSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOperationOutcome;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOverviewReport;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodLogSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sServiceSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadDetail;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadSnapshot;

import java.util.List;
import java.util.Optional;

/**
 * Domain service contract for direct Kubernetes runtime observation and controlled GitOps-compatible operations.
 */
public interface K8sRuntimeDomainService {

    List<String> listManagedNamespaces();

    K8sOverviewReport getOverviewReport(String namespace);

    List<K8sWorkloadSnapshot> listWorkloads(String namespace, String kind, String keyword);

    Optional<K8sWorkloadDetail> getWorkloadDetail(String namespace, String kind, String name);

    List<K8sServiceSnapshot> listServices(String namespace, String appCode, String keyword);

    List<K8sPodSnapshot> listPods(String namespace, String workload, String status, String keyword);

    K8sPodLogSnapshot getPodLogs(String namespace, String podName, String containerName, Integer tailLines, Integer sinceSeconds, boolean timestamps);

    List<K8sEventSnapshot> listEvents(String namespace, String type, String involvedKind, String involvedName, String keyword);

    List<K8sConfigMapSnapshot> listConfigMaps(String namespace, String keyword);

    Optional<K8sConfigMapSnapshot> getConfigMap(String namespace, String name);

    K8sOperationOutcome restartWorkload(String namespace, String kind, String name, String operator);

    K8sOperationOutcome triggerCronJob(String namespace, String name, String operator);
}
