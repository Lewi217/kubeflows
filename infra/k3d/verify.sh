#!/usr/bin/env bash
# Check nodes, registry and ingress with a throwaway app in its own namespace.
set -euo pipefail
k() { kubectl --context k3d-kubeflows "$@"; }
ns=phase0-check

ready=$(k get nodes --no-headers | awk '$2 == "Ready"' | wc -l)
[ "$ready" -eq 3 ] || { echo "FAIL: $ready of 3 nodes are Ready"; exit 1; }
echo "OK: 3 nodes are Ready"

docker pull -q traefik/whoami:v1.11.0 >/dev/null
docker tag traefik/whoami:v1.11.0 localhost:5001/whoami:check
docker push -q localhost:5001/whoami:check >/dev/null
echo "OK: image pushed to the local registry"

k create namespace "$ns" >/dev/null
trap 'k delete namespace "$ns" --wait=false >/dev/null' EXIT
k -n "$ns" create deployment whoami --image=kubeflows-registry:5001/whoami:check --replicas=2 >/dev/null
k -n "$ns" expose deployment whoami --port=80 >/dev/null
k -n "$ns" create ingress whoami --rule='/phase0-check*=whoami:80' >/dev/null
k -n "$ns" rollout status deployment/whoami --timeout=60s >/dev/null
echo "OK: pods run from the local registry image"

for _ in $(seq 20); do
  if curl -fsS -m 3 http://localhost:8080/phase0-check 2>/dev/null | grep -q '^Hostname: whoami-'; then
    echo "OK: localhost:8080 reaches a pod through the ingress"
    exit 0
  fi
  sleep 1
done
echo "FAIL: no response through the ingress"; exit 1
