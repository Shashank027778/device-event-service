package com.shashank.device;

import com.fasterxml.jackson.databind.JsonNode;
import com.shashank.device.domain.AuditLog;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;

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
class ObservabilityIntegrationTest extends AbstractIntegrationTest {

    private static final String UUID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    // ---- health / info -----------------------------------------------------------------------

    @Test
    void healthProbesArePublicAndUp() throws Exception {
        for (String path : List.of("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness")) {
            HttpResponse<String> response = get(path, null);
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(json(response).get("status").asText()).as(path).isEqualTo("UP");
        }
    }

    @Test
    void healthDoesNotExposeDetails() throws Exception {
        JsonNode health = json(get("/actuator/health", null));

        assertThat(health.has("components")).isFalse();
        assertThat(health.has("details")).isFalse();
    }

    @Test
    void infoIsPublicAndShowsBuildVersion() throws Exception {
        HttpResponse<String> response = get("/actuator/info", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response).at("/build/version").asText()).isEqualTo("1.0.0");
    }

    @Test
    void probesAreNotAudited() throws Exception {
        get("/actuator/health", null);
        get("/actuator/info", null);

        assertThat(auditLogs.count()).isZero();
    }

    // ---- metrics -----------------------------------------------------------------------------

    @Test
    void metricsEndpointsRequireAdminToken() throws Exception {
        for (String path : List.of("/actuator/metrics", "/actuator/prometheus", "/actuator")) {
            assertThat(get(path, null).statusCode()).as(path + " no token").isEqualTo(401);
            assertThat(get(path, TOKEN).statusCode()).as(path + " device token").isEqualTo(403);
            assertThat(get(path, ADMIN_TOKEN).statusCode()).as(path + " admin").isEqualTo(200);
        }
    }

    @Test
    void storedEventsAreCountedPerRoute() throws Exception {
        post("/device", VALID_PAYLOAD, TOKEN);
        post("/device", VALID_PAYLOAD, TOKEN);

        HttpResponse<String> response = get("/actuator/metrics/device.events.stored?tag=route:device", ADMIN_TOKEN);

        assertThat(response.statusCode()).isEqualTo(200);
        double count = json(response).at("/measurements/0/value").asDouble();
        assertThat(count).isGreaterThanOrEqualTo(2.0); // counter is process-wide, other tests may add to it
    }

    @Test
    void prometheusExposesBusinessAndHttpMetrics() throws Exception {
        post("/echo", VALID_PAYLOAD, TOKEN);

        String body = get("/actuator/prometheus", ADMIN_TOKEN).body();

        assertThat(body).contains("device_events_stored_total{application=\"device-event-service\",route=\"echo\"}");
        assertThat(body).contains("http_server_requests_seconds_count");
    }

    // ---- request id --------------------------------------------------------------------------

    @Test
    void requestIdIsGeneratedAndMatchesAuditRow() throws Exception {
        HttpResponse<String> response = post("/device", VALID_PAYLOAD, TOKEN);

        String requestId = response.headers().firstValue("X-Request-Id").orElseThrow();
        assertThat(requestId).matches(UUID_PATTERN);
        assertThat(auditLogs.findAll()).extracting(AuditLog::getRequestId).containsExactly(requestId);
    }

    @Test
    void incomingRequestIdIsPropagatedToResponseErrorBodyAndAudit() throws Exception {
        HttpResponse<String> response = post("/unknown", VALID_PAYLOAD, TOKEN,
                Map.of("X-Request-Id", "gateway-abc-123"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("X-Request-Id")).hasValue("gateway-abc-123");
        assertThat(json(response).get("requestId").asText()).isEqualTo("gateway-abc-123");
        assertThat(auditLogs.findAll()).extracting(AuditLog::getRequestId).containsExactly("gateway-abc-123");
    }

    @Test
    void requestIdIsPresentOnFilterLevelErrors() throws Exception {
        HttpResponse<String> response = post("/echo", VALID_PAYLOAD, null, Map.of("X-Request-Id", "rid-401"));

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(json(response).get("requestId").asText()).isEqualTo("rid-401");
    }

    @Test
    void malformedIncomingRequestIdIsReplaced() throws Exception {
        HttpResponse<String> response = post("/device", VALID_PAYLOAD, TOKEN,
                Map.of("X-Request-Id", "bad id <script>"));

        assertThat(response.headers().firstValue("X-Request-Id")).hasValueSatisfying(
                id -> assertThat(id).matches(UUID_PATTERN));
    }
}
