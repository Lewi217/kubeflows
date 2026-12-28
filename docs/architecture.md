# Kube Flows architecture

> Simulated data — not affiliated with 2NK or 4NTE.

Target design. Built so far: the k3d cluster, Postgres and route-service (Phases 0 and 1). Everything runs on one laptop.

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
