package top.egon.cola.platform.tianxuan.infrastructure.k8s.client;

import com.fasterxml.jackson.databind.JsonNode;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sConfigMapSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sEventSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sServiceSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadDetail;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadSnapshot;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure parser converting Kubernetes API JSON documents into Tianxuan domain snapshots.
 */
public final class KubernetesResourceParser {

    private KubernetesResourceParser() {
    }

    public static long parseCpuMillis(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0L;
        }
        String value = raw.trim();
        try {
            if (value.endsWith("m")) {
                return new BigDecimal(value.substring(0, value.length() - 1)).longValue();
            }
            if (value.endsWith("n")) {
                return new BigDecimal(value.substring(0, value.length() - 1)).divide(BigDecimal.valueOf(1_000_000L)).longValue();
            }
            return new BigDecimal(value).multiply(BigDecimal.valueOf(1000L)).longValue();
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    public static long parseMemoryBytes(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0L;
        }
        String value = raw.trim();
        String[][] units = {
                {"Ki", "1024"},
                {"Mi", "1048576"},
                {"Gi", "1073741824"},
                {"Ti", "1099511627776"},
                {"K", "1000"},
                {"k", "1000"},
                {"M", "1000000"},
                {"G", "1000000000"},
                {"T", "1000000000000"}
        };
        try {
            for (String[] unit : units) {
                if (value.endsWith(unit[0])) {
                    BigDecimal num = new BigDecimal(value.substring(0, value.length() - unit[0].length()));
                    return num.multiply(new BigDecimal(unit[1])).longValue();
                }
            }
            return new BigDecimal(value).longValue();
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    public static K8sWorkloadSnapshot parseWorkload(String kind, JsonNode item) {
        JsonNode meta = item.path("metadata");
        String namespace = text(meta, "namespace");
        String name = text(meta, "name");
        String uid = text(meta, "uid");
        Map<String, String> labels = stringMap(meta.path("labels"));
        String appName = deriveAppName(labels, name);
        String partOf = labels.getOrDefault("app.kubernetes.io/part-of", deriveSystemPrefix(name));
        String release = labels.getOrDefault("release", "");
        Instant createdAt = parseInstant(text(meta, "creationTimestamp"));

        JsonNode spec = item.path("spec");
        JsonNode status = item.path("status");
        JsonNode podTemplateSpec = "CronJob".equals(kind)
                ? spec.path("jobTemplate").path("spec").path("template").path("spec")
                : spec.path("template").path("spec");
        JsonNode templateAnnotations = "CronJob".equals(kind)
                ? spec.path("jobTemplate").path("spec").path("template").path("metadata").path("annotations")
                : spec.path("template").path("metadata").path("annotations");
        String restartedAt = text(templateAnnotations, "kubectl.kubernetes.io/restartedAt");

        List<String> images = new ArrayList<>();
        long cpuReq = 0L;
        long cpuLim = 0L;
        long memReq = 0L;
        long memLim = 0L;
        for (JsonNode container : podTemplateSpec.path("containers")) {
            String img = text(container, "image");
            if (!img.isEmpty()) {
                images.add(img);
            }
            JsonNode res = container.path("resources");
            cpuReq += parseCpuMillis(text(res.path("requests"), "cpu"));
            cpuLim += parseCpuMillis(text(res.path("limits"), "cpu"));
            memReq += parseMemoryBytes(text(res.path("requests"), "memory"));
            memLim += parseMemoryBytes(text(res.path("limits"), "memory"));
        }
        String primaryImage = images.isEmpty() ? "" : images.getFirst();
        String imageDigest = extractDigest(primaryImage);

        Set<String> cmRefs = new LinkedHashSet<>();
        for (JsonNode vol : podTemplateSpec.path("volumes")) {
            String cmName = text(vol.path("configMap"), "name");
            if (!cmName.isEmpty()) {
                cmRefs.add(cmName);
            }
        }
        for (JsonNode container : podTemplateSpec.path("containers")) {
            for (JsonNode envFrom : container.path("envFrom")) {
                String cmName = text(envFrom.path("configMapRef"), "name");
                if (!cmName.isEmpty()) {
                    cmRefs.add(cmName);
                }
            }
        }

        int replicas = 0;
        int readyReplicas = 0;
        int updatedReplicas = 0;
        int availableReplicas = 0;
        String schedule = null;
        Boolean suspended = null;
        Instant lastScheduleTime = null;
        Integer completions = null;
        Integer succeeded = null;
        Integer failed = null;
        boolean healthy = true;
        String statusReason = "HEALTHY";

        switch (kind) {
            case "Deployment", "StatefulSet" -> {
                replicas = spec.path("replicas").asInt(1);
                readyReplicas = status.path("readyReplicas").asInt(0);
                updatedReplicas = status.path("updatedReplicas").asInt(0);
                availableReplicas = status.path("availableReplicas").asInt(readyReplicas);
                if (replicas == 0) {
                    healthy = true;
                    statusReason = "SCALED_TO_ZERO";
                } else if (readyReplicas < replicas) {
                    healthy = false;
                    statusReason = findWorkloadConditionReason(status.path("conditions"), "NOT_READY");
                }
            }
            case "Job" -> {
                completions = spec.has("completions") ? spec.path("completions").asInt(1) : 1;
                succeeded = status.path("succeeded").asInt(0);
                failed = status.path("failed").asInt(0);
                int active = status.path("active").asInt(0);
                replicas = completions;
                readyReplicas = succeeded;
                if (failed > 0 && succeeded < completions) {
                    healthy = false;
                    statusReason = "JOB_FAILED";
                } else if (active > 0) {
                    statusReason = "RUNNING";
                } else {
                    statusReason = "COMPLETED";
                }
            }
            case "CronJob" -> {
                schedule = text(spec, "schedule");
                suspended = spec.path("suspend").asBoolean(false);
                lastScheduleTime = parseInstant(text(status, "lastScheduleTime"));
                replicas = Boolean.TRUE.equals(suspended) ? 0 : 1;
                readyReplicas = replicas;
                statusReason = Boolean.TRUE.equals(suspended) ? "SUSPENDED" : "SCHEDULED";
            }
            default -> {
            }
        }

        return K8sWorkloadSnapshot.builder()
                .namespace(namespace)
                .kind(kind)
                .name(name)
                .uid(uid)
                .appName(appName)
                .partOf(partOf)
                .release(release)
                .replicas(replicas)
                .readyReplicas(readyReplicas)
                .updatedReplicas(updatedReplicas)
                .availableReplicas(availableReplicas)
                .schedule(schedule)
                .suspended(suspended)
                .lastScheduleTime(lastScheduleTime)
                .completions(completions)
                .succeeded(succeeded)
                .failed(failed)
                .images(images)
                .primaryImage(primaryImage)
                .imageDigest(imageDigest)
                .cpuRequestMillis(cpuReq * Math.max(1, replicas))
                .cpuLimitMillis(cpuLim * Math.max(1, replicas))
                .memoryRequestBytes(memReq * Math.max(1, replicas))
                .memoryLimitBytes(memLim * Math.max(1, replicas))
                .configMapRefs(List.copyOf(cmRefs))
                .labels(labels)
                .restartedAt(restartedAt.isEmpty() ? null : restartedAt)
                .createdAt(createdAt)
                .healthy(healthy)
                .statusReason(statusReason)
                .build();
    }

    public static K8sPodSnapshot parsePod(JsonNode item, Map<String, JsonNode> replicaSetsByUid) {
        JsonNode meta = item.path("metadata");
        JsonNode spec = item.path("spec");
        JsonNode status = item.path("status");
        String namespace = text(meta, "namespace");
        String name = text(meta, "name");
        String uid = text(meta, "uid");
        Map<String, String> labels = stringMap(meta.path("labels"));
        String appName = deriveAppName(labels, name);

        String workloadKind = "";
        String workloadName = "";
        JsonNode owner = controllerOwner(meta.path("ownerReferences"));
        if (owner != null) {
            String ownerKind = text(owner, "kind");
            String ownerName = text(owner, "name");
            String ownerUid = text(owner, "uid");
            if ("ReplicaSet".equals(ownerKind)) {
                JsonNode rs = replicaSetsByUid.get(ownerUid);
                JsonNode rsOwner = rs == null ? null : controllerOwner(rs.path("metadata").path("ownerReferences"));
                if (rsOwner != null) {
                    workloadKind = text(rsOwner, "kind");
                    workloadName = text(rsOwner, "name");
                } else {
                    workloadKind = "Deployment";
                    workloadName = stripReplicaSetSuffix(ownerName);
                }
            } else {
                workloadKind = ownerKind;
                workloadName = ownerName;
            }
        }

        Map<String, Boolean> conditions = new LinkedHashMap<>();
        for (JsonNode cond : status.path("conditions")) {
            String type = text(cond, "type");
            if (!type.isEmpty()) {
                conditions.put(type, "True".equalsIgnoreCase(text(cond, "status")));
            }
        }
        boolean podReady = Boolean.TRUE.equals(conditions.get("Ready"));
        String phase = text(status, "phase");
        if (meta.hasNonNull("deletionTimestamp")) {
            phase = "Terminating";
        }

        List<K8sPodSnapshot.K8sContainerSnapshot> initContainers = parseContainers(
                spec.path("initContainers"), status.path("initContainerStatuses"));
        List<K8sPodSnapshot.K8sContainerSnapshot> containers = parseContainers(
                spec.path("containers"), status.path("containerStatuses"));

        int readyContainers = 0;
        int restarts = 0;
        String lastTermReason = null;
        Integer lastExitCode = null;
        for (K8sPodSnapshot.K8sContainerSnapshot c : containers) {
            if (c.isReady()) {
                readyContainers++;
            }
            restarts += c.getRestartCount();
            if (c.getLastTerminationReason() != null && lastTermReason == null) {
                lastTermReason = c.getLastTerminationReason();
                lastExitCode = c.getLastExitCode();
            } else if (!"Running".equals(c.getState()) && c.getReason() != null && !c.getReason().isEmpty() && lastTermReason == null) {
                lastTermReason = c.getReason();
            }
        }

        return K8sPodSnapshot.builder()
                .namespace(namespace)
                .name(name)
                .uid(uid)
                .workloadKind(workloadKind)
                .workloadName(workloadName)
                .appName(appName)
                .phase(phase.isEmpty() ? "Unknown" : phase)
                .ready(podReady)
                .readyContainers(readyContainers)
                .totalContainers(containers.size())
                .restartCount(restarts)
                .lastTerminationReason(lastTermReason)
                .lastExitCode(lastExitCode)
                .podIp(text(status, "podIP"))
                .nodeName(text(spec, "nodeName"))
                .qosClass(text(status, "qosClass"))
                .serviceAccountName(text(spec, "serviceAccountName"))
                .createdAt(parseInstant(text(meta, "creationTimestamp")))
                .startedAt(parseInstant(text(status, "startTime")))
                .labels(labels)
                .conditions(conditions)
                .initContainers(initContainers)
                .containers(containers)
                .build();
    }

    public static K8sServiceSnapshot parseService(JsonNode serviceNode,
                                                  List<JsonNode> endpointSlices,
                                                  Map<String, K8sPodSnapshot> podsByUid,
                                                  String defaultBizCode,
                                                  String defaultEnv) {
        JsonNode meta = serviceNode.path("metadata");
        JsonNode spec = serviceNode.path("spec");
        String namespace = text(meta, "namespace");
        String name = text(meta, "name");
        String uid = text(meta, "uid");
        Map<String, String> labels = stringMap(meta.path("labels"));
        Map<String, String> selector = stringMap(spec.path("selector"));

        String bizCode = labels.getOrDefault("stellar.io/biz", defaultBizCode);
        String env = labels.getOrDefault("stellar.io/env", defaultEnv);
        String appCode = deriveServiceAppCode(labels, selector, name);

        List<K8sServiceSnapshot.K8sServicePort> ports = new ArrayList<>();
        for (JsonNode p : spec.path("ports")) {
            ports.add(K8sServiceSnapshot.K8sServicePort.builder()
                    .name(text(p, "name"))
                    .protocol(textOrDefault(p, "protocol", "TCP"))
                    .appProtocol(text(p, "appProtocol"))
                    .port(p.path("port").asInt(0))
                    .targetPort(p.path("targetPort").asText(""))
                    .build());
        }

        List<K8sServiceSnapshot.K8sEndpointItem> endpoints = new ArrayList<>();
        for (JsonNode slice : endpointSlices) {
            String svcLabel = text(slice.path("metadata").path("labels"), "kubernetes.io/service-name");
            if (!name.equals(svcLabel)) {
                continue;
            }
            List<JsonNode> slicePorts = new ArrayList<>();
            slice.path("ports").forEach(slicePorts::add);
            if (slicePorts.isEmpty()) {
                slicePorts.add(null);
            }
            for (JsonNode ep : slice.path("endpoints")) {
                JsonNode conds = ep.path("conditions");
                boolean ready = conds.path("ready").asBoolean(true);
                boolean serving = conds.has("serving") ? conds.path("serving").asBoolean(ready) : ready;
                boolean terminating = conds.path("terminating").asBoolean(false);
                JsonNode ref = ep.path("targetRef");
                String podUid = text(ref, "uid");
                String podName = text(ref, "name");
                String ip = ep.path("addresses").isArray() && !ep.path("addresses").isEmpty()
                        ? ep.path("addresses").get(0).asText("")
                        : "";
                String nodeName = text(ep, "nodeName");
                if (nodeName.isEmpty() && !podUid.isEmpty() && podsByUid.containsKey(podUid)) {
                    nodeName = podsByUid.get(podUid).getNodeName();
                }
                for (JsonNode sp : slicePorts) {
                    int epPort = sp == null ? 0 : sp.path("port").asInt(0);
                    String epPortName = sp == null ? "" : text(sp, "name");
                    String epProto = sp == null ? "TCP" : textOrDefault(sp, "protocol", "TCP");
                    endpoints.add(K8sServiceSnapshot.K8sEndpointItem.builder()
                            .podName(podName.isEmpty() ? ip : podName)
                            .podUid(podUid)
                            .podIp(ip)
                            .nodeName(nodeName)
                            .port(epPort)
                            .portName(epPortName)
                            .protocol(epProto)
                            .ready(ready && !terminating)
                            .serving(serving)
                            .terminating(terminating)
                            .build());
                }
            }
        }
        endpoints.sort(Comparator.comparing(K8sServiceSnapshot.K8sEndpointItem::getPodName, Comparator.nullsLast(String::compareTo))
                .thenComparingInt(K8sServiceSnapshot.K8sEndpointItem::getPort));

        int readyEp = (int) endpoints.stream().filter(K8sServiceSnapshot.K8sEndpointItem::isReady).count();
        boolean selectorBased = !selector.isEmpty();
        boolean healthy = !selectorBased || readyEp > 0;

        return K8sServiceSnapshot.builder()
                .namespace(namespace)
                .name(name)
                .uid(uid)
                .bizCode(bizCode)
                .appCode(appCode)
                .env(env)
                .serviceType(textOrDefault(spec, "type", "ClusterIP"))
                .clusterIp(text(spec, "clusterIP"))
                .selector(selector)
                .labels(labels)
                .ports(ports)
                .endpoints(endpoints)
                .totalEndpoints(endpoints.size())
                .readyEndpoints(readyEp)
                .healthy(healthy)
                .createdAt(parseInstant(text(meta, "creationTimestamp")))
                .observedAt(Instant.now())
                .build();
    }

    public static K8sEventSnapshot parseEvent(JsonNode item) {
        JsonNode meta = item.path("metadata");
        JsonNode involved = item.path("involvedObject");
        Instant lastTs = parseInstant(text(item, "lastTimestamp"));
        if (lastTs == null) {
            lastTs = parseInstant(text(item, "eventTime"));
        }
        if (lastTs == null) {
            lastTs = parseInstant(text(meta, "creationTimestamp"));
        }
        Instant firstTs = parseInstant(text(item, "firstTimestamp"));
        if (firstTs == null) {
            firstTs = lastTs;
        }
        String source = text(item.path("source"), "component");
        if (source.isEmpty()) {
            source = text(item, "reportingComponent");
        }
        return K8sEventSnapshot.builder()
                .namespace(text(meta, "namespace"))
                .name(text(meta, "name"))
                .type(textOrDefault(item, "type", "Normal"))
                .reason(text(item, "reason"))
                .message(text(item, "message"))
                .involvedKind(text(involved, "kind"))
                .involvedName(text(involved, "name"))
                .count(Math.max(1, item.path("count").asInt(1)))
                .source(source)
                .firstTimestamp(firstTs)
                .lastTimestamp(lastTs)
                .build();
    }

    public static K8sConfigMapSnapshot parseConfigMap(JsonNode item, boolean includeData) {
        JsonNode meta = item.path("metadata");
        Map<String, String> dataMap = new LinkedHashMap<>();
        List<String> keys = new ArrayList<>();
        long bytes = 0L;
        JsonNode dataNode = item.path("data");
        if (dataNode.isObject()) {
            var fields = dataNode.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                String val = entry.getValue().asText("");
                keys.add(entry.getKey());
                bytes += val.getBytes(StandardCharsets.UTF_8).length;
                if (includeData) {
                    dataMap.put(entry.getKey(), val);
                }
            }
        }
        keys.sort(String::compareTo);
        return K8sConfigMapSnapshot.builder()
                .namespace(text(meta, "namespace"))
                .name(text(meta, "name"))
                .uid(text(meta, "uid"))
                .immutable(item.path("immutable").asBoolean(false))
                .dataKeys(keys)
                .dataSizeBytes(bytes)
                .labels(stringMap(meta.path("labels")))
                .data(includeData ? dataMap : null)
                .createdAt(parseInstant(text(meta, "creationTimestamp")))
                .build();
    }

    public static K8sWorkloadDetail.K8sReplicaSetSummary parseReplicaSetSummary(JsonNode rs) {
        JsonNode meta = rs.path("metadata");
        JsonNode spec = rs.path("spec");
        JsonNode status = rs.path("status");
        String revision = text(meta.path("annotations"), "deployment.kubernetes.io/revision");
        String primaryImage = "";
        JsonNode containers = spec.path("template").path("spec").path("containers");
        if (containers.isArray() && !containers.isEmpty()) {
            primaryImage = text(containers.get(0), "image");
        }
        return K8sWorkloadDetail.K8sReplicaSetSummary.builder()
                .name(text(meta, "name"))
                .revision(revision)
                .replicas(status.path("replicas").asInt(0))
                .readyReplicas(status.path("readyReplicas").asInt(0))
                .primaryImage(primaryImage)
                .createdAt(parseInstant(text(meta, "creationTimestamp")))
                .build();
    }

    private static List<K8sPodSnapshot.K8sContainerSnapshot> parseContainers(JsonNode specs, JsonNode statuses) {
        Map<String, JsonNode> statusByName = new LinkedHashMap<>();
        if (statuses.isArray()) {
            for (JsonNode st : statuses) {
                statusByName.put(text(st, "name"), st);
            }
        }
        List<K8sPodSnapshot.K8sContainerSnapshot> list = new ArrayList<>();
        if (!specs.isArray()) {
            return list;
        }
        for (JsonNode sp : specs) {
            String name = text(sp, "name");
            String image = text(sp, "image");
            JsonNode res = sp.path("resources");
            JsonNode st = statusByName.get(name);
            boolean ready = st != null && st.path("ready").asBoolean(false);
            int restarts = st == null ? 0 : st.path("restartCount").asInt(0);
            String state = "Pending";
            String reason = null;
            String message = null;
            Instant startedAt = null;
            if (st != null) {
                JsonNode stateNode = st.path("state");
                if (stateNode.has("running")) {
                    state = "Running";
                    startedAt = parseInstant(text(stateNode.path("running"), "startedAt"));
                } else if (stateNode.has("waiting")) {
                    state = "Waiting";
                    reason = text(stateNode.path("waiting"), "reason");
                    message = text(stateNode.path("waiting"), "message");
                } else if (stateNode.has("terminated")) {
                    state = "Terminated";
                    reason = text(stateNode.path("terminated"), "reason");
                    message = text(stateNode.path("terminated"), "message");
                    startedAt = parseInstant(text(stateNode.path("terminated"), "startedAt"));
                }
            }
            String lastTermReason = null;
            Integer lastExitCode = null;
            if (st != null && st.path("lastState").has("terminated")) {
                JsonNode term = st.path("lastState").path("terminated");
                String tr = text(term, "reason");
                lastTermReason = tr.isEmpty() ? "ExitCode:" + term.path("exitCode").asInt(0) : tr;
                lastExitCode = term.path("exitCode").asInt(0);
            }
            list.add(K8sPodSnapshot.K8sContainerSnapshot.builder()
                    .name(name)
                    .image(image)
                    .ready(ready)
                    .state(state)
                    .reason(reason)
                    .message(message)
                    .restartCount(restarts)
                    .lastTerminationReason(lastTermReason)
                    .lastExitCode(lastExitCode)
                    .cpuRequestMillis(parseCpuMillis(text(res.path("requests"), "cpu")))
                    .cpuLimitMillis(parseCpuMillis(text(res.path("limits"), "cpu")))
                    .memoryRequestBytes(parseMemoryBytes(text(res.path("requests"), "memory")))
                    .memoryLimitBytes(parseMemoryBytes(text(res.path("limits"), "memory")))
                    .startedAt(startedAt)
                    .build());
        }
        return list;
    }

    private static String deriveAppName(Map<String, String> labels, String fallbackName) {
        for (String key : List.of("app.kubernetes.io/name", "app", "cnpg.io/cluster")) {
            String val = labels.get(key);
            if (val != null && !val.isBlank()) {
                return val.trim();
            }
        }
        return deriveSystemPrefix(fallbackName);
    }

    private static String deriveServiceAppCode(Map<String, String> labels, Map<String, String> selector, String svcName) {
        for (Map<String, String> map : List.of(labels, selector)) {
            for (String key : List.of("stellar.io/app", "app.kubernetes.io/part-of", "app.kubernetes.io/name", "app", "cnpg.io/cluster")) {
                String val = map.get(key);
                if (val != null && !val.isBlank()) {
                    return normalizeAppCode(val.trim());
                }
            }
        }
        return normalizeAppCode(svcName);
    }

    private static String normalizeAppCode(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        for (String prefix : List.of("tianquan", "tianshu", "yuheng", "yaoguang", "tianji", "tianxuan", "portal", "mcp-access", "model-access", "pg", "redis", "rabbitmq")) {
            if (lower.startsWith(prefix)) {
                return prefix;
            }
        }
        return deriveSystemPrefix(raw);
    }

    private static String deriveSystemPrefix(String name) {
        if (name == null || name.isBlank()) {
            return "unknown";
        }
        int dash = name.indexOf('-');
        return dash > 0 ? name.substring(0, dash) : name;
    }

    private static String stripReplicaSetSuffix(String rsName) {
        if (rsName == null) {
            return "";
        }
        int lastDash = rsName.lastIndexOf('-');
        return lastDash > 0 ? rsName.substring(0, lastDash) : rsName;
    }

    private static String extractDigest(String image) {
        if (image == null) {
            return null;
        }
        int at = image.indexOf("@sha256:");
        return at >= 0 ? image.substring(at + 1) : null;
    }

    private static String findWorkloadConditionReason(JsonNode conditions, String fallback) {
        if (conditions.isArray()) {
            for (JsonNode c : conditions) {
                if ("Progressing".equals(text(c, "type")) && "False".equalsIgnoreCase(text(c, "status"))) {
                    String r = text(c, "reason");
                    if (!r.isEmpty()) {
                        return r;
                    }
                }
            }
        }
        return fallback;
    }

    public static JsonNode controllerOwner(JsonNode owners) {
        if (!owners.isArray()) {
            return null;
        }
        for (JsonNode owner : owners) {
            if (owner.path("controller").asBoolean(false)) {
                return owner;
            }
        }
        return owners.isEmpty() ? null : owners.get(0);
    }

    public static Map<String, String> stringMap(JsonNode node) {
        Map<String, String> map = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            var fields = node.fields();
            while (fields.hasNext()) {
                var e = fields.next();
                if (e.getValue().isValueNode()) {
                    map.put(e.getKey(), e.getValue().asText(""));
                }
            }
        }
        return map;
    }

    public static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static String text(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return "";
        }
        return node.path(field).asText("");
    }

    private static String textOrDefault(JsonNode node, String field, String fallback) {
        String val = text(node, field);
        return val.isEmpty() ? fallback : val;
    }
}
