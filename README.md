# device-event-service

A Spring Boot backend that receives device event JSON over HTTP POST. It validates mandatory
fields, checks a bearer token, stores the event in a database and audits every request.

## Tech stack

| Area               | Technology                                   | Version        |
|--------------------|----------------------------------------------|----------------|
| Language           | Java                                         | 17             |
| Framework          | Spring Framework                             | 6.2            |
| Application        | Spring Boot (Web, Validation, Data JPA, Actuator) | 3.5.9     |
| Web server         | Embedded Apache Tomcat                       | 10.1           |
| Persistence        | Spring Data JPA + Hibernate ORM              | 3.5 / 6.6      |
| Database           | H2 (in-memory for dev, file-based for qa/uat) | 2.3           |
| Validation         | Jakarta Bean Validation (Hibernate Validator) | 8.0           |
| JSON               | Jackson                                      | 2.19           |
| Monitoring         | Spring Boot Actuator + Micrometer (Prometheus) | 1.15         |
| Logging            | SLF4J + Logback (JSON/ECS format in uat/prod) | 1.5           |
| Build              | Apache Maven                                 | 3.9            |
| Testing            | JUnit 5, AssertJ, Spring Boot Test           | 5.12 / 3.27    |
| API demo           | curl (`demo.sh`), Postman                    |                |

## Run locally

Prerequisites: Java 17 and Maven. Nothing else: the dev database runs in memory inside the app.

```bash
mvn test                     # 43 tests, including integration tests over real HTTP
mvn spring-boot:run          # starts on http://localhost:8080 (dev profile, demo tokens)
./demo.sh                    # curl demo of every case (Git Bash / Linux / macOS)
```

| Client         | Token (dev)          | Env variable      | Can call                       |
|----------------|----------------------|-------------------|--------------------------------|
| `demo-client`  | `demo-token-123`     | `DEMO_API_TOKEN`  | POST endpoints                 |
| `admin-client` | `admin-token-456`    | `ADMIN_API_TOKEN` | POST + `/admin/**` + metrics   |

## Environments

`application.yml` holds the settings shared by every environment. Each environment has its own
file with only what differs. Select one with `SPRING_PROFILES_ACTIVE`; **dev** is used when none is set.

| Profile | File                    | Database                                   | Tokens          | Logs                 |
|---------|-------------------------|--------------------------------------------|-----------------|----------------------|
| dev     | `application-dev.yml`   | H2 in memory, reset on every start         | demo defaults   | plain text           |
| qa      | `application-qa.yml`    | H2 file `./data/qa` (kept between restarts) | env vars, required | plain text, app at DEBUG |
| uat     | `application-uat.yml`   | H2 file `./data/uat`                       | env vars, required | JSON                 |
| prod    | `application-prod.yml`  | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, required | env vars, required | JSON          |

```bash
# example: run with the qa profile
SPRING_PROFILES_ACTIVE=qa DEMO_API_TOKEN=... ADMIN_API_TOKEN=... mvn spring-boot:run
```

Outside dev the app refuses to start if a token is missing, so it can never run with a
placeholder or demo token. In qa and uat, `DB_URL` can also point at a different database.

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

Requests are processed in this order: **request id → audit (wraps everything) → size limit →
token check (+ admin check for `/admin/**`) → JSON parse and validation → route check → store →
respond.** The database stores only valid, authorized requests to a supported URL. The audit log
records every request.

All six payload fields (`RecordType`, `DeviceId`, `EventDateTime`, `FieldA`, `FieldB`, `FieldC`)
are mandatory. Text fields are limited to 255 characters. `EventDateTime` must be ISO-8601 UTC
(e.g. `2014-05-12T05:09:48Z`).

### Example

```bash
curl -i -X POST http://localhost:8080/device \
  -H "Authorization: Bearer demo-token-123" \
  -H "Content-Type: application/json" \
  -d '{"RecordType":"xxx","DeviceId":"357370040159770","EventDateTime":"2014-05-12T05:09:48Z","FieldA":68,"FieldB":"xxx","FieldC":123.45}'
```

### Request size limit

The body is read up to `app.max-payload-size` (default 64KB) **before** the token is checked, so
that rejected requests are audited too. Because the read is bounded, a client without a token
can't exhaust memory with a huge body. If `Content-Length` is over the limit, nothing is read; a
chunked body is read only up to limit + 1 byte. Either way the response is 413.

### Admin endpoints (admin token only)

`GET /admin/records` (stored events) and `GET /admin/audit` (audit trail) return paged results,
newest first. `size` is capped at 100.

```
GET /admin/records?page=0&size=20
{"content":[...], "page":0, "size":20, "totalElements":42, "totalPages":3}
```

## Monitoring

| Endpoint                                    | Access      | Purpose                                     |
|---------------------------------------------|-------------|---------------------------------------------|
| `/actuator/health`                          | public      | overall status, no details exposed          |
| `/actuator/health/liveness`                 | public      | is the process alive                        |
| `/actuator/health/readiness`                | public      | can it serve traffic (DOWN while DB is down) |
| `/actuator/info`                            | public      | build name/version, Java version            |
| `/actuator/metrics`, `/actuator/prometheus` | admin token | request metrics + `device_events_stored_total{route=...}` |

**Request ID:** every request gets an `X-Request-Id` (an incoming well-formed one is reused,
otherwise a UUID is generated). It appears in the response header, every log line, error bodies
and the audit row, so one id links a client complaint to the logs and the audit trail.

## Project structure

```
src/main/java/com/shashank/device
├── DeviceEventServiceApplication.java
├── api/        request model, JSON parsing + validation, error body, exceptions
├── common/     RequestContext: request id and request path helpers
├── config/     SecurityProperties: clients and tokens from the yml files
├── domain/     JPA entities (DeviceRecord, AuditLog) and repositories
├── filter/     servlet filters: RequestIdFilter, AuditFilter, TokenAuthFilter
├── service/    DeviceEventService (storage), AuditService
└── web/        DeviceEventController, Route, GlobalExceptionHandler, admin/ endpoints

src/main/resources
├── application.yml        shared settings
└── application-{dev,qa,uat,prod}.yml

src/test/java/com/shashank/device
├── AbstractIntegrationTest.java        shared HTTP helpers and setup
├── DeviceEventIntegrationTest.java     routing, validation, auth, storage, audit, admin
├── ObservabilityIntegrationTest.java   health, metrics, request ids
└── config/SecurityPropertiesTest.java  token rules and per-profile startup checks
```

## Design notes

| Concern              | Where                                                                 |
|----------------------|-----------------------------------------------------------------------|
| Token authorization  | `filter/TokenAuthFilter`: static tokens per client, constant-time compare, `admin` flag |
| Auditing             | `filter/AuditFilter`: outermost filter; saves method, path, client, IP, status, duration, request id and body in its own transaction, before the response is sent |
| Validation           | `api/DeviceEventRequest` (Bean Validation) + `api/DeviceEventParser`  |
| Routing              | `web/Route` + `web/DeviceEventController` (single `POST /**` handler)  |
| Storage              | `domain/DeviceRecord` (parsed fields + raw payload) via Spring Data JPA |
| Errors               | `web/GlobalExceptionHandler`: consistent JSON error body with request id |

The controller reads the body as a raw `String` and parses it itself, so `/echo` returns the exact
bytes it received rather than a re-serialized copy.

To use another database (PostgreSQL, MySQL), add its JDBC driver to `pom.xml` and set `DB_URL`,
`DB_USERNAME` and `DB_PASSWORD`. No code changes are needed.
