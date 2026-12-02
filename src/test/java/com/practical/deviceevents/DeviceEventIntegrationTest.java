package com.practical.deviceevents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.practical.deviceevents.domain.AuditLog;
import com.practical.deviceevents.domain.AuditLogRepository;
import com.practical.deviceevents.domain.DeviceRecord;
import com.practical.deviceevents.domain.DeviceRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end tests over real HTTP: embedded Tomcat + filters + controller + H2.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DeviceEventIntegrationTest {

    private static final String TOKEN = "demo-token-123";
    private static final String ADMIN_TOKEN = "admin-token-456";

    private static final String VALID_PAYLOAD = """
            {
                "RecordType": "xxx",
                "DeviceId": "357370040159770",
                "EventDateTime": "2014-05-12T05:09:48Z",
                "FieldA": 68,
                "FieldB": "xxx",
                "FieldC": 123.45
            }""";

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

    // ---- routing ---------------------------------------------------------------------------

    @Test
    void nocontentReturns204AndStoresRecord() throws Exception {
        HttpResponse<String> response = post("/nocontent", VALID_PAYLOAD, TOKEN);

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();

        List<DeviceRecord> stored = records.findAll();
        assertThat(stored).hasSize(1);
        DeviceRecord record = stored.get(0);
        assertThat(record.getRecordType()).isEqualTo("xxx");
        assertThat(record.getDeviceId()).isEqualTo("357370040159770");
        assertThat(record.getEventDateTime()).isEqualTo(Instant.parse("2014-05-12T05:09:48Z"));
        assertThat(record.getFieldA()).isEqualTo(68);
        assertThat(record.getFieldB()).isEqualTo("xxx");
        assertThat(record.getFieldC()).isEqualByComparingTo(new BigDecimal("123.45"));
        assertThat(record.getRawPayload()).isEqualTo(VALID_PAYLOAD);
        assertThat(record.getRequestPath()).isEqualTo("/nocontent");
    }

    @Test
    void anyUrlEndingInNocontentReturns204() throws Exception {
        HttpResponse<String> response = post("/some/nested/path/nocontent", VALID_PAYLOAD, TOKEN);

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(records.count()).isEqualTo(1);
    }

    @Test
    void echoReturns200AndOriginalPayload() throws Exception {
        HttpResponse<String> response = post("/echo", VALID_PAYLOAD, TOKEN);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(VALID_PAYLOAD);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                ct -> assertThat(ct).startsWith("application/json"));
        assertThat(records.count()).isEqualTo(1);
    }

    @Test
    void deviceReturns200AndOnlyDeviceId() throws Exception {
        HttpResponse<String> response = post("/device", VALID_PAYLOAD, TOKEN);

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode json = objectMapper.readTree(response.body());
        assertThat(json.size()).isEqualTo(1);
        assertThat(json.get("DeviceId").asText()).isEqualTo("357370040159770");
        assertThat(records.count()).isEqualTo(1);
    }

    @Test
    void unknownUrlReturns400AndStoresNothing() throws Exception {
        HttpResponse<String> response = post("/something-else", VALID_PAYLOAD, TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Unsupported path: /something-else");
        assertThat(records.count()).isZero();
    }

    @Test
    void echoSubPathIsNotEcho() throws Exception {
        assertThat(post("/echo/extra", VALID_PAYLOAD, TOKEN).statusCode()).isEqualTo(400);
        assertThat(post("/api/device", VALID_PAYLOAD, TOKEN).statusCode()).isEqualTo(400);
    }

    // ---- authorization -----------------------------------------------------------------------

    @Test
    void missingTokenReturns401() throws Exception {
        HttpResponse<String> response = post("/echo", VALID_PAYLOAD, null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
        assertThat(response.body()).contains("Missing bearer token");
        assertThat(records.count()).isZero();
    }

    @Test
    void invalidTokenReturns401() throws Exception {
        HttpResponse<String> response = post("/echo", VALID_PAYLOAD, "wrong-token");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("Invalid token");
        assertThat(records.count()).isZero();
    }

    // ---- validation --------------------------------------------------------------------------

    @Test
    void missingMandatoryFieldsReturn400WithDetails() throws Exception {
        String payload = """
                {"RecordType": "xxx", "EventDateTime": "2014-05-12T05:09:48Z", "FieldA": 68, "FieldC": 123.45}""";

        HttpResponse<String> response = post("/echo", payload, TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        JsonNode details = objectMapper.readTree(response.body()).get("details");
        assertThat(details).extracting(JsonNode::asText)
                .containsExactly("DeviceId is mandatory", "FieldB is mandatory");
        assertThat(records.count()).isZero();
    }

    @Test
    void blankMandatoryFieldReturns400() throws Exception {
        String payload = VALID_PAYLOAD.replace("\"357370040159770\"", "\"   \"");

        HttpResponse<String> response = post("/device", payload, TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("DeviceId is mandatory");
    }

    @Test
    void wrongFieldTypeReturns400() throws Exception {
        String payload = VALID_PAYLOAD.replace("68", "\"not-a-number\"");

        HttpResponse<String> response = post("/device", payload, TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("FieldA has an invalid type or format");
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        HttpResponse<String> response = post("/echo", "{\"RecordType\": ", TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Malformed JSON payload");
    }

    @Test
    void emptyBodyReturns400() throws Exception {
        HttpResponse<String> response = post("/echo", "", TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Request body is required");
    }

    @Test
    void nonJsonContentTypeReturns415() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/echo"))
                .header("Authorization", "Bearer " + TOKEN)
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString(VALID_PAYLOAD))
                .build();

        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(415);
    }

    // ---- auditing ----------------------------------------------------------------------------

    @Test
    void successfulRequestIsAudited() throws Exception {
        post("/device", VALID_PAYLOAD, TOKEN);

        List<AuditLog> audit = auditLogs.findAll();
        assertThat(audit).hasSize(1);
        AuditLog entry = audit.get(0);
        assertThat(entry.getMethod()).isEqualTo("POST");
        assertThat(entry.getPath()).isEqualTo("/device");
        assertThat(entry.getClientId()).isEqualTo("demo-client");
        assertThat(entry.getStatusCode()).isEqualTo(200);
        assertThat(entry.getRequestBody()).isEqualTo(VALID_PAYLOAD);
        assertThat(entry.getRemoteAddress()).isNotBlank();
        assertThat(entry.getDurationMs()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void rejectedRequestsAreAuditedToo() throws Exception {
        post("/echo", VALID_PAYLOAD, "wrong-token");
        post("/unknown", VALID_PAYLOAD, TOKEN);

        List<AuditLog> audit = auditLogs.findAll();
        assertThat(audit).extracting(AuditLog::getPath, AuditLog::getStatusCode, AuditLog::getClientId)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("/echo", 401, null),
                        org.assertj.core.groups.Tuple.tuple("/unknown", 400, "demo-client"));
        assertThat(audit).allSatisfy(a -> assertThat(a.getRequestBody()).isEqualTo(VALID_PAYLOAD));
    }

    // ---- payload size limit (64KB) -----------------------------------------------------------

    private static final String OVERSIZED_PAYLOAD =
            VALID_PAYLOAD.replace("\"FieldB\": \"xxx\"", "\"FieldB\": \"" + "x".repeat(70_000) + "\"");

    @Test
    void oversizedPayloadWithContentLengthReturns413() throws Exception {
        HttpResponse<String> response = post("/echo", OVERSIZED_PAYLOAD, TOKEN);

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.body()).contains("Payload exceeds the maximum size of 65536 bytes");
        assertThat(records.count()).isZero();
        assertOnlyAuditEntryIs413();
    }

    @Test
    void oversizedChunkedPayloadReturns413() throws Exception {
        byte[] bytes = OVERSIZED_PAYLOAD.getBytes(StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(uri("/echo"))
                .header("Authorization", "Bearer " + TOKEN)
                .header("Content-Type", "application/json")
                // ofInputStream has unknown length -> sent with Transfer-Encoding: chunked, no Content-Length
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(bytes)))
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(records.count()).isZero();
        assertOnlyAuditEntryIs413();
    }

    @Test
    void payloadJustUnderLimitIsAccepted() throws Exception {
        // unknown properties are ignored, so an extra field pads the body without breaking validation
        String padded = VALID_PAYLOAD.replace("\"FieldB\": \"xxx\"",
                "\"FieldB\": \"xxx\", \"Padding\": \"" + "x".repeat(60_000) + "\"");

        assertThat(post("/nocontent", padded, TOKEN).statusCode()).isEqualTo(204);
    }

    @Test
    void textFieldLongerThanColumnReturns400NotServerError() throws Exception {
        String payload = VALID_PAYLOAD.replace("\"FieldB\": \"xxx\"", "\"FieldB\": \"" + "x".repeat(256) + "\"");

        HttpResponse<String> response = post("/device", payload, TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("FieldB must be at most 255 characters");
    }

    private void assertOnlyAuditEntryIs413() {
        List<AuditLog> audit = auditLogs.findAll();
        assertThat(audit).hasSize(1);
        assertThat(audit.get(0).getStatusCode()).isEqualTo(413);
        assertThat(audit.get(0).getClientId()).isNull();     // rejected before authentication
        assertThat(audit.get(0).getRequestBody()).isNull();  // partial body not kept
    }

    // ---- admin endpoints ---------------------------------------------------------------------

    @Test
    void nonAdminClientGets403OnAdminEndpoints() throws Exception {
        for (String path : List.of("/admin/records", "/admin/audit")) {
            HttpResponse<String> response = get(path, TOKEN);
            assertThat(response.statusCode()).as(path).isEqualTo(403);
            assertThat(response.body()).contains("Admin access required");
        }
        assertThat(auditLogs.findAll()).extracting(AuditLog::getStatusCode, AuditLog::getClientId)
                .containsOnly(org.assertj.core.groups.Tuple.tuple(403, "demo-client"));
    }

    @Test
    void adminEndpointsRequireToken() throws Exception {
        assertThat(get("/admin/records", null).statusCode()).isEqualTo(401);
    }

    @Test
    void adminCanPageRecordsNewestFirstWithoutRawPayload() throws Exception {
        post("/nocontent", VALID_PAYLOAD, TOKEN);
        post("/echo", VALID_PAYLOAD, TOKEN);
        post("/device", VALID_PAYLOAD, TOKEN);

        HttpResponse<String> response = get("/admin/records?page=0&size=2", ADMIN_TOKEN);

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode page = objectMapper.readTree(response.body());
        assertThat(page.get("totalElements").asLong()).isEqualTo(3);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(page.get("size").asInt()).isEqualTo(2);
        JsonNode content = page.get("content");
        assertThat(content).hasSize(2);
        assertThat(content.get(0).get("requestPath").asText()).isEqualTo("/device");
        assertThat(content.get(1).get("requestPath").asText()).isEqualTo("/echo");
        assertThat(content.get(0).has("rawPayload")).isFalse();
        assertThat(content.get(0).get("deviceId").asText()).isEqualTo("357370040159770");
    }

    @Test
    void adminCanReadAuditTrail() throws Exception {
        post("/device", VALID_PAYLOAD, TOKEN);

        HttpResponse<String> response = get("/admin/audit", ADMIN_TOKEN);

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode first = objectMapper.readTree(response.body()).get("content").get(0);
        assertThat(first.get("path").asText()).isEqualTo("/device");
        assertThat(first.get("statusCode").asInt()).isEqualTo(200);
        assertThat(first.get("clientId").asText()).isEqualTo("demo-client");
    }

    @Test
    void pageSizeIsCappedAt100() throws Exception {
        HttpResponse<String> response = get("/admin/audit?size=1000&page=-5", ADMIN_TOKEN);

        JsonNode page = objectMapper.readTree(response.body());
        assertThat(page.get("size").asInt()).isEqualTo(100);
        assertThat(page.get("page").asInt()).isZero();
    }

    @Test
    void nonNumericPageParameterReturns400() throws Exception {
        HttpResponse<String> response = get("/admin/records?page=abc", ADMIN_TOKEN);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Invalid value for parameter 'page'");
    }

    // ---- helpers -----------------------------------------------------------------------------

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
