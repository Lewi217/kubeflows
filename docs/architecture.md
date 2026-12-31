# Kube Flows architecture

> Simulated data — not affiliated with 2NK or 4NTE.

Target design. Built so far: the k3d cluster, Postgres, route-service, RabbitMQ,
fleet-simulator, Redis and trip-processor (Phases 0 to 3). Everything runs on one laptop.

```mermaid
flowchart LR
  browser[Browser] -->|localhost:8080| ingress[Traefik ingress]

  subgraph s2[ns: sacco-2nk]
    sim2[fleet-simulator]
  end
  subgraph s4[ns: sacco-4nte]
    sim4[fleet-simulator]
  end
  subgraph platform[ns: platform]
    mq[(RabbitMQ)]
    pg[(Postgres)]
    redis[(Redis)]
  end
  subgraph core[ns: core]
    routes[route-service]
    proc[trip-processor]
    live[live-api]
    web[web]
  end

  ingress --> web
  ingress -->|/api/routes| routes
  ingress -->|REST + WebSocket| live
  sim2 -->|telemetry| mq
  sim4 -->|telemetry| mq
  mq --> proc
  proc -->|trip history| pg
  proc -->|latest positions, ETAs| redis
  redis --> live
  routes --> pg
  proc -->|town distances| routes
```

Later namespaces: `monitoring` (Prometheus, Grafana), `keda`, `argocd`.

## Services

- **route-service**: serves towns and road shapes at `/api/routes`.
- **fleet-simulator**: each pod drives about 25 vehicles and reports every 5 seconds.
- **trip-processor**: computes ETAs per town; flags delays and speeds over 80 km/h.
- **live-api**: serves live state over REST and WebSocket.
- **web**: Leaflet map with OpenStreetMap tiles.

## Routes

- **2NK**: Nairobi ⇄ Nyeri (via Thika, Karatina), its busiest; Nyeri ⇄ Nakuru.
- **4NTE**: Nyeri ⇄ Nakuru, its busiest; Nyeri ⇄ Nyahururu and Nyahururu ⇄ Nakuru
  (electric); Nairobi (Accra Rd) ⇄ Nyahururu.
- The shared Nyeri ⇄ Nakuru route is split 70% 4NTE / 30% 2NK by default, and is configurable.

`services/route-service/scripts/fetch_routes.py` fetched the road shapes from OSRM once; they are
stored in the repo as GeoJSON, and the `load-routes` Job copies them into Postgres. OSRM is never called at runtime.

## Messaging

Simulators publish to a RabbitMQ topic exchange with the routing key
`telemetry.<sacco>.<route>`. A topic exchange lets a consumer subscribe by pattern,
such as `telemetry.4nte.*`. KEDA scales trip-processor on queue length.

Each message is JSON: vehicle, sacco, route, direction, status (`FILLING` or `EN_ROUTE`),
position, speed, distance driven, occupancy, battery (electric only), `timeScale`,
departure time and timestamp. `timeScale` is how many simulated seconds pass per real second (default 10), so
ETA calculations must divide by it to get real waiting time. If RabbitMQ is down, reports are
dropped, because old positions are not useful.

## Trip processing

trip-processor keeps no state of its own, so any number of pods can share its queue:

- **ETA**: distance left to each town divided by the trip's average speed so far.
- **Delayed**: 10 or more simulated minutes behind a planned average of 60 km/h.
- **Speeding**: over 80 km/h.
- **Redis**: `vehicle:<id>` holds the latest state and expires after 30 seconds. Every change is
  announced on the `vehicle-updates` channel. An older report never replaces a newer one.
- **Postgres**: one row per trip in `trip_processor.trips`. Each service owns its own schema.

If Redis or Postgres is down, messages go back to the queue and are retried. Broken messages
are skipped. If route-service is down, vehicles are still processed, but without ETAs.

## Storage

Postgres, RabbitMQ and Redis run as StatefulSets with PVCs on k3s `local-path` storage.
A volume lives on one node, so if that node stops, its pod waits until the node returns.

## Postgres configuration

- Username `postgres`, database `postgres`, port 5432, reachable only inside the cluster.
- `postgres` is the superuser. That is fine for this local project; a shared system
  should give each service its own limited user.
- Services read the URL from a ConfigMap and the username and password from a Secret,
  passed as `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and
  `SPRING_DATASOURCE_PASSWORD`.
- Flyway owns the schema; Hibernate only checks it (`ddl-auto: validate`).
- `open-in-view: false`, 5 connections per pod, UTC timestamps.

## API keys and credentials

No external API keys are needed. OSRM and OpenStreetMap tiles do not use keys, but the map
must credit OpenStreetMap.

Internal credentials, kept in git-ignored `.env` and Kubernetes Secrets:

- Postgres (Phase 1), RabbitMQ (Phase 2), Redis (Phase 3), Grafana (Phase 6)
- CI: GitHub's built-in `GITHUB_TOKEN` (Phase 6)

## Isolation

NetworkPolicies let the sacco namespaces reach RabbitMQ (and DNS), but not each other.
Each sacco namespace also gets a ResourceQuota and LimitRange.

## Memory budget

The laptop has 30 GB, with about 15 GB free when checked. Memory limits across all phases
should stay within 10 GiB:

- Phases 1-2, about 3.3 GiB: Postgres 0.5, RabbitMQ 1, route-service 2 × 0.5, simulators 2 × 0.375
- Phases 3-4, up to 3.9 GiB: Redis 0.25, trip-processor up to 4 × 0.5, live-api up to 3 × 0.5, web 0.13
- Phases 5-6, about 2.75 GiB: KEDA 0.5, Prometheus and Grafana 1.25, Argo CD 1

Together that is about 9.9 GiB at full scale.

## CI

`.github/workflows/tests.yml` runs every service's tests and checks the Helm chart on each push.
Phase 6 adds building the images and publishing them to GitHub's registry. Argo CD then deploys from Git.
GitHub cannot reach a cluster on a laptop, so Argo CD pulls changes from inside it.
