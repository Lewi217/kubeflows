#!/usr/bin/env bash
# Listen to RabbitMQ for 11 seconds and show what each sacco is sending.
set -euo pipefail
cd "$(dirname "$0")/.."
user=$(grep '^RABBITMQ_DEFAULT_USER=' .env | cut -d= -f2-)
pass=$(grep '^RABBITMQ_DEFAULT_PASS=' .env | cut -d= -f2-)
port=15673
kubectl --context k3d-kubeflows -n platform port-forward svc/rabbitmq "$port:15672" >/dev/null &
tunnel=$!
queue="check-$$"
api() { # api <method> <path> [json]
  curl -fsS -X "$1" -K <(printf 'user = "%s:%s"\n' "$user" "$pass") -H 'Content-Type: application/json' \
    "http://localhost:$port/api/$2" ${3:+-d "$3"}
}
cleanup() { api DELETE "queues/%2F/$queue" >/dev/null 2>&1 || true; kill "$tunnel" 2>/dev/null || true; }
trap cleanup EXIT
for _ in $(seq 20); do api GET overview >/dev/null 2>&1 && break; sleep 0.5; done

# A temporary queue that receives every telemetry message and removes itself if left behind.
api PUT "queues/%2F/$queue" '{"durable":true,"arguments":{"x-expires":60000}}'
api POST "bindings/%2F/e/telemetry/q/$queue" '{"routing_key":"telemetry.#"}' >/dev/null
echo "Listening for 11 seconds..."
sleep 11
messages=$(api POST "queues/%2F/$queue/get" '{"count":1000,"ackmode":"ack_requeue_false","encoding":"auto"}')
echo "Messages per routing key:"
jq -r '.[].routing_key' <<<"$messages" | sort | uniq -c
echo "Vehicles per route and sacco:"
jq -r '.[].payload | fromjson | [.routeId, .sacco, .vehicleId] | @tsv' <<<"$messages" | sort -u | cut -f1,2 | uniq -c
echo "One electric van:"
jq '[.[].payload | fromjson | select(.electric)][0]' <<<"$messages"
for sacco in 2nk 4nte; do
  jq -e --arg s "$sacco" 'any(.[]; .routing_key | startswith("telemetry.\($s)."))' <<<"$messages" >/dev/null ||
    { echo "FAIL: nothing received from $sacco"; exit 1; }
done
echo "OK: both saccos are sending"
