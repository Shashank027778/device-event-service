package com.practical.deviceevents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.practical.deviceevents.domain.AuditLog;
import com.practical.deviceevents.domain.AuditLogRepository;
import com.practical.deviceevents.domain.DeviceRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Health probes, metrics access control and request-id correlation, over real HTTP.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // separate context from DeviceEventIntegrationTest, so use a separate in-memory database
        properties = "spring.datasource.url=jdbc:h2:mem:observability;DB_CLOSE_DELAY=-1")
@AutoConfigureObservability(tracing = false) // tests disable metric exporters (incl. Prometheus) by default
class ObservabilityIntegrationTest {

    private static final String TOKEN = "demo-token-123";
    private static final String ADMIN_TOKEN = "admin-token-456";
    private static final String VALID_PAYLOAD = """
            {"RecordType":"xxx","DeviceId":"357370040159770","EventDateTime":"2014-05-12T05:09:48Z",\
            "FieldA":68,"FieldB":"xxx","FieldC":123.45}""";
    private static final String UUID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @LocalServerPort
    private int port;

    @Autowired
    private DeviceRecordRepository records;

    @Autowired
    private AuditLogRepository auditLogs;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanDatabase() {
        records.deleteAll();
        auditLogs.deleteAll();
    }

    // ---- health / info -----------------------------------------------------------------------

    @Test
    void healthProbesArePublicAndUp() throws Exception {
        for (String path : List.of("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness")) {
            HttpResponse<String> response = send("GET", path, null, Map.of());
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(objectMapper.readTree(response.body()).get("status").asText()).as(path).isEqualTo("UP");
        }
    }

    @Test
    void healthDoesNotExposeDetails() throws Exception {
        JsonNode health = objectMapper.readTree(send("GET", "/actuator/health", null, Map.of()).body());

        assertThat(health.has("components")).isFalse();
        assertThat(health.has("details")).isFalse();
    }

    @Test
    void infoIsPublicAndShowsBuildVersion() throws Exception {
        HttpResponse<String> response = send("GET", "/actuator/info", null, Map.of());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(response.body()).at("/build/version").asText()).isEqualTo("1.0.0");
    }

    @Test
    void probesAreNotAudited() throws Exception {
        send("GET", "/actuator/health", null, Map.of());
        send("GET", "/actuator/info", null, Map.of());

        assertThat(auditLogs.count()).isZero();
    }

    // ---- metrics -----------------------------------------------------------------------------

    @Test
    void metricsEndpointsRequireAdminToken() throws Exception {
        for (String path : List.of("/actuator/metrics", "/actuator/prometheus", "/actuator")) {
            assertThat(send("GET", path, null, Map.of()).statusCode()).as(path + " no token").isEqualTo(401);
            assertThat(send("GET", path, TOKEN, Map.of()).statusCode()).as(path + " device token").isEqualTo(403);
            assertThat(send("GET", path, ADMIN_TOKEN, Map.of()).statusCode()).as(path + " admin").isEqualTo(200);
        }
    }

    @Test
    void storedEventsAreCountedPerRoute() throws Exception {
        send("POST", "/device", TOKEN, Map.of(), VALID_PAYLOAD);
        send("POST", "/device", TOKEN, Map.of(), VALID_PAYLOAD);

        HttpResponse<String> response = send("GET", "/actuator/metrics/device.events.stored?tag=route:device",
                ADMIN_TOKEN, Map.of());

        assertThat(response.statusCode()).isEqualTo(200);
        double count = objectMapper.readTree(response.body()).at("/measurements/0/value").asDouble();
        assertThat(count).isGreaterThanOrEqualTo(2.0); // counter is process-wide, other tests may add to it
    }

    @Test
    void prometheusExposesBusinessAndHttpMetrics() throws Exception {
        send("POST", "/echo", TOKEN, Map.of(), VALID_PAYLOAD);

        String body = send("GET", "/actuator/prometheus", ADMIN_TOKEN, Map.of()).body();

        assertThat(body).contains("device_events_stored_total{application=\"device-event-service\",route=\"echo\"}");
        assertThat(body).contains("http_server_requests_seconds_count");
    }

    // ---- request id --------------------------------------------------------------------------

    @Test
    void requestIdIsGeneratedAndMatchesAuditRow() throws Exception {
        HttpResponse<String> response = send("POST", "/device", TOKEN, Map.of(), VALID_PAYLOAD);

        String requestId = response.headers().firstValue("X-Request-Id").orElseThrow();
        assertThat(requestId).matches(UUID_PATTERN);
        assertThat(auditLogs.findAll()).extracting(AuditLog::getRequestId).containsExactly(requestId);
    }

    @Test
    void incomingRequestIdIsPropagatedToResponseErrorBodyAndAudit() throws Exception {
        HttpResponse<String> response = send("POST", "/unknown", TOKEN,
                Map.of("X-Request-Id", "gateway-abc-123"), VALID_PAYLOAD);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("X-Request-Id")).hasValue("gateway-abc-123");
        assertThat(objectMapper.readTree(response.body()).get("requestId").asText()).isEqualTo("gateway-abc-123");
        assertThat(auditLogs.findAll()).extracting(AuditLog::getRequestId).containsExactly("gateway-abc-123");
    }

    @Test
    void requestIdIsPresentOnFilterLevelErrors() throws Exception {
        HttpResponse<String> response = send("POST", "/echo", null, Map.of("X-Request-Id", "rid-401"),
                VALID_PAYLOAD);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(objectMapper.readTree(response.body()).get("requestId").asText()).isEqualTo("rid-401");
    }

    @Test
    void malformedIncomingRequestIdIsReplaced() throws Exception {
        HttpResponse<String> response = send("POST", "/device", TOKEN,
                Map.of("X-Request-Id", "bad id <script>"), VALID_PAYLOAD);

        assertThat(response.headers().firstValue("X-Request-Id")).hasValueSatisfying(
                id -> assertThat(id).matches(UUID_PATTERN));
    }

    // ---- helpers -----------------------------------------------------------------------------

    private HttpResponse<String> send(String method, String path, String token, Map<String, String> headers)
            throws Exception {
        return send(method, path, token, headers, null);
    }

    private HttpResponse<String> send(String method, String path, String token, Map<String, String> headers,
                                      String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        headers.forEach(builder::header);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
