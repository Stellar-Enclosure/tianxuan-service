package top.egon.cola.platform.tianxuan.infrastructure.k8s.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sServiceSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadSnapshot;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KubernetesResourceParserTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesCpuAndMemoryQuantitiesAccurately() {
        assertThat(KubernetesResourceParser.parseCpuMillis("100m")).isEqualTo(100L);
        assertThat(KubernetesResourceParser.parseCpuMillis("1")).isEqualTo(1000L);
        assertThat(KubernetesResourceParser.parseCpuMillis("0.5")).isEqualTo(500L);
        assertThat(KubernetesResourceParser.parseMemoryBytes("384Mi")).isEqualTo(384L * 1024 * 1024);
        assertThat(KubernetesResourceParser.parseMemoryBytes("1Gi")).isEqualTo(1024L * 1024 * 1024);
    }

    @Test
    void parsesDeploymentPodAndServiceWithEndpointSlices() throws Exception {
        JsonNode deployNode = mapper.readTree("""
                {
                  "metadata": {
                    "namespace": "ziwei-test",
                    "name": "tianshu-admin-stable",
                    "uid": "uid-deploy-1",
                    "creationTimestamp": "2026-12-12T10:00:00Z",
                    "labels": {"app.kubernetes.io/name": "tianshu-admin", "app.kubernetes.io/part-of": "tianshu", "release": "stable"}
                  },
                  "spec": {
                    "replicas": 2,
                    "template": {
                      "metadata": {"annotations": {"kubectl.kubernetes.io/restartedAt": "2026-12-12T11:00:00Z"}},
                      "spec": {
                        "volumes": [{"name": "runtime", "configMap": {"name": "tianshu-runtime"}}],
                        "containers": [{
                          "name": "application",
                          "image": "harbor.k8s.internal.egon.top/stellar-ziwei/tianshu-admin@sha256:abcdef123456",
                          "resources": {"requests": {"cpu": "100m", "memory": "384Mi"}, "limits": {"cpu": "500m", "memory": "768Mi"}}
                        }]
                      }
                    }
                  },
                  "status": {"readyReplicas": 2, "updatedReplicas": 2, "availableReplicas": 2}
                }
                """);
        K8sWorkloadSnapshot workload = KubernetesResourceParser.parseWorkload("Deployment", deployNode);
        assertThat(workload.isHealthy()).isTrue();
        assertThat(workload.getAppName()).isEqualTo("tianshu-admin");
        assertThat(workload.getImageDigest()).isEqualTo("sha256:abcdef123456");
        assertThat(workload.getConfigMapRefs()).containsExactly("tianshu-runtime");
        assertThat(workload.getCpuRequestMillis()).isEqualTo(200L);

        JsonNode rsNode = mapper.readTree("""
                {
                  "metadata": {
                    "name": "tianshu-admin-stable-7b9f",
                    "uid": "uid-rs-1",
                    "ownerReferences": [{"kind": "Deployment", "name": "tianshu-admin-stable", "controller": true}]
                  }
                }
                """);
        JsonNode podNode = mapper.readTree("""
                {
                  "metadata": {
                    "namespace": "ziwei-test",
                    "name": "tianshu-admin-stable-7b9f-abc",
                    "uid": "uid-pod-1",
                    "ownerReferences": [{"kind": "ReplicaSet", "name": "tianshu-admin-stable-7b9f", "uid": "uid-rs-1", "controller": true}]
                  },
                  "spec": {
                    "nodeName": "worker01",
                    "containers": [{"name": "application", "image": "img:1"}]
                  },
                  "status": {
                    "phase": "Running",
                    "podIP": "10.244.8.33",
                    "conditions": [{"type": "Ready", "status": "True"}],
                    "containerStatuses": [{
                      "name": "application",
                      "ready": true,
                      "restartCount": 1,
                      "state": {"running": {"startedAt": "2026-12-12T10:01:00Z"}},
                      "lastState": {"terminated": {"reason": "OOMKilled", "exitCode": 137}}
                    }]
                  }
                }
                """);
        K8sPodSnapshot pod = KubernetesResourceParser.parsePod(podNode, Map.of("uid-rs-1", rsNode));
        assertThat(pod.getWorkloadKind()).isEqualTo("Deployment");
        assertThat(pod.getWorkloadName()).isEqualTo("tianshu-admin-stable");
        assertThat(pod.isReady()).isTrue();
        assertThat(pod.getRestartCount()).isEqualTo(1);
        assertThat(pod.getLastTerminationReason()).isEqualTo("OOMKilled");

        JsonNode svcNode = mapper.readTree("""
                {
                  "metadata": {"namespace": "ziwei-test", "name": "tianshu-admin-http", "uid": "uid-svc-1"},
                  "spec": {
                    "type": "ClusterIP",
                    "clusterIP": "192.168.20.144",
                    "selector": {"app.kubernetes.io/name": "tianshu-admin"},
                    "ports": [{"name": "http", "protocol": "TCP", "appProtocol": "http", "port": 18080, "targetPort": 18080}]
                  }
                }
                """);
        JsonNode sliceNode = mapper.readTree("""
                {
                  "metadata": {"labels": {"kubernetes.io/service-name": "tianshu-admin-http"}},
                  "ports": [{"name": "http", "protocol": "TCP", "port": 18080}],
                  "endpoints": [{
                    "addresses": ["10.244.8.33"],
                    "conditions": {"ready": true, "serving": true, "terminating": false},
                    "targetRef": {"kind": "Pod", "name": "tianshu-admin-stable-7b9f-abc", "uid": "uid-pod-1"}
                  }]
                }
                """);
        K8sServiceSnapshot svc = KubernetesResourceParser.parseService(
                svcNode, List.of(sliceNode), Map.of("uid-pod-1", pod), "ziwei", "test");
        assertThat(svc.isHealthy()).isTrue();
        assertThat(svc.getAppCode()).isEqualTo("tianshu");
        assertThat(svc.getReadyEndpoints()).isEqualTo(1);
        assertThat(svc.getEndpoints().getFirst().getNodeName()).isEqualTo("worker01");
    }
}
