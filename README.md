# device-event-service

A Spring Boot 3.5 backend (Java 17) that receives device event JSON over HTTP POST. It
validates mandatory fields, checks a bearer token, stores the event in a database and
audits every request.

## Run

```bash
mvn test                     # 40 tests (integration tests over real HTTP on a random port)
mvn spring-boot:run          # starts on http://localhost:8080 with demo tokens
./demo.sh                    # curl demo (Git Bash / Linux / macOS)
```

Docker (uses the `prod` profile, so you must supply real tokens):

```bash
docker build -t device-event-service .
docker run -p 8080:8080 -e DEMO_API_TOKEN=... -e ADMIN_API_TOKEN=... device-event-service
```

CI (`.github/workflows/ci.yml`) runs `mvn verify` and builds the Docker image on every push and pull request.

| Client         | Token (demo default) | Env override      | Can call                 |
|----------------|----------------------|-------------------|--------------------------|
| `demo-client`  | `demo-token-123`     | `DEMO_API_TOKEN`  | POST endpoints           |
| `admin-client` | `admin-token-456`    | `ADMIN_API_TOKEN` | POST + `/admin/**`       |

## Behaviour

| Request                                  | Response                              |
|------------------------------------------|---------------------------------------|
| POST, URL ends in `/nocontent`           | 204 No Content                        |
| POST `/echo`                             | 200 + original payload, byte-for-byte |
| POST `/device`                           | 200 + `{"DeviceId": "..."}`           |
| POST any other URL                       | 400 `Unsupported path`                |
| Missing or invalid token                 | 401 + `WWW-Authenticate: Bearer`      |
| Missing/blank field, wrong type, bad JSON| 400 + list of errors in `details`     |
| Body larger than 64KB                    | 413 (body is not buffered)            |
| Content-Type not `application/json`      | 415                                   |
| `/admin/**` with a non-admin token       | 403                                   |

Requests are processed in this order: **audit (wraps everything) → size limit →
token check (+ admin check for `/admin/**`) → JSON parse and validation → route check
→ store → respond.** The database stores only valid, authorized requests to a supported
URL. The audit log records every request.

All six payload fields (`RecordType`, `DeviceId`, `EventDateTime`, `FieldA`, `FieldB`, `FieldC`)
are mandatory. Text fields are limited to 255 characters. `EventDateTime` must be ISO-8601 UTC
(e.g. `2014-05-12T05:09:48Z`).

### Request size limit

The body is read up to `app.max-payload-size` (default 64KB) **before** the token is checked.
This ordering lets rejected requests be audited too. Because the read is bounded, an
unauthenticated client can't exhaust memory with a huge body. If `Content-Length` is over
the limit, the request is rejected without reading anything. If the body is chunked (no
length), reading stops at limit + 1 byte. In both cases the response is 413, and the audit row
keeps the status but not the partial body.

### Example

```bash
curl -i -X POST http://localhost:8080/device \
  -H "Authorization: Bearer demo-token-123" \
  -H "Content-Type: application/json" \
  -d '{"RecordType":"xxx","DeviceId":"357370040159770","EventDateTime":"2014-05-12T05:09:48Z","FieldA":68,"FieldB":"xxx","FieldC":123.45}'
```

### Admin endpoints (admin token only)

`GET /admin/records` (stored events) and `GET /admin/audit` (audit trail) return paged results,
newest first:

```
GET /admin/records?page=0&size=20
{"content":[...], "page":0, "size":20, "totalElements":42, "totalPages":3}
```

`size` is capped at 100. Both endpoints return DTOs, not JPA entities, and records don't include
the raw payload.

## Operations

| Endpoint                         | Access     | Purpose                                         |
|----------------------------------|------------|-------------------------------------------------|
| `/actuator/health`               | public     | overall status, no details exposed              |
| `/actuator/health/liveness`      | public     | restart the container if it fails               |
| `/actuator/health/readiness`     | public     | stop routing traffic here while the DB is down  |
| `/actuator/info`                 | public     | build name/version/time, Java version           |
| `/actuator/metrics`, `/actuator/prometheus` | admin token | metrics (Prometheus scrape format) |

Public probes skip the token check and are not audited. They're called every few
seconds by the orchestrator and carry no business data.

**Metrics:**
- `http_server_requests_seconds` comes from Spring Boot (status, latency).
- `device_events_stored_total{route=...}` is a custom counter. It's needed because every event goes to `POST /**`, so the HTTP metric can't tell the routes apart.

**Request ID:** every request gets an `X-Request-Id`. A well-formed incoming one (e.g. from a
gateway) is reused, otherwise a UUID is generated. The ID appears in:
- the response header
- every log line
- error response bodies
- the audit row

One ID therefore connects a client complaint to the logs and the audit trail.

**Logging:**
- Locally: plain text with `[requestId]` on each line.
- With `SPRING_PROFILES_ACTIVE=prod`: one JSON object per line (ECS format), ready for ELK/Loki/CloudWatch.
- One access-log line per request: `POST /device -> 200 in 12 ms (client=demo-client)`.

**Prod profile:**
- Has no default tokens. Startup fails if `DEMO_API_TOKEN` or `ADMIN_API_TOKEN` is missing, and duplicate tokens are rejected.
- Shuts down gracefully: in-flight requests get up to 20s to finish after SIGTERM.

**Docker image:**
- Multi-stage build: JDK only in the build stage, JRE at runtime.
- Runs as a non-root user, with a `HEALTHCHECK` against the liveness probe.
- Heap is sized from the container's memory limit.

## Design

| Concern              | Where                                                                 |
|----------------------|-----------------------------------------------------------------------|
| Token authorization  | `filter/TokenAuthFilter`: static tokens per client in `application.yml`, constant-time compare, `admin` flag for `/admin/**` |
| Auditing             | `filter/AuditFilter`: outermost filter that enforces the size limit, buffers the request and response, saves method, path, client, IP, status, duration and body (truncated to 4000 chars) in its own transaction, before the response is sent |
| Admin views          | `web/admin/*`: paged DTO responses                                     |
| Request correlation  | `filter/RequestIdFilter`: `X-Request-Id` → MDC, response header, audit row, error body |
| Validation           | `api/DeviceEventRequest` (Bean Validation) + `api/DeviceEventParser`  |
| Routing              | `web/Route` + `web/DeviceEventController` (single `POST /**` handler)  |
| Storage              | `domain/DeviceRecord` (parsed fields + raw payload), H2 in-memory via JPA |
| Errors               | `web/GlobalExceptionHandler`: consistent JSON error body               |

The controller reads the body as a raw `String` and parses it itself. This lets `/echo` return
the exact bytes it received rather than a re-serialized copy.

To use a real database, swap the H2 dependency and `spring.datasource.*` for
PostgreSQL/MySQL. No code changes are needed.
