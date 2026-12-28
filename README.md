# Kube Flows (Matatu Pulse)

A Kubernetes learning project: a live tracker for simulated intercity matatus.

**Simulated data — not affiliated with 2NK or 4NTE.**

See [docs/architecture.md](docs/architecture.md) for the design.

## Setup

You need Docker, k3d, kubectl and Java 21.

```bash
cp .env.example .env       # then set a password
infra/k3d/up.sh            # create or start the cluster
infra/k3d/verify.sh        # check nodes, registry and ingress
infra/k3d/down.sh          # stop it, keep data (--delete removes everything)
```

Then build and deploy the app. Run this again after any change:

```bash
deploy/deploy.sh
curl localhost:8080/api/routes
```

- App address: http://localhost:8080
- Push images to `localhost:5001/<name>:<tag>`
- Use them in manifests as `kubeflows-registry:5001/<name>:<tag>`

## Testing the endpoints

Open the `bruno/` folder as a collection in [Bruno](https://www.usebruno.com) and select
the `local` environment. From a terminal:

```bash
cd bruno && bru run --env local
```

Unit and database tests (these need Docker):

```bash
cd services/route-service && ./mvnw test
```

## Connecting to Postgres from your IDE

Postgres is only reachable inside the cluster. This opens a temporary tunnel:

```bash
kubectl -n platform port-forward svc/postgres 5432:5432
```

Connect to `localhost:5432`, database `postgres`, user `postgres`, password from `.env`.

The password is set when the database is first created. Changing it in `.env` later does not
change it in Postgres, so services would fail to log in until you also run `ALTER USER`.

## Progress

- [x] Phase 0: k3d cluster
- [x] Phase 1: route-service and Postgres
- [ ] Phase 2: RabbitMQ and fleet-simulator
- [ ] Phase 3: trip-processor and Redis
- [ ] Phase 4: live-api and web map
- [ ] Phase 5: scaling, quotas, NetworkPolicies, failure tests
- [ ] Phase 6: Helm polish, CI, Argo CD, monitoring
