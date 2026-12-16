#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

home="$(brew --prefix grafana)/share/grafana"
runs="${WB_MONITOR_DIR:-$PWD/perf/runs}"
export WB_DASHBOARDS="$PWD/perf/dashboards"
export GF_PATHS_PROVISIONING="$PWD/perf/provisioning"
export GF_PATHS_DATA="$runs/grafana-data"
export GF_PATHS_LOGS="$runs/grafana-logs"
export GF_PATHS_PLUGINS="$runs/grafana-plugins"
export GF_SERVER_HTTP_ADDR=127.0.0.1
export GF_SERVER_HTTP_PORT="${GF_SERVER_HTTP_PORT:-3000}"
# Grafana 13 из Homebrew может скачивать Prometheus уже после provisioning.
export GF_PLUGINS_PREINSTALL_SYNC=prometheus

if curl -fsS --max-time 2 "http://127.0.0.1:$GF_SERVER_HTTP_PORT/api/health" >/dev/null 2>&1; then
  echo "Grafana уже работает на порту $GF_SERVER_HTTP_PORT." >&2
  exit 1
fi

mkdir -p "$runs" "$GF_PATHS_PROVISIONING"/{plugins,alerting}
if ! curl -fsS --max-time 2 http://127.0.0.1:9090/-/ready >/dev/null 2>&1; then
  prometheus --config.file=perf/prometheus.yml --storage.tsdb.path="$runs/prometheus-data" \
    --web.listen-address=127.0.0.1:9090 &
  prom=$!
  trap 'kill "$prom" 2>/dev/null || true; wait "$prom" || true' EXIT
  for i in {1..30}; do
    kill -0 "$prom"
    if curl -fs --max-time 1 http://127.0.0.1:9090/-/ready >/dev/null; then break; fi
    sleep 1
  done
  curl -fsS --max-time 2 http://127.0.0.1:9090/-/ready >/dev/null
fi

grafana server --homepath "$home"
