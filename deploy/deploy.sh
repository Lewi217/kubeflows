#!/usr/bin/env bash
# Build changed images, create the Secrets from .env, and install or upgrade the app.
set -euo pipefail
cd "$(dirname "$0")/.."
ctx=k3d-kubeflows
[ -f .env ] || { echo "Missing .env: copy .env.example to .env and set passwords"; exit 1; }
for key in $(cut -d= -f1 .env.example | grep '^[A-Z]'); do
  grep -q "^$key=." .env || { echo "Missing $key in .env (see .env.example)"; exit 1; }
done

# The tag is a fingerprint of the source files, so unchanged services are not rebuilt or restarted.
tag_for() {
  find "services/$1" services/route-service/src/main/resources/routes \
    -name target -prune -o -type f -print0 | sort -zu | xargs -0 sha256sum | sha256sum | cut -c1-12
}
build() {
  if curl -fsS -o /dev/null -H 'Accept: application/vnd.oci.image.index.v1+json' \
    -H 'Accept: application/vnd.docker.distribution.manifest.list.v2+json' \
    "http://localhost:5001/v2/$1/manifests/$2" 2>/dev/null; then
    echo "$1: unchanged"
  else
    echo "$1: building $2"
    (cd "services/$1" &&
      ./mvnw -B -ntp -q compile jib:build -Djib.to.tags="$2" -Djib.allowInsecureRegistries=true)
  fi
}
route_tag=$(tag_for route-service)
simulator_tag=$(tag_for fleet-simulator)
processor_tag=$(tag_for trip-processor)
build route-service "$route_tag"
build fleet-simulator "$simulator_tag"
build trip-processor "$processor_tag"

# secret <name> <prefix of the .env keys it holds> <namespaces...>
secret() {
  local name=$1 prefix=$2 ns
  shift 2
  for ns in "$@"; do
    kubectl -n "$ns" create secret generic "$name" --from-env-file=<(grep "^$prefix" .env) \
      --dry-run=client -o yaml | kubectl --context "$ctx" apply -f -
  done
}
kubectl --context "$ctx" apply -f deploy/namespaces.yaml
secret postgres-credentials POSTGRES_ platform core
secret rabbitmq-credentials RABBITMQ_ platform core sacco-2nk sacco-4nte
secret redis-credentials REDIS_ platform core

helm --kube-context "$ctx" upgrade --install kubeflows deploy/helm/kubeflows --namespace core \
  --set-string routeService.tag="$route_tag" --set-string fleetSimulator.tag="$simulator_tag" \
  --set-string tripProcessor.tag="$processor_tag" \
  --wait --timeout 5m
kubectl --context "$ctx" get pods -A -l app.kubernetes.io/part-of=kubeflows
