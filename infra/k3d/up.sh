#!/usr/bin/env bash
# Create the cluster, or start it if it already exists.
set -euo pipefail
cd "$(dirname "$0")"
ctx=k3d-kubeflows

if k3d cluster get kubeflows >/dev/null 2>&1; then
  k3d cluster start kubeflows
else
  k3d cluster create --config cluster.yaml
fi

kubectl --context "$ctx" wait --for=condition=Ready nodes --all --timeout=120s
echo "Waiting for Traefik (k3s installs it just after the cluster starts)..."
for _ in $(seq 90); do
  kubectl --context "$ctx" -n kube-system get deployment traefik >/dev/null 2>&1 && break
  sleep 2
done
kubectl --context "$ctx" -n kube-system rollout status deployment/traefik --timeout=120s
kubectl --context "$ctx" get nodes
