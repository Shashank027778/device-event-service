package com.shashank.device;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shashank.device.domain.AuditLogRepository;
import com.shashank.device.domain.DeviceRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

/**
 * Shared setup for the end-to-end tests: the app runs on a random port (embedded Tomcat, filters,
 * controllers, H2) and is called over real HTTP. The database is emptied before every test.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class AbstractIntegrationTest {

    /** Demo tokens from application-dev.yml (dev is the default profile). */
    protected static final String TOKEN = "demo-token-123";
    protected static final String ADMIN_TOKEN = "admin-token-456";

    /** The sample payload from the requirement. */
    protected static final String VALID_PAYLOAD = """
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
    protected DeviceRecordRepository records;

    @Autowired
    protected AuditLogRepository auditLogs;

    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeEach
    void cleanDatabase() {
        records.deleteAll();
        auditLogs.deleteAll();
    }

    protected HttpResponse<String> get(String path, String token) throws IOException, InterruptedException {
        return send(request(path, token).GET());
    }

    protected HttpResponse<String> post(String path, String body, String token)
            throws IOException, InterruptedException {
        return post(path, body, token, Map.of());
    }

    protected HttpResponse<String> post(String path, String body, String token, Map<String, String> headers)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = request(path, token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        headers.forEach(builder::header);
        return send(builder);
    }

    /** Request builder for the given path, with the bearer token if one is given (null = no token). */
    protected HttpRequest.Builder request(String path, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    protected HttpResponse<String> send(HttpRequest.Builder builder) throws IOException, InterruptedException {
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    protected JsonNode json(HttpResponse<String> response) throws IOException {
        return objectMapper.readTree(response.body());
    }
}
