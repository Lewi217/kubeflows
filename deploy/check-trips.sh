#!/usr/bin/env bash
# Show what trip-processor has worked out: live vehicles in Redis and trips in Postgres.
set -euo pipefail
in_pod() { kubectl --context k3d-kubeflows -n platform exec "$1" -c "${1%-0}" -- "${@:2}"; }

vehicles=$(in_pod redis-0 redis-cli --raw eval "
  local all = {}
  for _, key in ipairs(redis.call('KEYS', 'vehicle:*')) do all[#all + 1] = redis.call('HGET', key, 'json') end
  return all" 0 | jq -s .)
echo "Live vehicles (Redis):"
jq -r '"  total \(length), driving \(map(select(.status == "EN_ROUTE")) | length), " +
  "delayed \(map(select(.delayed)) | length), speeding \(map(select(.speeding)) | length)"' <<<"$vehicles"
echo "Vehicle with the most towns ahead:"
jq 'max_by(.etas | length) | {vehicleId, from, to, speedKmh, occupancy, delayed, delayMinutes, speeding, etas}' <<<"$vehicles"

echo "Trips (Postgres):"
in_pod postgres-0 psql -U postgres -d postgres -c "
  SELECT sacco, route_id, count(*) AS trips, count(arrived_at) AS arrived,
         count(*) FILTER (WHERE max_speed_kmh > 80) AS speeding,
         count(*) FILTER (WHERE max_delay_minutes >= 10) AS delayed
  FROM trip_processor.trips GROUP BY 1, 2 ORDER BY 1, 2"

echo "Messages waiting (RabbitMQ):"
in_pod rabbitmq-0 rabbitmqctl -q list_queues name messages consumers

[ "$(jq length <<<"$vehicles")" -gt 0 ] || { echo "FAIL: no live vehicles"; exit 1; }
echo "OK: trip-processor is working"
