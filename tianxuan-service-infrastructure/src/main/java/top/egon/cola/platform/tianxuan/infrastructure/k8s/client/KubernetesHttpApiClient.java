package top.egon.cola.platform.tianxuan.infrastructure.k8s.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.infrastructure.k8s.config.TianxuanK8sProperties;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight, bounded Kubernetes HTTPS REST client using projected ServiceAccount credentials
 * and short-TTL in-memory caching. Secrets endpoints are strictly prohibited.
 */
@Slf4j
public class KubernetesHttpApiClient {

    private static final String DEFAULT_SA_CA = "/var/run/secrets/kubernetes.io/serviceaccount/ca.crt";
    private static final String DEFAULT_SA_TOKEN = "/var/run/secrets/kubernetes.io/serviceaccount/token";

    private final TianxuanK8sProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final ConcurrentHashMap<String, CachedEntry> listCache = new ConcurrentHashMap<>();

    public KubernetesHttpApiClient(TianxuanK8sProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = buildHttpClient(properties);
    }

    public boolean isCredentialAvailable() {
        return properties.isEnabled() && resolveReadablePath(properties.getTokenFile(), DEFAULT_SA_TOKEN) != null;
    }

    public void invalidateNamespaceCache(String namespace) {
        String prefix = namespace + "::";
        listCache.keySet().removeIf(key -> key.startsWith(prefix));
    }

    public JsonNode getCachedList(String namespace, String apiPath) {
        if (apiPath.contains("/secrets")) {
            throw new OrganizationApplicationException(OrganizationFailureType.FORBIDDEN,
                    "K8S_SECRETS_FORBIDDEN", "Secrets access is prohibited in Tianxuan K8s Console");
        }
        String cacheKey = namespace + "::" + apiPath;
        long now = System.currentTimeMillis();
        CachedEntry existing = listCache.get(cacheKey);
        if (existing != null && existing.expiresAtMs > now) {
            return existing.payload;
        }
        JsonNode fresh = sendJson("GET", apiPath, null, null);
        long ttlMs = Math.max(500L, properties.getCacheTtl().toMillis());
        if (listCache.size() > 256) {
            listCache.clear();
        }
        listCache.put(cacheKey, new CachedEntry(fresh, now + ttlMs));
        return fresh;
    }

    public JsonNode getResource(String apiPath) {
        if (apiPath.contains("/secrets")) {
            throw new OrganizationApplicationException(OrganizationFailureType.FORBIDDEN,
                    "K8S_SECRETS_FORBIDDEN", "Secrets access is prohibited in Tianxuan K8s Console");
        }
        return sendJson("GET", apiPath, null, null);
    }

    public LogPayload getPodLog(String namespace,
                                String podName,
                                String containerName,
                                int tailLines,
                                Integer sinceSeconds,
                                boolean timestamps) {
        int boundedLines = Math.min(Math.max(10, tailLines), properties.getMaxTailLines());
        int maxBytes = Math.max(16_384, properties.getMaxLogBytes());
        StringBuilder path = new StringBuilder("/api/v1/namespaces/")
                .append(encodeSegment(namespace))
                .append("/pods/")
                .append(encodeSegment(podName))
                .append("/log?tailLines=")
                .append(boundedLines)
                .append("&limitBytes=")
                .append(maxBytes)
                .append("&timestamps=")
                .append(timestamps);
        if (containerName != null && !containerName.isBlank()) {
            path.append("&container=").append(encodeQuery(containerName.trim()));
        }
        if (sinceSeconds != null && sinceSeconds > 0) {
            path.append("&sinceSeconds=").append(sinceSeconds);
        }

        String token = readBearerToken();
        URI uri = URI.create(baseUrl() + path);
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(timeout())
                .header("Authorization", "Bearer " + token)
                .header("Accept", "text/plain, application/json")
                .GET()
                .build();
        try {
            HttpResponse<InputStream> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
            byte[] raw;
            try (InputStream in = resp.body()) {
                raw = in.readNBytes(maxBytes + 1);
            }
            boolean truncated = raw.length > maxBytes;
            String text = new String(raw, 0, Math.min(raw.length, maxBytes), StandardCharsets.UTF_8);
            if (resp.statusCode() == 404) {
                throw new OrganizationApplicationException(OrganizationFailureType.NOT_FOUND,
                        "K8S_POD_NOT_FOUND", "Pod or container not found: " + podName);
            }
            if (resp.statusCode() == 400) {
                return new LogPayload(boundedLines, false, "[容器尚未就绪或暂无标准输出日志] " + extractK8sMessage(text));
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw mapHttpFailure(resp.statusCode(), path.toString(), text);
            }
            return new LogPayload(boundedLines, truncated, text);
        } catch (OrganizationApplicationException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                    "K8S_API_INTERRUPTED", "Kubernetes log request interrupted");
        } catch (IOException ex) {
            throw new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                    "K8S_API_IO_ERROR", "Failed to read Pod logs from Kubernetes API: " + ex.getMessage());
        }
    }

    public JsonNode patchWorkloadRestart(String namespace, String resourcePlural, String name, Instant restartedAt) {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode annotations = root.putObject("spec")
                .putObject("template")
                .putObject("metadata")
                .putObject("annotations");
        annotations.put("kubectl.kubernetes.io/restartedAt", restartedAt.toString());
        String apiPath = "/apis/apps/v1/namespaces/" + encodeSegment(namespace)
                + "/" + encodeSegment(resourcePlural) + "/" + encodeSegment(name);
        JsonNode result = sendJson("PATCH", apiPath, "application/strategic-merge-patch+json", root.toString());
        invalidateNamespaceCache(namespace);
        return result;
    }

    public JsonNode createJobFromCronJob(String namespace, String cronJobName, String manualJobName) {
        String cronPath = "/apis/batch/v1/namespaces/" + encodeSegment(namespace) + "/cronjobs/" + encodeSegment(cronJobName);
        JsonNode cronJob = getResource(cronPath);
        JsonNode jobTemplate = cronJob.path("spec").path("jobTemplate");
        if (!jobTemplate.isObject() || !jobTemplate.path("spec").isObject()) {
            throw new OrganizationApplicationException(OrganizationFailureType.VALIDATION,
                    "K8S_CRONJOB_TEMPLATE_INVALID", "CronJob has no valid spec.jobTemplate: " + cronJobName);
        }
        ObjectNode jobManifest = objectMapper.createObjectNode();
        jobManifest.put("apiVersion", "batch/v1");
        jobManifest.put("kind", "Job");
        ObjectNode meta = jobManifest.putObject("metadata");
        meta.put("name", manualJobName);
        meta.put("namespace", namespace);

        ObjectNode labels = meta.putObject("labels");
        Map<String, String> tplLabels = KubernetesResourceParser.stringMap(jobTemplate.path("metadata").path("labels"));
        tplLabels.forEach(labels::put);
        labels.put("stellar.io/triggered-by", "tianxuan-console");

        ObjectNode annotations = meta.putObject("annotations");
        annotations.put("cronjob.kubernetes.io/instantiate", "manual");

        String cronUid = KubernetesResourceParser.text(cronJob.path("metadata"), "uid");
        if (!cronUid.isEmpty()) {
            ObjectNode owner = meta.putArray("ownerReferences").addObject();
            owner.put("apiVersion", "batch/v1");
            owner.put("kind", "CronJob");
            owner.put("name", cronJobName);
            owner.put("uid", cronUid);
            owner.put("controller", true);
            owner.put("blockOwnerDeletion", true);
        }

        jobManifest.set("spec", jobTemplate.path("spec").deepCopy());
        String jobsPath = "/apis/batch/v1/namespaces/" + encodeSegment(namespace) + "/jobs";
        JsonNode created = sendJson("POST", jobsPath, "application/json", jobManifest.toString());
        invalidateNamespaceCache(namespace);
        return created;
    }

    protected JsonNode sendJson(String method, String apiPath, String contentType, String body) {
        String token = readBearerToken();
        URI uri = URI.create(baseUrl() + apiPath);
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(timeout())
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json");
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        if ("GET".equals(method)) {
            builder.GET();
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofString(body == null ? "" : body, StandardCharsets.UTF_8));
        }
        try {
            HttpResponse<String> resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = resp.statusCode();
            if (status < 200 || status >= 300) {
                throw mapHttpFailure(status, apiPath, resp.body());
            }
            return objectMapper.readTree(resp.body());
        } catch (OrganizationApplicationException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                    "K8S_API_INTERRUPTED", "Kubernetes API call interrupted");
        } catch (IOException ex) {
            throw new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                    "K8S_API_UNREACHABLE", "Kubernetes API unreachable: " + ex.getMessage());
        }
    }

    private OrganizationApplicationException mapHttpFailure(int status, String apiPath, String body) {
        String detail = extractK8sMessage(body);
        if (status == 404) {
            return new OrganizationApplicationException(OrganizationFailureType.NOT_FOUND,
                    "K8S_RESOURCE_NOT_FOUND", "Kubernetes resource not found: " + apiPath);
        }
        if (status == 401 || status == 403) {
            log.warn("Kubernetes API RBAC/auth denied status={} path={} detail={}", status, apiPath, detail);
            return new OrganizationApplicationException(OrganizationFailureType.FORBIDDEN,
                    "K8S_RBAC_DENIED", "Kubernetes RBAC denied (" + status + "): " + detail);
        }
        if (status == 409) {
            return new OrganizationApplicationException(OrganizationFailureType.CONFLICT,
                    "K8S_RESOURCE_CONFLICT", "Kubernetes resource conflict: " + detail);
        }
        if (status == 400 || status == 422) {
            return new OrganizationApplicationException(OrganizationFailureType.VALIDATION,
                    "K8S_INVALID_SPEC", "Kubernetes rejected specification: " + detail);
        }
        return new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                "K8S_API_ERROR", "Kubernetes API returned HTTP " + status + ": " + detail);
    }

    private String extractK8sMessage(String body) {
        if (body == null || body.isBlank()) {
            return "empty payload";
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            String msg = KubernetesResourceParser.text(node, "message");
            if (!msg.isEmpty()) {
                return msg;
            }
        } catch (IOException ignored) {
        }
        return body.length() > 240 ? body.substring(0, 240) + "..." : body;
    }

    private String readBearerToken() {
        Path path = resolveReadablePath(properties.getTokenFile(), DEFAULT_SA_TOKEN);
        if (path == null) {
            throw new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                    "K8S_TOKEN_UNAVAILABLE", "Kubernetes ServiceAccount token is not mounted in current environment");
        }
        try {
            String token = Files.readString(path, StandardCharsets.UTF_8).trim();
            if (token.isEmpty()) {
                throw new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                        "K8S_TOKEN_EMPTY", "Kubernetes ServiceAccount token file is empty");
            }
            return token;
        } catch (IOException ex) {
            throw new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                    "K8S_TOKEN_READ_ERROR", "Failed to read Kubernetes token: " + ex.getMessage());
        }
    }

    private String baseUrl() {
        String raw = properties.getApiServer();
        if (raw == null || raw.isBlank()) {
            return "https://kubernetes.default.svc";
        }
        return raw.replaceAll("/+$", "");
    }

    private Duration timeout() {
        Duration t = properties.getRequestTimeout();
        return t == null || t.isNegative() || t.isZero() ? Duration.ofSeconds(5) : t;
    }

    private static HttpClient buildHttpClient(TianxuanK8sProperties properties) {
        Duration connectTimeout = properties.getRequestTimeout() == null ? Duration.ofSeconds(5) : properties.getRequestTimeout();
        HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(connectTimeout);
        Path caPath = resolveReadablePath(properties.getCaFile(), DEFAULT_SA_CA);
        if (caPath != null) {
            try {
                byte[] pem = Files.readAllBytes(caPath);
                CertificateFactory cf = CertificateFactory.getInstance("X.509");
                Collection<? extends Certificate> certs = cf.generateCertificates(new ByteArrayInputStream(pem));
                KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
                ks.load(null, null);
                int idx = 0;
                for (Certificate cert : certs) {
                    ks.setCertificateEntry("k8s-ca-" + (idx++), cert);
                }
                TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                tmf.init(ks);
                SSLContext sslContext = SSLContext.getInstance("TLS");
                sslContext.init(null, tmf.getTrustManagers(), null);
                builder.sslContext(sslContext);
            } catch (Exception ex) {
                log.warn("加载 Kubernetes CA 证书失败 path={} cause={}", caPath, ex.getMessage());
            }
        }
        return builder.build();
    }

    private static Path resolveReadablePath(String configured, String fallback) {
        if (configured != null && !configured.isBlank()) {
            Path p = Path.of(configured.trim());
            if (Files.isReadable(p)) {
                return p;
            }
        }
        if (fallback != null && !fallback.isBlank()) {
            Path f = Path.of(fallback);
            if (Files.isReadable(f)) {
                return f;
            }
        }
        return null;
    }

    public static String encodeSegment(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String encodeQuery(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    public record LogPayload(int tailLines, boolean truncated, String content) {
    }

    private record CachedEntry(JsonNode payload, long expiresAtMs) {
    }
}
