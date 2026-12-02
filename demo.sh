#!/usr/bin/env bash
# Curl demo for device-event-service. Start the app first:  mvn spring-boot:run
# Usage: ./demo.sh [base-url] [token] [admin-token]

BASE_URL="${1:-http://localhost:8080}"
TOKEN="${2:-demo-token-123}"
ADMIN_TOKEN="${3:-admin-token-456}"

PAYLOAD='{
    "RecordType": "xxx",
    "DeviceId": "357370040159770",
    "EventDateTime": "2014-05-12T05:09:48Z",
    "FieldA": 68,
    "FieldB": "xxx",
    "FieldC": 123.45
}'

call() {
  local title="$1"; shift
  echo "=== ${title}"
  curl -s -w '\n--> HTTP %{http_code}\n\n' "$@"
}

call "POST /nocontent  (expect 204)" -X POST "$BASE_URL/nocontent" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d "$PAYLOAD"

call "POST /any/path/nocontent  (expect 204)" -X POST "$BASE_URL/any/path/nocontent" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d "$PAYLOAD"

call "POST /echo  (expect 200 + original payload)" -X POST "$BASE_URL/echo" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d "$PAYLOAD"

call "POST /device  (expect 200 + DeviceId only)" -X POST "$BASE_URL/device" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d "$PAYLOAD"

call "POST /other  (expect 400)" -X POST "$BASE_URL/other" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" -d "$PAYLOAD"

call "POST /echo with missing DeviceId  (expect 400)" -X POST "$BASE_URL/echo" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"RecordType":"xxx","EventDateTime":"2014-05-12T05:09:48Z","FieldA":68,"FieldB":"xxx","FieldC":123.45}'

call "POST /echo without token  (expect 401)" -X POST "$BASE_URL/echo" \
  -H "Content-Type: application/json" -d "$PAYLOAD"

call "POST /echo with wrong token  (expect 401)" -X POST "$BASE_URL/echo" \
  -H "Authorization: Bearer wrong" -H "Content-Type: application/json" -d "$PAYLOAD"

# Body is piped via stdin: a 70KB -d argument exceeds the Windows command-line limit.
{ printf '{"RecordType":"xxx","DeviceId":"1","EventDateTime":"2014-05-12T05:09:48Z","FieldA":1,"FieldC":1,"FieldB":"'
  head -c 70000 /dev/zero | tr '\0' 'x'
  printf '"}'; } |
call "POST /echo with a 70KB payload  (expect 413)" -X POST "$BASE_URL/echo" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" --data-binary @-

call "GET /admin/records with device token  (expect 403)" "$BASE_URL/admin/records" \
  -H "Authorization: Bearer $TOKEN"

call "GET /admin/records with admin token  (stored content, paged)" "$BASE_URL/admin/records?size=5" \
  -H "Authorization: Bearer $ADMIN_TOKEN"

call "GET /admin/audit with admin token  (audit trail, paged)" "$BASE_URL/admin/audit?size=5" \
  -H "Authorization: Bearer $ADMIN_TOKEN"
