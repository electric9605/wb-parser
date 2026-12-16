#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
home="${VISUALVM_HOME:-/Applications/VisualVM.app/Contents/Resources/visualvm}"
cp="$home/visualvm/modules/*:$home/platform/lib/*:$home/platform/modules/*:$home/platform/core/*"
jar=target/parser-0.0.1-SNAPSHOT.jar
[[ -f "$jar" ]] || { echo "Сначала выполните ./mvnw package"; exit 1; }
for port in 18080 18081 8099; do
  if lsof -nP -iTCP:"$port" -sTCP:LISTEN >/dev/null; then echo "Порт $port занят"; exit 1; fi
done
mkdir -p perf/runs
root="$(mktemp -d "$PWD/perf/runs/visualvm-XXXXXX")"
echo "$root"
javac -proc:none -cp "$cp" -d "$root" perf/{WorkerSampler,HeapReport}.java
sed 's/HTTPSampler.port">8080</HTTPSampler.port">18080</g' perf/load.jmx >"$root/local.jmx"
grep -q 'HTTPSampler.port">18080<' "$root/local.jmx"
if grep -q '>8080<' "$root/local.jmx"; then exit 1; fi
trap 'for pid in ${load:-} ${sampler:-} ${app:-} ${fixture:-}; do kill "$pid" 2>/dev/null || true; done' EXIT
java perf/Fixture.java >"$root/fixture.log" 2>&1 & fixture=$!
for mode in before after; do
  d="$root/$mode"
  mkdir "$d"
  baseline=false
  if [[ $mode == before ]]; then baseline=true; fi
  java -XX:ActiveProcessorCount=4 -Xms256m -Xmx384m -XX:+UseG1GC -jar "$jar" \
    --spring.profiles.active=perf --parser.fixture=http://127.0.0.1:8099 \
    --server.port=18080 --management.server.port=18081 --parser.baseline="$baseline" \
    >"$d/app.log" 2>&1 & app=$!
  for i in {1..60}; do
    kill -0 "$app" "$fixture"
    if curl -fs http://127.0.0.1:18081/actuator/health >/dev/null; then break; fi
    sleep 1
  done
  curl -fsS http://127.0.0.1:18081/actuator/prometheus | grep '^parser_sql_prepared' >/dev/null
  jmeter -n -t "$root/local.jmx" -Jloops=8 -l "$d/warmup.jtl" -j "$d/warmup.log" >"$d/warmup.txt"
  java -cp "$root:$cp" WorkerSampler "$app" "$d/sampling" >"$d/cpu.tsv" & sampler=$!
  for i in {1..100}; do
    kill -0 "$sampler"
    [[ -f "$d/sampling" ]] && break
    sleep 0.1
  done
  [[ -f "$d/sampling" ]] || exit 1
  jmeter -n -t "$root/local.jmx" -Jloops=120 -l "$d/load.jtl" -j "$d/load.log" >"$d/load.txt" & load=$!
  sleep 5
  jcmd "$app" Thread.print >"$d/threads.txt"
  wait "$load"; unset load
  rm "$d/sampling"
  wait "$sampler"; unset sampler
  python3 - "$d" <<'PY'
import csv, sys
for name, count in [('warmup', 32), ('load', 480)]:
    with open(f'{sys.argv[1]}/{name}.jtl') as file:
        rows = list(csv.DictReader(file))
    assert all(r['success'] == 'true' for r in rows)
    assert sum(r['label'] == 'GET reviews' for r in rows) == count
PY
  jcmd "$app" GC.heap_dump "$d/parser.hprof"
  kill "$app"; wait "$app" || true; unset app
  java -Xmx512m -cp "$root:$cp" HeapReport "$d/parser.hprof" >"$d/heap.csv"
done
