#!/usr/bin/env bash
# Build the image, create the Secrets from .env, and install or upgrade the app.
set -euo pipefail
cd "$(dirname "$0")/.."
ctx=k3d-kubeflows
[ -f .env ] || { echo "Missing .env: copy .env.example to .env and set a password"; exit 1; }

# A new tag each time makes Kubernetes roll out the new image.
tag=$(date +%Y%m%d-%H%M%S)
(cd services/route-service &&
  ./mvnw -B -ntp -q compile jib:build -Djib.to.tags="$tag" -Djib.allowInsecureRegistries=true)

kubectl --context "$ctx" apply -f deploy/namespaces.yaml
for ns in platform core; do
  kubectl -n "$ns" create secret generic postgres-credentials \
    --from-env-file=<(grep '^POSTGRES_' .env) \
    --dry-run=client -o yaml | kubectl --context "$ctx" apply -f -
done

helm --kube-context "$ctx" upgrade --install kubeflows deploy/helm/kubeflows \
  --namespace core --set-string routeService.tag="$tag" --wait --timeout 5m
kubectl --context "$ctx" -n core get pods
