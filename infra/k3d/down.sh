#!/usr/bin/env bash
# Stop the cluster and keep its data. Pass --delete to remove it and all its data.
set -euo pipefail
case "${1:-}" in
  "")       k3d cluster stop kubeflows ;;
  --delete) k3d cluster delete kubeflows ;;
  *)        echo "Usage: $0 [--delete]" >&2; exit 2 ;;
esac
